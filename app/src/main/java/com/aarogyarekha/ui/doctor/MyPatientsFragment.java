package com.aarogyarekha.ui.doctor;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AccessControl;
import com.aarogyarekha.data.model.AccessListResponse;
import com.aarogyarekha.databinding.FragmentMyPatientsBinding;
import com.aarogyarekha.utils.SessionManager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * My Patients — lists ONLY patients holding an active, unexpired grant toward
 * this doctor. Tapping a patient opens their shared profile's records in
 * read-only mode.
 */
public class MyPatientsFragment extends Fragment {

    private FragmentMyPatientsBinding binding;
    private PatientsAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMyPatientsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        adapter = new PatientsAdapter(new ArrayList<>(), grant -> openPatientRecords(grant));
        binding.rvPatients.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvPatients.setAdapter(adapter);
    }

    @Override
    public void onResume() { super.onResume(); loadPatients(); }

    private void loadPatients() {
        if (binding == null) return;
        binding.progressBar.setVisibility(View.VISIBLE);
        ApiClient.getApiService()
                .getSharedWithMe(SessionManager.getInstance(requireContext()).getBearerToken())
                .enqueue(new Callback<AccessListResponse>() {
                    @Override
                    public void onResponse(Call<AccessListResponse> call,
                                           Response<AccessListResponse> response) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().accessList != null) {
                            List<AccessControl> visible = new ArrayList<>();
                            long now = System.currentTimeMillis();
                            for (AccessControl g : response.body().accessList) {
                                // Show pending grants (so the doctor can accept)
                                // and active grants that are not yet expired.
                                if (g.isPending()) {
                                    visible.add(g);
                                    continue;
                                }
                                if (!g.isActive()) continue;
                                Date exp = DoctorDashboardFragment.parseIso(g.expiryDate);
                                // If we can't parse the date, still show it rather than hiding it
                                if (exp == null || exp.getTime() > now) {
                                    visible.add(g);
                                }
                            }
                            adapter.updateData(visible);
                            binding.tvEmptyPatients.setVisibility(
                                    visible.isEmpty() ? View.VISIBLE : View.GONE);
                        } else {
                            binding.tvEmptyPatients.setVisibility(View.VISIBLE);
                        }
                    }
                    @Override
                    public void onFailure(Call<AccessListResponse> call, Throwable t) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        binding.tvEmptyPatients.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void openPatientRecords(AccessControl grant) {
        // If the grant is still pending, the doctor needs to accept first
        if (grant.isPending()) {
            acceptAndReload(grant);
            return;
        }
        Intent intent = new Intent(requireContext(), PatientRecordsActivity.class);
        intent.putExtra(PatientRecordsActivity.EXTRA_OWNER_USER_ID,
                grant.ownerUserId != null ? grant.ownerUserId.id : null);
        intent.putExtra(PatientRecordsActivity.EXTRA_OWNER_NAME, grant.ownerName());
        intent.putExtra(PatientRecordsActivity.EXTRA_PROFILE_ID,
                grant.profileId != null ? grant.profileId.id : null);
        intent.putExtra(PatientRecordsActivity.EXTRA_PROFILE_NAME,
                grant.profileId != null ? grant.profileId.displayName() : "");
        startActivity(intent);
    }

    private void acceptAndReload(AccessControl grant) {
        // Check expiry locally before making the network call
        Date exp = DoctorDashboardFragment.parseIso(grant.expiryDate);
        if (exp != null && exp.before(new Date())) {
            new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                    .setTitle("Invitation Expired")
                    .setMessage("This invitation expired on " +
                            new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",
                                    java.util.Locale.getDefault()).format(exp) +
                            ".\n\nAsk the patient to create a new access grant for you.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        if (binding != null) binding.progressBar.setVisibility(android.view.View.VISIBLE);
        ApiClient.getApiService()
                .acceptInvitation(SessionManager.getInstance(requireContext()).getBearerToken(),
                        grant.id)
                .enqueue(new Callback<com.aarogyarekha.data.model.BaseResponse>() {
                    @Override
                    public void onResponse(Call<com.aarogyarekha.data.model.BaseResponse> call,
                                           Response<com.aarogyarekha.data.model.BaseResponse> response) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(android.view.View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            android.widget.Toast.makeText(requireContext(),
                                    response.body().message != null
                                            ? response.body().message
                                            : "Access accepted — you can now view the records",
                                    android.widget.Toast.LENGTH_LONG).show();
                            loadPatients();
                        } else {
                            // Parse error body
                            String msg = "Could not accept invitation";
                            try {
                                if (response.errorBody() != null) {
                                    String raw = response.errorBody().string();
                                    int start = raw.indexOf("\"message\":\"");
                                    if (start >= 0) {
                                        start += 11;
                                        int end = raw.indexOf("\"", start);
                                        if (end > start) msg = raw.substring(start, end);
                                    }
                                }
                            } catch (Exception ignored) {}
                            if (msg.toLowerCase().contains("expir")) {
                                new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                                        .setTitle("Invitation Expired")
                                        .setMessage("This invitation has expired.\n\n" +
                                                "Ask the patient to create a new access grant.")
                                        .setPositiveButton("OK", null)
                                        .show();
                            } else {
                                android.widget.Toast.makeText(requireContext(),
                                        "Failed: " + msg, android.widget.Toast.LENGTH_LONG).show();
                            }
                            loadPatients();
                        }
                    }
                    @Override
                    public void onFailure(Call<com.aarogyarekha.data.model.BaseResponse> call, Throwable t) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(android.view.View.GONE);
                        android.widget.Toast.makeText(requireContext(),
                                "Network error: " + t.getMessage(), android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
    }

    static class PatientsAdapter extends RecyclerView.Adapter<PatientsAdapter.VH> {
        interface OnOpenListener { void onOpen(AccessControl grant); }

        private List<AccessControl> grants;
        private final OnOpenListener listener;

        PatientsAdapter(List<AccessControl> grants, OnOpenListener listener) {
            this.grants = grants; this.listener = listener;
        }

        void updateData(List<AccessControl> data) {
            this.grants = data; notifyDataSetChanged();
        }

        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_patient_card, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AccessControl g = grants.get(position);

            String owner = g.ownerName();
            h.tvInitial.setText(!owner.isEmpty() ? owner.substring(0, 1).toUpperCase() : "P");
            h.tvName.setText(owner);
            h.tvEmail.setText(g.ownerUserId != null && g.ownerUserId.email != null
                    ? g.ownerUserId.email : "");
            h.tvProfile.setText(g.profileId != null
                    ? "Shared profile: " + g.profileId.displayName()
                    : "Shared: all profiles");

            Date exp = DoctorDashboardFragment.parseIso(g.expiryDate);
            String expText = "Access expires: —";
            if (exp != null) {
                SimpleDateFormat out = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
                expText = "Access expires: " + out.format(exp);
            }
            String status = g.isPending() ? " · ⏳ PENDING — tap to accept" : " · Permissions: View";
            h.tvExpiry.setText(expText + status);

            h.itemView.setOnClickListener(v -> { if (listener != null) listener.onOpen(g); });
        }

        @Override public int getItemCount() { return grants != null ? grants.size() : 0; }

        static class VH extends RecyclerView.ViewHolder {
            TextView tvInitial, tvName, tvEmail, tvProfile, tvExpiry;
            VH(@NonNull View v) {
                super(v);
                tvInitial = v.findViewById(R.id.tv_patient_initial);
                tvName    = v.findViewById(R.id.tv_patient_name);
                tvEmail   = v.findViewById(R.id.tv_patient_email);
                tvProfile = v.findViewById(R.id.tv_patient_profile);
                tvExpiry  = v.findViewById(R.id.tv_patient_expiry);
            }
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); binding = null; }
}
