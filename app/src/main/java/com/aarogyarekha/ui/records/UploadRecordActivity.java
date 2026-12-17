package com.aarogyarekha.ui.records;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.OcrExtractResponse;
import com.aarogyarekha.databinding.ActivityUploadRecordBinding;
import com.aarogyarekha.utils.FileUtils;
import com.aarogyarekha.utils.SessionManager;
import com.google.gson.Gson;
import java.io.File;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class UploadRecordActivity extends AppCompatActivity {

    // Shared-access context (uploading into ANOTHER owner's profile)
    public static final String EXTRA_SHARED_OWNER_ID       = "shared_owner_id";
    public static final String EXTRA_SHARED_OWNER_NAME     = "shared_owner_name";
    public static final String EXTRA_SHARED_PROFILE_ID     = "shared_profile_id";
    public static final String EXTRA_SHARED_PROFILE_NAME   = "shared_profile_name";

    private ActivityUploadRecordBinding binding;
    private Uri selectedFileUri;
    private String selectedFileName;
    private File cachedFile; // kept alive until OcrReviewActivity uploads it
    private String sharedOwnerId, sharedOwnerName, sharedProfileId, sharedProfileName;

    private final ActivityResultLauncher<Intent> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (result.getResultCode() == Activity.RESULT_OK
                                && result.getData() != null) {
                            selectedFileUri  = result.getData().getData();
                            selectedFileName = FileUtils.getFileName(this, selectedFileUri);
                            binding.tvFileName.setText(selectedFileName != null
                                    ? "✓ " + selectedFileName : "✓ File selected");
                            binding.tvFileName.setVisibility(View.VISIBLE);
                            binding.btnExtract.setEnabled(true);
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUploadRecordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        binding.btnSelectFile.setOnClickListener(v -> openFilePicker());
        binding.btnExtract.setOnClickListener(v -> runOcrExtraction());
        binding.btnExtract.setEnabled(false);

        // Shared-access context (from SharedProfileActivity)
        sharedOwnerId     = getIntent().getStringExtra(EXTRA_SHARED_OWNER_ID);
        sharedOwnerName  = getIntent().getStringExtra(EXTRA_SHARED_OWNER_NAME);
        sharedProfileId   = getIntent().getStringExtra(EXTRA_SHARED_PROFILE_ID);
        sharedProfileName = getIntent().getStringExtra(EXTRA_SHARED_PROFILE_NAME);
        if (sharedOwnerId != null) {
            binding.tvSharedBanner.setVisibility(View.VISIBLE);
            binding.tvSharedBanner.setText("⇪ Uploading into " + (sharedOwnerName != null ? sharedOwnerName : "owner")
                    + "’s profile — " + (sharedProfileName != null ? sharedProfileName : ""));
        }
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"image/jpeg", "image/png", "application/pdf"});
        filePickerLauncher.launch(Intent.createChooser(intent, "Select Medical Document"));
    }

    private void runOcrExtraction() {
        if (selectedFileUri == null) return;
        setLoading(true);

        try {
            // Copy the file into app cache NOW while URI permission is still valid.
            // We keep cachedFile alive — OcrReviewActivity will use it for the upload.
            cachedFile = FileUtils.getFileFromUri(this, selectedFileUri);
            if (cachedFile == null) {
                Toast.makeText(this, "Could not read file. Try again.", Toast.LENGTH_SHORT).show();
                setLoading(false);
                return;
            }

            String mimeType = getContentResolver().getType(selectedFileUri);
            if (mimeType == null) mimeType = "application/octet-stream";

            // Send a copy to OCR — do NOT delete cachedFile after this
            RequestBody reqFile = RequestBody.create(cachedFile, MediaType.parse(mimeType));
            MultipartBody.Part part = MultipartBody.Part.createFormData(
                    "file", cachedFile.getName(), reqFile);

            RequestBody typeBody = RequestBody.create(
                    getSelectedRecordType(), MediaType.parse("text/plain"));

            final String finalMime = mimeType;
            ApiClient.getApiService()
                    .ocrExtract(SessionManager.getInstance(this).getBearerToken(), part, typeBody)
                    .enqueue(new Callback<OcrExtractResponse>() {
                        @Override
                        public void onResponse(Call<OcrExtractResponse> call,
                                               Response<OcrExtractResponse> response) {
                            setLoading(false);

                            if (response.isSuccessful() && response.body() != null
                                    && response.body().success
                                    && response.body().extracted != null) {

                                OcrExtractResponse.ExtractedData ext = response.body().extracted;
                                Gson gson = new Gson();

                                Intent intent = new Intent(UploadRecordActivity.this,
                                        OcrReviewActivity.class);

                                // Pass the CACHE FILE PATH — not the original URI.
                                // URI permissions expire; the cache path stays valid.
                                intent.putExtra("cached_file_path", cachedFile.getAbsolutePath());
                                intent.putExtra("file_name",        selectedFileName != null ? selectedFileName : cachedFile.getName());
                                intent.putExtra("file_mime",        finalMime);

                                intent.putExtra("document_type",    ext.documentType);
                                intent.putExtra("doctor_name",      ext.doctorName);
                                intent.putExtra("hospital_name",    ext.hospitalName);
                                intent.putExtra("diagnosis",        ext.diagnosis);
                                intent.putExtra("visit_date",       ext.visitDate);
                                intent.putExtra("notes",            ext.notes);
                                intent.putExtra("ocr_confidence",   ext.ocrConfidence);
                                intent.putExtra("extracted_text",   ext.extractedText);
                                intent.putExtra("patient_name",     ext.patientName);
                                intent.putExtra("lab_name",         ext.labName);
                                intent.putExtra("impression",       ext.impression);
                                intent.putExtra("scan_type",        ext.scanType);
                                intent.putExtra("body_part",        ext.bodyPart);
                                intent.putExtra("findings",         ext.findings);
                                if (ext.labTests  != null) intent.putExtra("lab_tests_json",  gson.toJson(ext.labTests));
                                if (ext.medicines != null) intent.putExtra("medicines_json",   gson.toJson(ext.medicines));

                                String activeProfile = SessionManager.getInstance(UploadRecordActivity.this)
                                        .getActiveProfile();
                                if (activeProfile != null) intent.putExtra("profile_id", activeProfile);

                                // Forward the shared-access context so the record is
                                // saved into the OWNER's collection, not the uploader's
                                if (sharedOwnerId != null) {
                                    intent.putExtra("shared_owner_id", sharedOwnerId);
                                    if (sharedOwnerName != null)
                                        intent.putExtra("shared_owner_name", sharedOwnerName);
                                    if (sharedProfileId != null)
                                        intent.putExtra("shared_profile_id", sharedProfileId);
                                    if (sharedProfileName != null)
                                        intent.putExtra("shared_profile_name", sharedProfileName);
                                }

                                startActivity(intent);
                                finish(); // cachedFile stays in app cache — OcrReviewActivity cleans up
                            } else {
                                // OCR failed — delete cache and let user retry
                                if (cachedFile != null) cachedFile.delete();
                                String msg = "OCR extraction failed. Try again.";
                                if (response.body() != null && response.body().message != null)
                                    msg = response.body().message;
                                Toast.makeText(UploadRecordActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        }

                        @Override
                        public void onFailure(Call<OcrExtractResponse> call, Throwable t) {
                            setLoading(false);
                            if (cachedFile != null) cachedFile.delete();
                            Toast.makeText(UploadRecordActivity.this,
                                    "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    });
        } catch (Exception e) {
            setLoading(false);
            if (cachedFile != null) cachedFile.delete();
            Toast.makeText(this, "Error reading file: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private String getSelectedRecordType() {
        int id = binding.rgDocumentType.getCheckedRadioButtonId();
        if (id == binding.rbLab.getId())       return "Lab Report";
        if (id == binding.rbScan.getId())      return "Scan";
        if (id == binding.rbDischarge.getId()) return "Discharge Summary";
        if (id == binding.rbBill.getId())      return "Medical Bill";
        return "Prescription";
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnExtract.setEnabled(!loading);
        binding.btnSelectFile.setEnabled(!loading);
        binding.tvStatus.setText(loading ? "Extracting with AI + OCR…" : "");
        binding.tvStatus.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    @Override
    public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
