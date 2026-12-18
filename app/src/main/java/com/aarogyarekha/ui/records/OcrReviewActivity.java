package com.aarogyarekha.ui.records;

import android.app.Dialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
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
    private String profileId, profileName, ocrConfidence, extractedText;
    private String fileUriStr, fileName, fileMime;
    private String sharedOwnerId, sharedOwnerName, sharedProfileId, sharedProfileName;

    // These lists are the LIVE editable data — the adapters read/write them directly
    private final List<MedicalRecord.LabTest> labTests   = new ArrayList<>();
    private final List<MedicalRecord.Medicine> medicines  = new ArrayList<>();
    private final List<FamilyProfile> availableProfiles   = new ArrayList<>();

    private EditableLabTestAdapter labAdapter;
    private EditableMedicineAdapter medAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOcrReviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Review & Edit Extracted Data");
        }

        // ── Read intent extras ────────────────────────────────────────────────
        profileId         = getIntent().getStringExtra("profile_id");
        ocrConfidence     = getIntent().getStringExtra("ocr_confidence");
        extractedText     = getIntent().getStringExtra("extracted_text");
        fileUriStr        = getIntent().getStringExtra("cached_file_path");
        fileName          = getIntent().getStringExtra("file_name");
        fileMime          = getIntent().getStringExtra("file_mime");
        sharedOwnerId     = getIntent().getStringExtra("shared_owner_id");
        sharedOwnerName   = getIntent().getStringExtra("shared_owner_name");
        sharedProfileId   = getIntent().getStringExtra("shared_profile_id");
        sharedProfileName = getIntent().getStringExtra("shared_profile_name");

        String docType    = getIntent().getStringExtra("document_type");
        String doctorName = getIntent().getStringExtra("doctor_name");
        String hospital   = getIntent().getStringExtra("hospital_name");
        String diagnosis  = getIntent().getStringExtra("diagnosis");
        String visitDate  = getIntent().getStringExtra("visit_date");
        String notes      = getIntent().getStringExtra("notes");
        String patientName = getIntent().getStringExtra("patient_name");
        String labName    = getIntent().getStringExtra("lab_name");
        String impression = getIntent().getStringExtra("impression");

        // ── Parse complex objects from JSON ───────────────────────────────────
        Gson gson = new Gson();
        String labTestsJson  = getIntent().getStringExtra("lab_tests_json");
        String medicinesJson = getIntent().getStringExtra("medicines_json");
        if (labTestsJson != null) {
            Type t = new TypeToken<List<MedicalRecord.LabTest>>(){}.getType();
            List<MedicalRecord.LabTest> parsed = gson.fromJson(labTestsJson, t);
            if (parsed != null) labTests.addAll(parsed);
        }
        if (medicinesJson != null) {
            Type t = new TypeToken<List<MedicalRecord.Medicine>>(){}.getType();
            List<MedicalRecord.Medicine> parsed = gson.fromJson(medicinesJson, t);
            if (parsed != null) medicines.addAll(parsed);
        }

        // ── Pre-fill scalar fields ────────────────────────────────────────────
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

        // ── Editable Lab Tests ────────────────────────────────────────────────
        labAdapter = new EditableLabTestAdapter(labTests);
        binding.rvLabTests.setLayoutManager(new LinearLayoutManager(this));
        binding.rvLabTests.setAdapter(labAdapter);
        binding.rvLabTests.setNestedScrollingEnabled(false);
        // Always show card so the user can add rows even if OCR found none
        binding.cardLabTests.setVisibility(View.VISIBLE);

        binding.btnAddLabRow.setOnClickListener(v -> {
            labTests.add(new MedicalRecord.LabTest());
            labAdapter.notifyItemInserted(labTests.size() - 1);
        });

        // ── Editable Medicines ────────────────────────────────────────────────
        medAdapter = new EditableMedicineAdapter(medicines);
        binding.rvMedicines.setLayoutManager(new LinearLayoutManager(this));
        binding.rvMedicines.setAdapter(medAdapter);
        binding.rvMedicines.setNestedScrollingEnabled(false);
        binding.cardMedicines.setVisibility(View.VISIBLE);

        binding.btnAddMedicineRow.setOnClickListener(v -> {
            medicines.add(new MedicalRecord.Medicine());
            medAdapter.notifyItemInserted(medicines.size() - 1);
        });

        // ── Profile selector ──────────────────────────────────────────────────
        if (sharedOwnerId != null) {
            binding.cardProfileSelect.setVisibility(View.GONE);
            binding.tvSharedBanner.setVisibility(View.VISIBLE);
            binding.tvSharedBanner.setText("⇪ Saving into "
                    + (sharedOwnerName != null ? sharedOwnerName : "owner")
                    + "'s profile — "
                    + (sharedProfileName != null ? sharedProfileName : ""));
            profileId = null;
        } else {
            updateProfileDisplay();
            binding.btnSelectProfile.setOnClickListener(v2 -> showProfileSelector());
            loadProfiles();
        }

        binding.btnSaveRecord.setOnClickListener(v -> saveRecord());
        binding.btnCancel.setOnClickListener(v -> finish());
    }

    // ── Profile helpers (unchanged from before) ───────────────────────────────

    private void loadProfiles() {
        ApiClient.getApiService()
                .getProfiles(SessionManager.getInstance(this).getBearerToken())
                .enqueue(new Callback<ProfileListResponse>() {
                    @Override public void onResponse(Call<ProfileListResponse> call,
                                                    Response<ProfileListResponse> response) {
                        if (response.isSuccessful() && response.body() != null
                                && response.body().profiles != null) {
                            availableProfiles.addAll(response.body().profiles);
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
        RecyclerView rv = dialog.findViewById(R.id.rv_profiles);
        Button btnAdd   = dialog.findViewById(R.id.btn_add_profile);
        Button btnClose = dialog.findViewById(R.id.btn_close);
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int vt) {
                View v = getLayoutInflater().inflate(R.layout.item_profile_selector, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int pos) {
                FamilyProfile p = availableProfiles.get(pos);
                String dn = (p.actualName != null && !p.actualName.isEmpty()) ? p.actualName : p.profileName;
                ((TextView) h.itemView.findViewById(R.id.tv_profile_name_sel)).setText(dn);
                ((TextView) h.itemView.findViewById(R.id.tv_profile_details_sel))
                        .setText(p.age + " yrs • " + (p.gender != null ? p.gender : "") + " • " + (p.relationship != null ? p.relationship : ""));
                h.itemView.findViewById(R.id.tv_check).setVisibility(p.id.equals(profileId) ? View.VISIBLE : View.GONE);
                h.itemView.setOnClickListener(v -> {
                    profileId = p.id; profileName = dn;
                    SessionManager.getInstance(OcrReviewActivity.this).setActiveProfile(p.id);
                    updateProfileDisplay(); dialog.dismiss();
                });
            }
            @Override public int getItemCount() { return availableProfiles.size(); }
        });
        btnAdd.setOnClickListener(v -> { dialog.dismiss(); showCreateProfileDialog(); });
        btnClose.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void showCreateProfileDialog() {
        Dialog dialog = new Dialog(this);
        dialog.setContentView(R.layout.dialog_add_profile);
        dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        com.google.android.material.textfield.TextInputEditText etActual = dialog.findViewById(R.id.et_actual_name);
        com.google.android.material.textfield.TextInputEditText etAge = dialog.findViewById(R.id.et_age);
        android.widget.AutoCompleteTextView etRelation = dialog.findViewById(R.id.et_relationship);
        android.widget.AutoCompleteTextView etGender   = dialog.findViewById(R.id.et_gender);
        android.widget.AutoCompleteTextView etBlood    = dialog.findViewById(R.id.et_blood_group);
        com.google.android.material.button.MaterialButton btnSave   = dialog.findViewById(R.id.btn_save_profile);
        com.google.android.material.button.MaterialButton btnCancel = dialog.findViewById(R.id.btn_cancel);
        if (etRelation != null) etRelation.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, getResources().getStringArray(R.array.relationships)));
        if (etGender   != null) etGender.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, getResources().getStringArray(R.array.genders)));
        if (etBlood    != null) etBlood.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, getResources().getStringArray(R.array.blood_groups)));
        if (btnCancel != null) btnCancel.setOnClickListener(v -> { dialog.dismiss(); showProfileSelector(); });
        if (btnSave   != null) btnSave.setOnClickListener(v -> {
            String actual = etActual != null ? etActual.getText().toString().trim() : "";
            String ageStr = etAge    != null ? etAge.getText().toString().trim()    : "";
            if (actual.isEmpty()) { Toast.makeText(this, "Full name required", Toast.LENGTH_SHORT).show(); return; }
            int age; try { age = Integer.parseInt(ageStr); } catch (NumberFormatException e) { Toast.makeText(this, "Valid age required", Toast.LENGTH_SHORT).show(); return; }
            ProfileRequest req = new ProfileRequest();
            req.profileName = actual; req.actualName = actual; req.age = age;
            req.gender = etGender != null && !etGender.getText().toString().isEmpty() ? etGender.getText().toString() : "Female";
            req.bloodGroup = etBlood != null && !etBlood.getText().toString().isEmpty() ? etBlood.getText().toString() : "Unknown";
            req.relationship = etRelation != null && !etRelation.getText().toString().isEmpty() ? etRelation.getText().toString() : "Self";
            btnSave.setEnabled(false);
            final String dn = actual;
            ApiClient.getApiService().createProfile(SessionManager.getInstance(this).getBearerToken(), req)
                    .enqueue(new Callback<ProfileResponse>() {
                        @Override public void onResponse(Call<ProfileResponse> c, Response<ProfileResponse> r) {
                            dialog.dismiss();
                            if (r.isSuccessful() && r.body() != null && r.body().success && r.body().profile != null) {
                                FamilyProfile created = r.body().profile;
                                profileId = created.id; profileName = dn;
                                SessionManager.getInstance(OcrReviewActivity.this).setActiveProfile(profileId);
                                availableProfiles.add(created); updateProfileDisplay();
                                Toast.makeText(OcrReviewActivity.this, "Profile created!", Toast.LENGTH_SHORT).show();
                            } else Toast.makeText(OcrReviewActivity.this, "Failed to create profile", Toast.LENGTH_SHORT).show();
                        }
                        @Override public void onFailure(Call<ProfileResponse> c, Throwable t) {
                            dialog.dismiss(); Toast.makeText(OcrReviewActivity.this, "Network error", Toast.LENGTH_SHORT).show();
                        }
                    });
        });
        dialog.show();
    }

    private void showConfidenceBadge(String confidence) {
        if ("high".equals(confidence)) {
            binding.tvConfidence.setText("✓  High confidence — review and edit if needed, then save");
            binding.tvConfidence.setBackgroundResource(R.drawable.bg_badge_green);
        } else if ("low".equals(confidence)) {
            binding.tvConfidence.setText("⚠  Low confidence — please review all values carefully");
            binding.tvConfidence.setBackgroundResource(R.drawable.bg_badge_yellow);
        } else {
            binding.tvConfidence.setText("✎  No text detected — fill in values manually");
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

    // ── Save — reads live data from adapters (which contain the user's edits) ──

    private void saveRecord() {
        if (sharedOwnerId == null && (profileId == null || profileId.isEmpty())) {
            showProfileSelector();
            return;
        }

        String doctorName  = binding.etDoctorName.getText().toString().trim();
        String hospital    = binding.etHospitalName.getText().toString().trim();
        String patientName = binding.etPatientName.getText().toString().trim();
        String labName     = binding.etLabName.getText().toString().trim();
        String diagnosis   = binding.etDiagnosis.getText().toString().trim();
        String visitDate   = binding.etVisitDate.getText().toString().trim();
        String notes       = binding.etNotes.getText().toString().trim();
        String recordType  = binding.spinnerRecordType.getSelectedItem().toString();

        // ── Collect edited lab tests from the adapter ─────────────────────────
        List<MedicalRecord.LabTest> finalLabs = labAdapter.collectAll();
        // Remove blank rows (test name empty)
        List<MedicalRecord.LabTest> cleanLabs = new ArrayList<>();
        for (MedicalRecord.LabTest t : finalLabs) {
            if (t.testName != null && !t.testName.trim().isEmpty()) cleanLabs.add(t);
        }

        // ── Collect edited medicines from the adapter ─────────────────────────
        List<MedicalRecord.Medicine> finalMeds = medAdapter.collectAll();
        List<MedicalRecord.Medicine> cleanMeds = new ArrayList<>();
        for (MedicalRecord.Medicine m : finalMeds) {
            if (m.name != null && !m.name.trim().isEmpty()) cleanMeds.add(m);
        }

        setLoading(true);

        try {
            Gson gson = new Gson();
            Map<String, RequestBody> fields = new HashMap<>();

            if (sharedOwnerId != null) {
                fields.put("ownerUserId", toBody(sharedOwnerId));
                fields.put("profileId",   toBody(sharedProfileId != null ? sharedProfileId : ""));
            } else {
                String userId = SessionManager.getInstance(this).getUserId();
                fields.put("ownerUserId", toBody(userId != null ? userId : ""));
                fields.put("profileId",   toBody(profileId));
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

            if (!cleanLabs.isEmpty())
                fields.put("labTests",  toBody(gson.toJson(cleanLabs)));
            if (!cleanMeds.isEmpty())
                fields.put("medicines", toBody(gson.toJson(cleanMeds)));

            MultipartBody.Part filePart = null;
            if (fileUriStr != null && !fileUriStr.isEmpty()) {
                try {
                    File f = new File(fileUriStr);
                    if (f.exists() && f.length() > 0) {
                        String mime = fileMime != null ? fileMime : "application/octet-stream";
                        filePart = MultipartBody.Part.createFormData(
                                "file", fileName != null ? fileName : f.getName(),
                                RequestBody.create(f, MediaType.parse(mime)));
                    }
                } catch (Exception e) {
                    android.util.Log.w("OcrReview", "File attach failed: " + e.getMessage());
                }
            }

            final MultipartBody.Part fp = filePart;
            ApiClient.getApiService()
                    .uploadRecord(SessionManager.getInstance(this).getBearerToken(), fields, fp)
                    .enqueue(new Callback<RecordResponse>() {
                        @Override public void onResponse(Call<RecordResponse> call,
                                                        Response<RecordResponse> response) {
                            setLoading(false);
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
                        @Override public void onFailure(Call<RecordResponse> call, Throwable t) {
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

    @Override public boolean onSupportNavigateUp() { onBackPressed(); return true; }

    // ══════════════════════════════════════════════════════════════════════════
    // Editable Lab Test Adapter
    // Each row is an inline form with EditTexts for name / value / unit / range.
    // Changes are written back into the underlying List<LabTest> in real time
    // via TextWatchers so collectAll() just returns the already-updated list.
    // ══════════════════════════════════════════════════════════════════════════
    static class EditableLabTestAdapter
            extends RecyclerView.Adapter<EditableLabTestAdapter.VH> {

        private final List<MedicalRecord.LabTest> items;

        EditableLabTestAdapter(List<MedicalRecord.LabTest> items) { this.items = items; }

        /** Call before saving — returns the live list (already updated by watchers). */
        List<MedicalRecord.LabTest> collectAll() { return items; }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_lab_test_edit, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(VH h, int pos) {
            MedicalRecord.LabTest t = items.get(pos);

            // Set text without triggering old watcher
            h.setIgnore(true);
            h.etName.setText(t.testName  != null ? t.testName  : "");
            h.etValue.setText(t.value    != null ? t.value     : "");
            h.etUnit.setText(t.unit      != null ? t.unit      : "");
            h.etRange.setText(t.normalRange != null ? t.normalRange : "");
            h.setIgnore(false);

            // Watchers write directly into the model object
            h.watch(h.etName,  s -> { if (!h.ignoring) t.testName    = s; });
            h.watch(h.etValue, s -> { if (!h.ignoring) t.value       = s; });
            h.watch(h.etUnit,  s -> { if (!h.ignoring) t.unit        = s; });
            h.watch(h.etRange, s -> { if (!h.ignoring) t.normalRange = s; });

            h.btnDelete.setOnClickListener(v -> {
                int p2 = h.getAdapterPosition();
                if (p2 != RecyclerView.NO_ID && p2 < items.size()) {
                    items.remove(p2);
                    notifyItemRemoved(p2);
                }
            });
        }

        @Override public int getItemCount() { return items.size(); }

        static class VH extends RecyclerView.ViewHolder {
            EditText etName, etValue, etUnit, etRange;
            ImageButton btnDelete;
            boolean ignoring = false;
            private final List<TextWatcher> watchers = new ArrayList<>();

            VH(View v) {
                super(v);
                etName   = v.findViewById(R.id.et_test_name);
                etValue  = v.findViewById(R.id.et_test_value);
                etUnit   = v.findViewById(R.id.et_test_unit);
                etRange  = v.findViewById(R.id.et_test_range);
                btnDelete = v.findViewById(R.id.btn_delete_row);
            }

            void setIgnore(boolean b) { ignoring = b; }

            void watch(EditText et, java.util.function.Consumer<String> onChanged) {
                // Remove previous watcher from this field before adding a new one
                for (TextWatcher w : watchers) et.removeTextChangedListener(w);
                TextWatcher tw = new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                    public void onTextChanged(CharSequence s, int a, int b, int c) {}
                    public void afterTextChanged(Editable s) { onChanged.accept(s.toString().trim()); }
                };
                watchers.add(tw);
                et.addTextChangedListener(tw);
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // Editable Medicine Adapter — same pattern as lab tests
    // ══════════════════════════════════════════════════════════════════════════
    static class EditableMedicineAdapter
            extends RecyclerView.Adapter<EditableMedicineAdapter.VH> {

        private final List<MedicalRecord.Medicine> items;

        EditableMedicineAdapter(List<MedicalRecord.Medicine> items) { this.items = items; }

        List<MedicalRecord.Medicine> collectAll() { return items; }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_medicine_edit, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(VH h, int pos) {
            MedicalRecord.Medicine m = items.get(pos);

            h.setIgnore(true);
            h.etName.setText(m.name        != null ? m.name      : "");
            h.etDosage.setText(m.dosage    != null ? m.dosage    : "");
            h.etFreq.setText(m.frequency   != null ? m.frequency : "");
            h.etDuration.setText(m.duration != null ? m.duration : "");
            h.setIgnore(false);

            h.watch(h.etName,     s -> { if (!h.ignoring) m.name      = s; });
            h.watch(h.etDosage,   s -> { if (!h.ignoring) m.dosage    = s; });
            h.watch(h.etFreq,     s -> { if (!h.ignoring) m.frequency = s; });
            h.watch(h.etDuration, s -> { if (!h.ignoring) m.duration  = s; });

            h.btnDelete.setOnClickListener(v -> {
                int p2 = h.getAdapterPosition();
                if (p2 != RecyclerView.NO_ID && p2 < items.size()) {
                    items.remove(p2);
                    notifyItemRemoved(p2);
                }
            });
        }

        @Override public int getItemCount() { return items.size(); }

        static class VH extends RecyclerView.ViewHolder {
            EditText etName, etDosage, etFreq, etDuration;
            ImageButton btnDelete;
            boolean ignoring = false;
            private final List<TextWatcher> watchers = new ArrayList<>();

            VH(View v) {
                super(v);
                etName     = v.findViewById(R.id.et_med_name);
                etDosage   = v.findViewById(R.id.et_med_dosage);
                etFreq     = v.findViewById(R.id.et_med_frequency);
                etDuration = v.findViewById(R.id.et_med_duration);
                btnDelete  = v.findViewById(R.id.btn_delete_med_row);
            }

            void setIgnore(boolean b) { ignoring = b; }

            void watch(EditText et, java.util.function.Consumer<String> onChanged) {
                for (TextWatcher w : watchers) et.removeTextChangedListener(w);
                TextWatcher tw = new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                    public void onTextChanged(CharSequence s, int a, int b, int c) {}
                    public void afterTextChanged(Editable s) { onChanged.accept(s.toString().trim()); }
                };
                watchers.add(tw);
                et.addTextChangedListener(tw);
            }
        }
    }
}
