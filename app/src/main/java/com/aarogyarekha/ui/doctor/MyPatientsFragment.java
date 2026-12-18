package com.aarogyarekha.ui.doctor;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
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
                            List<AccessControl> active = new ArrayList<>();
                            for (AccessControl g : response.body().accessList) {
                                if (!g.isActive()) continue;
                                if (DoctorDashboardFragment.parseIso(g.expiryDate) == null
                                        || DoctorDashboardFragment.parseIso(g.expiryDate).getTime()
                                           <= System.currentTimeMillis()) continue;
                                active.add(g);
                            }
                            adapter.updateData(active);
                            binding.tvEmptyPatients.setVisibility(
                                    active.isEmpty() ? View.VISIBLE : View.GONE);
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
            h.tvExpiry.setText(expText + " · Permissions: View");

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
