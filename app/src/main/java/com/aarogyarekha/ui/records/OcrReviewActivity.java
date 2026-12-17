package com.aarogyarekha.ui.records;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.*;
import com.aarogyarekha.databinding.ActivityOcrReviewBinding;
import com.aarogyarekha.utils.SessionManager;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.lang.reflect.Type;
import java.util.*;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class OcrReviewActivity extends AppCompatActivity {

    private ActivityOcrReviewBinding binding;
    private String profileId;
    private String profileName;
    private String ocrConfidence;
    private String extractedText;
    private String fileUriStr;
    private String fileName;
    private String fileMime;
    // Shared-access context — when set, the record is saved into the OWNER's collection
    private String sharedOwnerId, sharedOwnerName, sharedProfileId, sharedProfileName;
    private List<MedicalRecord.LabTest> labTests = new ArrayList<>();
    private List<MedicalRecord.Medicine> medicines = new ArrayList<>();
    private List<FamilyProfile> availableProfiles = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOcrReviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Review Extracted Data");
        }

        // Read all extras
        profileId     = getIntent().getStringExtra("profile_id");
        ocrConfidence = getIntent().getStringExtra("ocr_confidence");
        extractedText = getIntent().getStringExtra("extracted_text");
        // Use the pre-cached file path — URI permissions expire, file paths don't
        fileUriStr    = getIntent().getStringExtra("cached_file_path");
        fileName      = getIntent().getStringExtra("file_name");
        fileMime      = getIntent().getStringExtra("file_mime");
        sharedOwnerId     = getIntent().getStringExtra("shared_owner_id");
        sharedOwnerName  = getIntent().getStringExtra("shared_owner_name");
        sharedProfileId   = getIntent().getStringExtra("shared_profile_id");
        sharedProfileName = getIntent().getStringExtra("shared_profile_name");

        String docType       = getIntent().getStringExtra("document_type");
        String doctorName    = getIntent().getStringExtra("doctor_name");
        String hospital      = getIntent().getStringExtra("hospital_name");
        String diagnosis     = getIntent().getStringExtra("diagnosis");
        String visitDate     = getIntent().getStringExtra("visit_date");
        String notes         = getIntent().getStringExtra("notes");
        String patientName   = getIntent().getStringExtra("patient_name");
        String labName       = getIntent().getStringExtra("lab_name");
        String impression    = getIntent().getStringExtra("impression");

        // Parse complex objects from JSON
        Gson gson = new Gson();
        String labTestsJson  = getIntent().getStringExtra("lab_tests_json");
        String medicinesJson = getIntent().getStringExtra("medicines_json");
        if (labTestsJson != null) {
            Type t = new TypeToken<List<MedicalRecord.LabTest>>(){}.getType();
            List<MedicalRecord.LabTest> parsed = gson.fromJson(labTestsJson, t);
            if (parsed != null) labTests = parsed;
        }
        if (medicinesJson != null) {
            Type t = new TypeToken<List<MedicalRecord.Medicine>>(){}.getType();
            List<MedicalRecord.Medicine> parsed = gson.fromJson(medicinesJson, t);
            if (parsed != null) medicines = parsed;
        }

        // Pre-fill fields
        if (docType != null)     binding.tvDocumentType.setText("Detected: " + docType);
        if (doctorName != null)  binding.etDoctorName.setText(doctorName);
        if (hospital != null)    binding.etHospitalName.setText(hospital);
        if (patientName != null) binding.etPatientName.setText(patientName);
        if (labName != null && !labName.isEmpty()) binding.etLabName.setText(labName);
        if (diagnosis != null)   binding.etDiagnosis.setText(diagnosis);
        if (visitDate != null)   binding.etVisitDate.setText(
                visitDate.length() >= 10 ? visitDate.substring(0, 10) : visitDate);
        if (notes != null)       binding.etNotes.setText(
                (impression != null && !impression.isEmpty()) ? impression + "\n" + notes : notes);

        showConfidenceBadge(ocrConfidence);
        setRecordTypeSelection(docType);

        // Show lab tests
        if (!labTests.isEmpty()) {
            binding.cardLabTests.setVisibility(View.VISIBLE);
            binding.rvLabTests.setLayoutManager(new LinearLayoutManager(this));
            binding.rvLabTests.setNestedScrollingEnabled(false);
            binding.rvLabTests.setAdapter(new LabTestAdapter(labTests));
        }

        // Show medicines
        if (!medicines.isEmpty()) {
            binding.cardMedicines.setVisibility(View.VISIBLE);
            StringBuilder sb = new StringBuilder();
            for (MedicalRecord.Medicine m : medicines) {
                sb.append("• ").append(m.name != null ? m.name : "");
                if (m.dosage != null && !m.dosage.isEmpty()) sb.append(" — ").append(m.dosage);
                if (m.frequency != null && !m.frequency.isEmpty()) sb.append(", ").append(m.frequency);
                if (m.duration != null && !m.duration.isEmpty()) sb.append(" for ").append(m.duration);
                sb.append("\n");
            }
            binding.tvMedicinesList.setText(sb.toString().trim());
        }

        // Profile selector — hidden in shared mode (the owner's profile is fixed)
        if (sharedOwnerId != null) {
            binding.cardProfileSelect.setVisibility(View.GONE);
            binding.tvSharedBanner.setVisibility(View.VISIBLE);
            binding.tvSharedBanner.setText("⇪ Saving into " + (sharedOwnerName != null ? sharedOwnerName : "owner")
                    + "’s profile — " + (sharedProfileName != null ? sharedProfileName : ""));
            // Session active profile must NOT override the shared target
            profileId = null;
        } else {
            updateProfileDisplay();
            binding.btnSelectProfile.setOnClickListener(v -> showProfileSelector());
            loadProfiles();
        }

        binding.btnSaveRecord.setOnClickListener(v -> saveRecord());
        binding.btnCancel.setOnClickListener(v -> finish());
    }

    private void loadProfiles() {
        SessionManager session = SessionManager.getInstance(this);
        ApiClient.getApiService().getProfiles(session.getBearerToken())
                .enqueue(new Callback<ProfileListResponse>() {
                    @Override
                    public void onResponse(Call<ProfileListResponse> call,
                                           Response<ProfileListResponse> response) {
                        if (response.isSuccessful() && response.body() != null
                                && response.body().profiles != null) {
                            availableProfiles = response.body().profiles;
                            // Auto-select if only one profile exists and none selected
                            if (profileId == null && availableProfiles.size() == 1) {
                                FamilyProfile p = availableProfiles.get(0);
                                profileId   = p.id;
                                profileName = p.actualName != null && !p.actualName.isEmpty()
                                        ? p.actualName : p.profileName;
                                updateProfileDisplay();
                            }
                        }
                    }
                    @Override public void onFailure(Call<ProfileListResponse> call, Throwable t) {}
                });
    }

    private void updateProfileDisplay() {
        if (profileId != null && !profileId.isEmpty()) {
            String name = profileName;
            if (name == null || name.isEmpty()) {
                // Try to find name from loaded profiles
                for (FamilyProfile p : availableProfiles) {
                    if (p.id.equals(profileId)) {
                        name = p.actualName != null && !p.actualName.isEmpty()
                                ? p.actualName : p.profileName;
                        break;
                    }
                }
            }
            binding.tvSelectedProfile.setText(name != null && !name.isEmpty() ? name : "Profile selected");
            binding.tvSelectedProfile.setTextColor(getResources().getColor(R.color.text_primary, null));
            binding.btnSelectProfile.setText("Change Profile");
        } else {
            binding.tvSelectedProfile.setText("No profile selected — tap to choose");
            binding.tvSelectedProfile.setTextColor(getResources().getColor(R.color.color_error, null));
            binding.btnSelectProfile.setText("Select Profile");
        }
    }

    private void showProfileSelector() {
        Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_select_profile);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);

        RecyclerView rv   = dialog.findViewById(R.id.rv_profiles);
        Button btnAdd     = dialog.findViewById(R.id.btn_add_profile);
        Button btnClose   = dialog.findViewById(R.id.btn_close);

        rv.setLayoutManager(new LinearLayoutManager(this));

        // Build adapter inline
        rv.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                View v = getLayoutInflater().inflate(R.layout.item_profile_selector, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }
            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int pos) {
                FamilyProfile p = availableProfiles.get(pos);
                TextView tvName    = holder.itemView.findViewById(R.id.tv_profile_name_sel);
                TextView tvDetails = holder.itemView.findViewById(R.id.tv_profile_details_sel);
                TextView tvCheck   = holder.itemView.findViewById(R.id.tv_check);

                String displayName = (p.actualName != null && !p.actualName.isEmpty())
                        ? p.actualName : p.profileName;
                tvName.setText(displayName);
                tvDetails.setText(p.age + " yrs • " + (p.gender != null ? p.gender : "") + " • " + (p.relationship != null ? p.relationship : ""));
                tvCheck.setVisibility(p.id.equals(profileId) ? View.VISIBLE : View.GONE);

                holder.itemView.setOnClickListener(v -> {
                    profileId   = p.id;
                    profileName = displayName;
                    SessionManager.getInstance(OcrReviewActivity.this).setActiveProfile(p.id);
                    updateProfileDisplay();
                    dialog.dismiss();
                });
            }
            @Override public int getItemCount() { return availableProfiles.size(); }
        });

        btnAdd.setOnClickListener(v -> {
            dialog.dismiss();
            showCreateProfileDialog();
        });
        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void showCreateProfileDialog() {
        Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_add_profile);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);

        // New dialog uses AutoCompleteTextView dropdowns — no et_profile_name, no spinners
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

        // Wire dropdown adapters
        String[] relationships = getResources().getStringArray(R.array.relationships);
        String[] genders       = getResources().getStringArray(R.array.genders);
        String[] bloodGroups   = getResources().getStringArray(R.array.blood_groups);
        if (etRelation != null) etRelation.setAdapter(new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, relationships));
        if (etGender != null) etGender.setAdapter(new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, genders));
        if (etBlood != null) etBlood.setAdapter(new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, bloodGroups));

        if (btnCancel != null) btnCancel.setOnClickListener(v -> {
            dialog.dismiss();
            showProfileSelector();
        });

        if (btnSave != null) btnSave.setOnClickListener(v -> {
            String actual   = etActual   != null ? etActual.getText().toString().trim()   : "";
            String ageStr   = etAge      != null ? etAge.getText().toString().trim()      : "";
            String relation = etRelation != null ? etRelation.getText().toString().trim() : "Self";
            String gender   = etGender   != null ? etGender.getText().toString().trim()   : "Female";
            String blood    = etBlood    != null ? etBlood.getText().toString().trim()    : "Unknown";

            if (actual.isEmpty()) {
                Toast.makeText(this, "Full name is required", Toast.LENGTH_SHORT).show();
                return;
            }
            if (ageStr.isEmpty()) {
                Toast.makeText(this, "Age is required", Toast.LENGTH_SHORT).show();
                return;
            }
            int age;
            try { age = Integer.parseInt(ageStr); } catch (NumberFormatException e) {
                Toast.makeText(this, "Enter a valid age", Toast.LENGTH_SHORT).show();
                return;
            }

            ProfileRequest req = new ProfileRequest();
            req.profileName  = actual;
            req.actualName   = actual;
            req.age          = age;
            req.gender       = gender.isEmpty()   ? "Female"  : gender;
            req.bloodGroup   = blood.isEmpty()    ? "Unknown" : blood;
            req.relationship = relation.isEmpty() ? "Self"    : relation;

            btnSave.setEnabled(false);
            final String displayName = actual;
            ApiClient.getApiService()
                    .createProfile(SessionManager.getInstance(this).getBearerToken(), req)
                    .enqueue(new Callback<ProfileResponse>() {
                        @Override
                        public void onResponse(Call<ProfileResponse> call,
                                               Response<ProfileResponse> response) {
                            dialog.dismiss();
                            if (response.isSuccessful() && response.body() != null
                                    && response.body().success
                                    && response.body().profile != null) {
                                FamilyProfile created = response.body().profile;
                                profileId   = created.id;
                                profileName = displayName;
                                SessionManager.getInstance(OcrReviewActivity.this).setActiveProfile(profileId);
                                availableProfiles.add(created);
                                updateProfileDisplay();
                                Toast.makeText(OcrReviewActivity.this,
                                        "Profile created!", Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(OcrReviewActivity.this,
                                        "Failed to create profile", Toast.LENGTH_SHORT).show();
                            }
                        }
                        @Override
                        public void onFailure(Call<ProfileResponse> call, Throwable t) {
                            dialog.dismiss();
                            Toast.makeText(OcrReviewActivity.this,
                                    "Network error", Toast.LENGTH_SHORT).show();
                        }
                    });
        });
        dialog.show();
    }

    private void showConfidenceBadge(String confidence) {
        if ("high".equals(confidence)) {
            binding.tvConfidence.setText("✓  High confidence — AI extracted successfully");
            binding.tvConfidence.setBackgroundResource(R.drawable.bg_badge_green);
        } else if ("low".equals(confidence)) {
            binding.tvConfidence.setText("⚠  Low confidence — please review carefully");
            binding.tvConfidence.setBackgroundResource(R.drawable.bg_badge_yellow);
        } else {
            binding.tvConfidence.setText("✎  No text detected — fill in manually");
            binding.tvConfidence.setBackgroundResource(R.drawable.bg_badge_red);
        }
    }

    private void setRecordTypeSelection(String docType) {
        if (docType == null) return;
        String[] types = getResources().getStringArray(R.array.record_types);
        for (int i = 0; i < types.length; i++) {
            if (types[i].equals(docType)) { binding.spinnerRecordType.setSelection(i); break; }
        }
    }

    private void saveRecord() {
        // Shared mode requires the owner's profile context, not a local selection
        if (sharedOwnerId == null && (profileId == null || profileId.isEmpty())) {
            showProfileSelector();
            return;
        }

        String doctorName = binding.etDoctorName.getText().toString().trim();
        String hospital   = binding.etHospitalName.getText().toString().trim();
        String patientName = binding.etPatientName.getText().toString().trim();
        String labName    = binding.etLabName.getText().toString().trim();
        String diagnosis  = binding.etDiagnosis.getText().toString().trim();
        String visitDate  = binding.etVisitDate.getText().toString().trim();
        String notes      = binding.etNotes.getText().toString().trim();
        String recordType = binding.spinnerRecordType.getSelectedItem().toString();

        setLoading(true);

        try {
            Gson gson = new Gson();
            Map<String, RequestBody> fields = new HashMap<>();
            if (sharedOwnerId != null) {
                // SHARED UPLOAD — record belongs to the OWNER; backend validates
                // the recipient's usable upload grant before persisting.
                fields.put("ownerUserId",   toBody(sharedOwnerId));
                fields.put("profileId",     toBody(sharedProfileId != null ? sharedProfileId : ""));
            } else {
                // Own upload — ownerUserId is the logged-in user, profileId tags the record
                String userId = SessionManager.getInstance(this).getUserId();
                fields.put("ownerUserId",   toBody(userId != null ? userId : ""));
                fields.put("profileId",     toBody(profileId));
            }
            fields.put("recordType",    toBody(recordType));
            fields.put("doctorName",    toBody(doctorName));
            fields.put("hospitalName",  toBody(hospital));
            fields.put("patientName",   toBody(patientName));
            fields.put("labName",       toBody(labName));
            fields.put("diagnosis",     toBody(diagnosis));
            fields.put("visitDate",     toBody(visitDate.isEmpty()
                    ? new java.text.SimpleDateFormat("yyyy-MM-dd",
                        java.util.Locale.getDefault()).format(new java.util.Date())
                    : visitDate));
            fields.put("notes",         toBody(notes));
            fields.put("extractedText", toBody(extractedText != null ? extractedText : ""));
            if (!labTests.isEmpty())
                fields.put("labTests",  toBody(gson.toJson(labTests)));
            if (!medicines.isEmpty())
                fields.put("medicines", toBody(gson.toJson(medicines)));

            // Attach the cached file directly from its absolute path
            MultipartBody.Part filePart = null;
            if (fileUriStr != null && !fileUriStr.isEmpty()) {
                try {
                    File cachedFile = new File(fileUriStr);
                    if (cachedFile.exists() && cachedFile.length() > 0) {
                        String mime = fileMime != null ? fileMime : "application/octet-stream";
                        RequestBody fileBody = RequestBody.create(cachedFile, MediaType.parse(mime));
                        filePart = MultipartBody.Part.createFormData("file",
                                fileName != null ? fileName : cachedFile.getName(), fileBody);
                    }
                } catch (Exception e) {
                    android.util.Log.w("OcrReview", "Could not attach file: " + e.getMessage());
                }
            }

            final MultipartBody.Part finalFilePart = filePart;
            ApiClient.getApiService()
                    .uploadRecord(SessionManager.getInstance(this).getBearerToken(),
                            fields, finalFilePart)
                    .enqueue(new Callback<RecordResponse>() {
                        @Override
                        public void onResponse(Call<RecordResponse> call,
                                               Response<RecordResponse> response) {
                            setLoading(false);
                            // Clean up cached file after upload attempt
                            if (fileUriStr != null) new File(fileUriStr).delete();
                            if (response.isSuccessful() && response.body() != null
                                    && response.body().success) {
                                Toast.makeText(OcrReviewActivity.this,
                                        "✓ Record saved successfully!", Toast.LENGTH_SHORT).show();
                                setResult(RESULT_OK);
                                finish();
                            } else {
                                String msg = "Failed to save record";
                                if (response.body() != null && response.body().message != null)
                                    msg = response.body().message;
                                Toast.makeText(OcrReviewActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        }
                        @Override
                        public void onFailure(Call<RecordResponse> call, Throwable t) {
                            setLoading(false);
                            if (fileUriStr != null) new File(fileUriStr).delete();
                            Toast.makeText(OcrReviewActivity.this,
                                    "Network error. Please try again.", Toast.LENGTH_SHORT).show();
                        }
                    });
        } catch (Exception e) {
            setLoading(false);
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private RequestBody toBody(String value) {
        return RequestBody.create(value != null ? value : "", MediaType.parse("text/plain"));
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnSaveRecord.setEnabled(!loading);
        binding.btnSaveRecord.setText(loading ? "Saving…" : "Save Record");
        binding.btnCancel.setEnabled(!loading);
        binding.btnSelectProfile.setEnabled(!loading);
    }

    @Override
    public boolean onSupportNavigateUp() { onBackPressed(); return true; }

    // ── Inline lab test adapter ───────────────────────────────────────────────
    static class LabTestAdapter extends RecyclerView.Adapter<LabTestAdapter.VH> {
        private final List<MedicalRecord.LabTest> tests;
        LabTestAdapter(List<MedicalRecord.LabTest> tests) { this.tests = tests; }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            View v = android.view.LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_lab_test, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(VH h, int pos) {
            MedicalRecord.LabTest t = tests.get(pos);
            h.tvName.setText(t.testName != null ? t.testName : "");
            String valueUnit = (t.value != null ? t.value : "") +
                    (t.unit != null && !t.unit.isEmpty() ? " " + t.unit : "");
            h.tvValue.setText(valueUnit);
            h.tvRange.setText(t.normalRange != null && !t.normalRange.isEmpty()
                    ? "Ref: " + t.normalRange : "");

            // Colour code status
            int color;
            android.content.Context ctx = h.itemView.getContext();
            if ("high".equals(t.status) || "positive".equals(t.status)) {
                color = ctx.getResources().getColor(R.color.color_error, null);
                h.tvStatus.setText("↑");
            } else if ("low".equals(t.status)) {
                color = ctx.getResources().getColor(R.color.accent, null);
                h.tvStatus.setText("↓");
            } else {
                color = ctx.getResources().getColor(R.color.color_success, null);
                h.tvStatus.setText("✓");
            }
            h.tvValue.setTextColor(color);
            h.tvStatus.setTextColor(color);
        }

        @Override public int getItemCount() { return tests.size(); }

        static class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvValue, tvRange, tvStatus;
            VH(View v) {
                super(v);
                tvName   = v.findViewById(R.id.tv_test_name);
                tvValue  = v.findViewById(R.id.tv_test_value);
                tvRange  = v.findViewById(R.id.tv_test_range);
                tvStatus = v.findViewById(R.id.tv_test_status);
            }
        }
    }
}
