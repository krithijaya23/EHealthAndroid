package com.aarogyarekha.ui.profiles;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.*;
import com.aarogyarekha.databinding.FragmentProfilesBinding;
import com.aarogyarekha.utils.SessionManager;
import java.util.ArrayList;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ProfilesFragment extends Fragment {

    private FragmentProfilesBinding binding;
    private ProfilesAdapter adapter;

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

        adapter = new ProfilesAdapter(
                new ArrayList<>(),
                // Click → set as active profile
                profile -> {
                    SessionManager.getInstance(requireContext()).setActiveProfile(profile.id);
                    String name = (profile.actualName != null && !profile.actualName.isEmpty())
                            ? profile.actualName : profile.profileName;
                    Toast.makeText(requireContext(), name + " set as active profile",
                            Toast.LENGTH_SHORT).show();
                    adapter.notifyDataSetChanged(); // refresh active badge
                },
                // Edit
                this::showEditProfileDialog,
                // Delete
                this::confirmDeleteProfile
        );

        binding.rvProfiles.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvProfiles.setAdapter(adapter);
        binding.fabAddProfile.setOnClickListener(v -> showAddProfileDialog());
        binding.swipeRefresh.setOnRefreshListener(this::loadProfiles);
        loadProfiles();
    }

    @Override
    public void onResume() { super.onResume(); loadProfiles(); }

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
                            binding.tvEmpty.setVisibility(
                                    response.body().profiles.isEmpty() ? View.VISIBLE : View.GONE);
                        }
                    }
                    @Override
                    public void onFailure(Call<ProfileListResponse> call, Throwable t) {
                        if (binding != null) binding.swipeRefresh.setRefreshing(false);
                    }
                });
    }

    // ── Add profile ───────────────────────────────────────────────────────────

    private void showAddProfileDialog() {
        showProfileDialog(null);
    }

    // ── Edit profile ──────────────────────────────────────────────────────────

    private void showEditProfileDialog(FamilyProfile existing) {
        showProfileDialog(existing);
    }

    // ── Shared add/edit dialog ────────────────────────────────────────────────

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

        // Populate ExposedDropdown adapters
        String[] relationships = getResources().getStringArray(R.array.relationships);
        String[] genders       = getResources().getStringArray(R.array.genders);
        String[] bloodGroups   = getResources().getStringArray(R.array.blood_groups);

        etRelation.setAdapter(new android.widget.ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, relationships));
        etGender.setAdapter(new android.widget.ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, genders));
        etBlood.setAdapter(new android.widget.ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, bloodGroups));

        // Pre-fill for edit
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
                Toast.makeText(requireContext(), "Full name is required",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (ageStr.isEmpty()) {
                Toast.makeText(requireContext(), "Age is required",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            int age;
            try { age = Integer.parseInt(ageStr); } catch (NumberFormatException e) {
                Toast.makeText(requireContext(), "Enter a valid age", Toast.LENGTH_SHORT).show();
                return;
            }

            ProfileRequest req = new ProfileRequest();
            req.profileName  = actual;   // profileName same as actualName — backend stores both
            req.actualName   = actual;
            req.age          = age;
            req.gender       = gender.isEmpty() ? "Female" : gender;
            req.bloodGroup   = blood.isEmpty()  ? "Unknown" : blood;
            req.relationship = relation.isEmpty() ? "Self" : relation;

            btnSave.setEnabled(false);
            SessionManager session = SessionManager.getInstance(requireContext());

            if (existing == null) {
                ApiClient.getApiService()
                        .createProfile(session.getBearerToken(), req)
                        .enqueue(new Callback<ProfileResponse>() {
                            @Override
                            public void onResponse(Call<ProfileResponse> call,
                                                   Response<ProfileResponse> response) {
                                dialog.dismiss();
                                if (response.isSuccessful() && response.body() != null
                                        && response.body().success) {
                                    Toast.makeText(requireContext(), "Profile created",
                                            Toast.LENGTH_SHORT).show();
                                    loadProfiles();
                                } else {
                                    Toast.makeText(requireContext(), "Failed to create profile",
                                            Toast.LENGTH_SHORT).show();
                                }
                            }
                            @Override
                            public void onFailure(Call<ProfileResponse> call, Throwable t) {
                                dialog.dismiss();
                                Toast.makeText(requireContext(), "Network error",
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
            } else {
                ApiClient.getApiService()
                        .updateProfile(session.getBearerToken(), existing.id, req)
                        .enqueue(new Callback<ProfileResponse>() {
                            @Override
                            public void onResponse(Call<ProfileResponse> call,
                                                   Response<ProfileResponse> response) {
                                dialog.dismiss();
                                if (response.isSuccessful() && response.body() != null
                                        && response.body().success) {
                                    Toast.makeText(requireContext(), "Profile updated",
                                            Toast.LENGTH_SHORT).show();
                                    loadProfiles();
                                } else {
                                    Toast.makeText(requireContext(), "Failed to update profile",
                                            Toast.LENGTH_SHORT).show();
                                }
                            }
                            @Override
                            public void onFailure(Call<ProfileResponse> call, Throwable t) {
                                dialog.dismiss();
                                Toast.makeText(requireContext(), "Network error",
                                        Toast.LENGTH_SHORT).show();
                            }
                        });
            }
        });

        dialog.show();
    }

    // ── Delete profile ────────────────────────────────────────────────────────

    private void confirmDeleteProfile(FamilyProfile profile) {
        String name = (profile.actualName != null && !profile.actualName.isEmpty())
                ? profile.actualName : profile.profileName;
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Profile")
                .setMessage("Delete \"" + name + "\"? All records linked to this profile will remain but the profile will be removed.")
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
                            // Clear active profile if it was the deleted one
                            if (profile.id.equals(session.getActiveProfile()))
                                session.setActiveProfile(null);
                            Toast.makeText(requireContext(), "Profile deleted",
                                    Toast.LENGTH_SHORT).show();
                            loadProfiles();
                        } else {
                            Toast.makeText(requireContext(), "Failed to delete profile",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override
                    public void onFailure(Call<BaseResponse> call, Throwable t) {
                        Toast.makeText(requireContext(), "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // ── Helper: select correct spinner item — kept for backward compat ───────
    private void setSpinner(android.widget.Spinner spinner, String[] entries, String value) {
        if (spinner == null || value == null) return;
        for (int i = 0; i < entries.length; i++) {
            if (entries[i].equalsIgnoreCase(value)) { spinner.setSelection(i); return; }
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); binding = null; }
}
