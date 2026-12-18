package com.aarogyarekha.ui.profiles;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.*;
import com.aarogyarekha.databinding.FragmentProfilesBinding;
import com.aarogyarekha.ui.access.GrantAccessActivity;
import com.aarogyarekha.utils.SessionManager;
import java.util.ArrayList;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfilesFragment extends Fragment {

    private FragmentProfilesBinding binding;
    private ProfilesAdapter adapter;
    private DoctorsAdapter doctorsAdapter;
    private boolean showingDoctors = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentProfilesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // ── Family profiles adapter (existing behaviour preserved) ───────────
        adapter = new ProfilesAdapter(
                new ArrayList<>(),
                profile -> {
                    SessionManager.getInstance(requireContext()).setActiveProfile(profile.id);
                    String name = (profile.actualName != null && !profile.actualName.isEmpty())
                            ? profile.actualName : profile.profileName;
                    Toast.makeText(requireContext(), name + " set as active profile",
                            Toast.LENGTH_SHORT).show();
                    adapter.notifyDataSetChanged();
                },
                this::showEditProfileDialog,
                this::confirmDeleteProfile
        );
        binding.rvProfiles.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvProfiles.setAdapter(adapter);

        // ── Doctors adapter ─────────────────────────────────────────────────
        doctorsAdapter = new DoctorsAdapter(new ArrayList<>(),
                this::confirmRemoveDoctor,
                doctor -> {
                    Intent intent = new Intent(requireContext(), GrantAccessActivity.class);
                    intent.putExtra(GrantAccessActivity.EXTRA_PREFILL_EMAIL, doctor.email);
                    intent.putExtra(GrantAccessActivity.EXTRA_RECIPIENT_ROLE, "doctor");
                    startActivity(intent);
                });
        binding.rvDoctors.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvDoctors.setAdapter(doctorsAdapter);

        // ── Tabs ────────────────────────────────────────────────────────────
        binding.btnTabFamily.setOnClickListener(v -> showSection(false));
        binding.btnTabDoctors.setOnClickListener(v -> showSection(true));

        // ── FAB launches the right flow for the visible section ─────────────
        binding.fabAddProfile.setOnClickListener(v -> {
            if (showingDoctors) {
                startActivity(new Intent(requireContext(), AddDoctorActivity.class));
            } else {
                showAddProfileDialog();
            }
        });

        binding.swipeRefresh.setOnRefreshListener(() -> { loadProfiles(); loadDoctors(); });

        loadProfiles();
        loadDoctors();
        showSection(false);
    }

    @Override
    public void onResume() {
        super.onResume();
        loadProfiles();
        loadDoctors();
    }

    private void showSection(boolean doctors) {
        showingDoctors = doctors;
        binding.rvProfiles.setVisibility(doctors ? View.GONE : View.VISIBLE);
        binding.swipeRefresh.setVisibility(doctors ? View.GONE : View.VISIBLE);
        binding.rvDoctors.setVisibility(doctors ? View.VISIBLE : View.GONE);
        styleTab(binding.btnTabFamily, !doctors);
        styleTab(binding.btnTabDoctors, doctors);
        if (doctors) {
            binding.tvEmpty.setText("No doctors added yet. Tap + to add one.");
            binding.fabAddProfile.setContentDescription("Add doctor");
        } else {
            binding.tvEmpty.setText("No profiles yet. Add a family member.");
            binding.fabAddProfile.setContentDescription("Add profile");
        }
    }

    private void styleTab(com.google.android.material.button.MaterialButton btn, boolean selected) {
        android.content.res.ColorStateList bg = android.content.res.ColorStateList.valueOf(
                selected ? getResources().getColor(R.color.primary, null)
                         : getResources().getColor(R.color.white, null));
        btn.setBackgroundTintList(bg);
        btn.setTextColor(selected ? Color.WHITE
                : getResources().getColor(R.color.primary, null));
    }

    // ── Family profiles load (unchanged logic) ────────────────────────────────

    private void loadProfiles() {
        if (binding == null) return;
        SessionManager session = SessionManager.getInstance(requireContext());
        ApiClient.getApiService()
                .getProfiles(session.getBearerToken())
                .enqueue(new Callback<ProfileListResponse>() {
                    @Override
                    public void onResponse(Call<ProfileListResponse> call,
                                           Response<ProfileListResponse> response) {
                        if (binding == null) return;
                        binding.swipeRefresh.setRefreshing(false);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().profiles != null) {
                            adapter.updateData(response.body().profiles);
                            if (!showingDoctors) binding.tvEmpty.setVisibility(
                                    response.body().profiles.isEmpty() ? View.VISIBLE : View.GONE);
                        }
                    }
                    @Override
                    public void onFailure(Call<ProfileListResponse> call, Throwable t) {
                        if (binding != null) binding.swipeRefresh.setRefreshing(false);
                    }
                });
    }

    // ── Doctors load ──────────────────────────────────────────────────────────

    private void loadDoctors() {
        if (binding == null) return;
        SessionManager session = SessionManager.getInstance(requireContext());
        ApiClient.getApiService()
                .getMyDoctors(session.getBearerToken())
                .enqueue(new Callback<DoctorListResponse>() {
                    @Override
                    public void onResponse(Call<DoctorListResponse> call,
                                           Response<DoctorListResponse> response) {
                        if (binding == null) return;
                        if (response.isSuccessful() && response.body() != null
                                && response.body().doctors != null) {
                            doctorsAdapter.updateData(response.body().doctors);
                            if (showingDoctors) binding.tvEmpty.setVisibility(
                                    response.body().doctors.isEmpty() ? View.VISIBLE : View.GONE);
                        }
                    }
                    @Override
                    public void onFailure(Call<DoctorListResponse> call, Throwable t) {}
                });
    }

    private void confirmRemoveDoctor(DoctorRelationship doctor) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Remove Doctor")
                .setMessage("Remove " + doctor.fullName + " from your doctors list?")
                .setPositiveButton("Remove", (d, w) -> removeDoctor(doctor))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void removeDoctor(DoctorRelationship doctor) {
        SessionManager session = SessionManager.getInstance(requireContext());
        ApiClient.getApiService()
                .removeDoctor(session.getBearerToken(), doctor.doctorId)
                .enqueue(new Callback<BaseResponse>() {
                    @Override
                    public void onResponse(Call<BaseResponse> call, Response<BaseResponse> response) {
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            Toast.makeText(requireContext(), "Doctor removed", Toast.LENGTH_SHORT).show();
                            loadDoctors();
                        } else {
                            Toast.makeText(requireContext(), "Failed to remove doctor", Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override
                    public void onFailure(Call<BaseResponse> call, Throwable t) {
                        Toast.makeText(requireContext(), "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // ── Add / edit family profile dialog (unchanged behaviour) ────────────────

    private void showAddProfileDialog() { showProfileDialog(null); }
    private void showEditProfileDialog(FamilyProfile existing) { showProfileDialog(existing); }

    private void showProfileDialog(@Nullable FamilyProfile existing) {
        Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_add_profile);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);

        TextView tvTitle = dialog.findViewById(R.id.tv_dialog_title);
        if (tvTitle != null) tvTitle.setText(existing != null ? "Edit Profile" : "Add Family Profile");

        com.google.android.material.textfield.TextInputEditText etActual =
                dialog.findViewById(R.id.et_actual_name);
        com.google.android.material.textfield.TextInputEditText etAge =
                dialog.findViewById(R.id.et_age);
        android.widget.AutoCompleteTextView etRelation =
                dialog.findViewById(R.id.et_relationship);
        android.widget.AutoCompleteTextView etGender =
                dialog.findViewById(R.id.et_gender);
        android.widget.AutoCompleteTextView etBlood =
                dialog.findViewById(R.id.et_blood_group);
        com.google.android.material.button.MaterialButton btnSave =
                dialog.findViewById(R.id.btn_save_profile);
        com.google.android.material.button.MaterialButton btnCancel =
                dialog.findViewById(R.id.btn_cancel);

        String[] relationships = getResources().getStringArray(R.array.relationships);
        String[] genders       = getResources().getStringArray(R.array.genders);
        String[] bloodGroups   = getResources().getStringArray(R.array.blood_groups);

        etRelation.setAdapter(new android.widget.ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, relationships));
        etGender.setAdapter(new android.widget.ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, genders));
        etBlood.setAdapter(new android.widget.ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, bloodGroups));

        if (existing != null) {
            if (etActual != null) etActual.setText(
                    existing.actualName != null && !existing.actualName.isEmpty()
                            ? existing.actualName : existing.profileName);
            if (etAge != null) etAge.setText(String.valueOf(existing.age));
            if (etRelation != null && existing.relationship != null)
                etRelation.setText(existing.relationship, false);
            if (etGender != null && existing.gender != null)
                etGender.setText(existing.gender, false);
            if (etBlood != null && existing.bloodGroup != null)
                etBlood.setText(existing.bloodGroup, false);
        }

        if (btnCancel != null) btnCancel.setOnClickListener(v -> dialog.dismiss());

        if (btnSave != null) btnSave.setOnClickListener(v -> {
            String actual   = etActual   != null ? etActual.getText().toString().trim()   : "";
            String ageStr   = etAge      != null ? etAge.getText().toString().trim()      : "";
            String relation = etRelation != null ? etRelation.getText().toString().trim() : "Self";
            String gender   = etGender   != null ? etGender.getText().toString().trim()   : "Female";
            String blood    = etBlood    != null ? etBlood.getText().toString().trim()    : "Unknown";

            if (actual.isEmpty()) {
                Toast.makeText(requireContext(), "Full name is required", Toast.LENGTH_SHORT).show();
                return;
            }
            int age;
            try { age = Integer.parseInt(ageStr); } catch (NumberFormatException e) {
                Toast.makeText(requireContext(), "Enter a valid age", Toast.LENGTH_SHORT).show();
                return;
            }

            ProfileRequest req = new ProfileRequest();
            req.profileName  = actual;
            req.actualName   = actual;
            req.age          = age;
            req.gender       = gender.isEmpty() ? "Female" : gender;
            req.bloodGroup   = blood.isEmpty()  ? "Unknown" : blood;
            req.relationship = relation.isEmpty() ? "Self" : relation;

            btnSave.setEnabled(false);
            SessionManager session = SessionManager.getInstance(requireContext());

            retrofit2.Call<ProfileResponse> call = existing == null
                    ? ApiClient.getApiService().createProfile(session.getBearerToken(), req)
                    : ApiClient.getApiService().updateProfile(session.getBearerToken(), existing.id, req);

            call.enqueue(new Callback<ProfileResponse>() {
                @Override
                public void onResponse(Call<ProfileResponse> call2,
                                       Response<ProfileResponse> response) {
                    dialog.dismiss();
                    if (response.isSuccessful() && response.body() != null
                            && response.body().success) {
                        Toast.makeText(requireContext(),
                                existing == null ? "Profile created" : "Profile updated",
                                Toast.LENGTH_SHORT).show();
                        loadProfiles();
                    } else {
                        Toast.makeText(requireContext(), "Failed to save profile", Toast.LENGTH_SHORT).show();
                    }
                }
                @Override
                public void onFailure(Call<ProfileResponse> call2, Throwable t) {
                    dialog.dismiss();
                    Toast.makeText(requireContext(), "Network error", Toast.LENGTH_SHORT).show();
                }
            });
        });

        dialog.show();
    }

    // ── Delete family profile (unchanged) ─────────────────────────────────────

    private void confirmDeleteProfile(FamilyProfile profile) {
        String name = (profile.actualName != null && !profile.actualName.isEmpty())
                ? profile.actualName : profile.profileName;
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Profile")
                .setMessage("Delete \"" + name + "\"? Records linked to this profile remain.")
                .setPositiveButton("Delete", (d, w) -> deleteProfile(profile))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteProfile(FamilyProfile profile) {
        SessionManager session = SessionManager.getInstance(requireContext());
        ApiClient.getApiService()
                .deleteProfile(session.getBearerToken(), profile.id)
                .enqueue(new Callback<BaseResponse>() {
                    @Override
                    public void onResponse(Call<BaseResponse> call, Response<BaseResponse> response) {
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            if (profile.id.equals(session.getActiveProfile()))
                                session.setActiveProfile(null);
                            Toast.makeText(requireContext(), "Profile deleted", Toast.LENGTH_SHORT).show();
                            loadProfiles();
                        } else {
                            Toast.makeText(requireContext(), "Failed to delete profile", Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override
                    public void onFailure(Call<BaseResponse> call, Throwable t) {
                        Toast.makeText(requireContext(), "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // ── Doctors list adapter ──────────────────────────────────────────────────

    static class DoctorsAdapter extends RecyclerView.Adapter<DoctorsAdapter.VH> {
        interface OnRemoveListener { void onRemove(DoctorRelationship doctor); }
        interface OnGrantListener  { void onGrant(DoctorRelationship doctor);  }

        private List<DoctorRelationship> doctors;
        private final OnRemoveListener removeListener;
        private final OnGrantListener grantListener;

        DoctorsAdapter(List<DoctorRelationship> doctors,
                       OnRemoveListener removeListener,
                       OnGrantListener grantListener) {
            this.doctors = doctors;
            this.removeListener = removeListener;
            this.grantListener = grantListener;
        }

        void updateData(List<DoctorRelationship> data) {
            this.doctors = data;
            notifyDataSetChanged();
        }

        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_doctor_card, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            DoctorRelationship d = doctors.get(position);

            String nameForInitial = d.fullName != null ? d.fullName : "";
            h.tvInitial.setText(!nameForInitial.isEmpty()
                    ? nameForInitial.substring(0, 1).toUpperCase() : "D");

            h.tvName.setText(nameForInitial);
            h.tvEmail.setText(d.email != null ? d.email : "");

            StringBuilder details = new StringBuilder();
            if (d.specialization != null && !d.specialization.isEmpty())
                details.append(d.specialization);
            if (d.hospital != null && !d.hospital.isEmpty())
                details.append(details.length() > 0 ? " · " : "").append(d.hospital);
            if (details.length() == 0) details.append("Details not provided");
            h.tvDetails.setText(details.toString());

            // Access status line — three distinct states
            if (d.hasActiveGrant) {
                h.tvAccess.setText("✓ RECORD ACCESS ACTIVE");
                h.tvAccess.setTextColor(h.itemView.getResources().getColor(R.color.color_success, null));
            } else if (d.hasPendingGrant) {
                h.tvAccess.setText("⏳ INVITATION SENT — awaiting doctor acceptance");
                h.tvAccess.setTextColor(h.itemView.getResources().getColor(R.color.color_warning, null));
            } else {
                h.tvAccess.setText("NO RECORD ACCESS — tap share to grant");
                h.tvAccess.setTextColor(h.itemView.getResources().getColor(R.color.text_muted, null));
            }

            h.btnRemove.setOnClickListener(v -> { if (removeListener != null) removeListener.onRemove(d); });
            h.btnGrant.setOnClickListener(v -> { if (grantListener != null) grantListener.onGrant(d); });
        }

        @Override
        public int getItemCount() { return doctors != null ? doctors.size() : 0; }

        static class VH extends RecyclerView.ViewHolder {
            TextView tvInitial, tvName, tvEmail, tvDetails, tvAccess;
            ImageButton btnRemove, btnGrant;
            VH(@NonNull View v) {
                super(v);
                tvInitial = v.findViewById(R.id.tv_doctor_initial);
                tvName    = v.findViewById(R.id.tv_doctor_name);
                tvEmail   = v.findViewById(R.id.tv_doctor_email);
                tvDetails = v.findViewById(R.id.tv_doctor_details);
                tvAccess  = v.findViewById(R.id.tv_doctor_access_status);
                btnRemove = v.findViewById(R.id.btn_remove_doctor);
                btnGrant  = v.findViewById(R.id.btn_grant_access);
            }
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); binding = null; }
}
