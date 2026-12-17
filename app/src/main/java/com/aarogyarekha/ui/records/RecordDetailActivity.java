package com.aarogyarekha.ui.records;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.aarogyarekha.BuildConfig;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.BaseResponse;
import com.aarogyarekha.data.model.MedicalRecord;
import com.aarogyarekha.data.model.RecordResponse;
import com.aarogyarekha.databinding.ActivityRecordDetailBinding;
import com.aarogyarekha.utils.SessionManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RecordDetailActivity extends AppCompatActivity {

    private ActivityRecordDetailBinding binding;
    private MedicalRecord record;
    private String recordId;
    private boolean sharedCanEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRecordDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        recordId = getIntent().getStringExtra("record_id");
        sharedCanEdit = getIntent().getBooleanExtra("shared_can_edit", false);
        if (recordId != null) loadRecord();

        binding.btnDelete.setOnClickListener(v -> confirmDelete());
        binding.btnDownload.setOnClickListener(v -> viewOriginalFile());
        binding.btnSave.setOnClickListener(v -> saveToDownloads());
        binding.btnEdit.setOnClickListener(v -> {
            Intent edit = new Intent(this, EditRecordActivity.class);
            edit.putExtra("record_id", recordId);
            startActivity(edit);
        });
    }

    private void loadRecord() {
        binding.progressBar.setVisibility(View.VISIBLE);
        ApiClient.getApiService()
                .getRecord(SessionManager.getInstance(this).getBearerToken(), recordId)
                .enqueue(new Callback<RecordResponse>() {
                    @Override
                    public void onResponse(Call<RecordResponse> call,
                                           Response<RecordResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            record = response.body().record;
                            populateUI();
                        } else {
                            Toast.makeText(RecordDetailActivity.this,
                                    "Failed to load record", Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override
                    public void onFailure(Call<RecordResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        Toast.makeText(RecordDetailActivity.this,
                                "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void populateUI() {
        if (record == null) return;
        if (getSupportActionBar() != null)
            getSupportActionBar().setTitle(record.getDisplayTitle());

        binding.tvRecordType.setText(record.recordType != null ? record.recordType : "Record");
        binding.tvDoctorName.setText(notEmpty(record.doctorName) ? "Dr. " + record.doctorName : "—");
        binding.tvHospitalName.setText(notEmpty(record.hospitalName) ? record.hospitalName : "—");
        binding.tvDiagnosis.setText(notEmpty(record.diagnosis) ? record.diagnosis : "—");
        binding.tvVisitDate.setText(notEmpty(record.visitDate)
                ? record.visitDate.substring(0, Math.min(10, record.visitDate.length())) : "—");
        binding.tvNotes.setText(notEmpty(record.notes) ? record.notes : "—");

        if (record.ocrProcessed) {
            binding.tvOcrStatus.setText("AI Processed");
            binding.tvOcrStatus.setVisibility(View.VISIBLE);
        }

        // ── Attribution — who uploaded / last edited this record ─────────────
        binding.tvUploadedBy.setText(notEmpty(record.uploadedByName)
                ? record.uploadedByName
                : (record.uploadedByUserId != null ? record.uploadedByUserId : "Record owner"));
        binding.tvEditedBy.setText(notEmpty(record.lastEditedByName)
                ? record.lastEditedByName + (notEmpty(record.lastEditedAt)
                        ? " · " + record.lastEditedAt.substring(0, Math.min(16, record.lastEditedAt.length())).replace('T', ' ')
                        : "")
                : "—");

        // ── Edit button — owner/uploader always, recipient only with edit permission ──
        String uid = SessionManager.getInstance(this).getUserId();
        boolean isOwnerOrUploader =
                (uid != null && record.ownerUserId != null && uid.equals(record.ownerUserId))
                || (uid != null && record.uploadedByUserId != null && uid.equals(record.uploadedByUserId));
        binding.btnEdit.setVisibility(isOwnerOrUploader || sharedCanEdit ? View.VISIBLE : View.GONE);

        // Recipients without ownership never see the destructive action
        binding.btnDelete.setVisibility(isOwnerOrUploader ? View.VISIBLE : View.GONE);

        // ── Download card ─────────────────────────────────────────────────────
        if (notEmpty(record.filePath) || notEmpty(record.fileOriginalName)) {
            String fname = notEmpty(record.fileOriginalName) ? record.fileOriginalName : "document";
            binding.tvFileName.setText(fname);
            String mime = notEmpty(record.fileMimeType) ? record.fileMimeType : "";
            String typeLabel;
            if (mime.contains("pdf"))        typeLabel = "PDF Document";
            else if (mime.contains("png"))   typeLabel = "PNG Image";
            else if (mime.contains("jpeg") || mime.contains("jpg")) typeLabel = "JPEG Image";
            else if (fname.toLowerCase().endsWith(".pdf")) typeLabel = "PDF Document";
            else                             typeLabel = "Document";
            binding.tvFileSubtitle.setText(typeLabel + " · View or save to Downloads");
            binding.cardDownload.setAlpha(1.0f);
            binding.btnDownload.setEnabled(true);
            binding.btnDownload.setText("View");
            binding.btnSave.setEnabled(true);
            binding.btnSave.setText("Save");
        } else {
            binding.tvFileName.setText("Original file not available");
            binding.tvFileSubtitle.setText("This record was saved before file storage was enabled");
            binding.cardDownload.setAlpha(0.45f);
            binding.btnDownload.setEnabled(false);
            binding.btnDownload.setText("View");
            binding.btnSave.setEnabled(false);
            binding.btnSave.setText("Save");
        }

        // ── Medicines table ───────────────────────────────────────────────────
        if (record.medicines != null && !record.medicines.isEmpty()) {
            binding.cardMedicines.setVisibility(View.VISIBLE);
            binding.tableMedicines.removeAllViews();
            addTableHeader(binding.tableMedicines, "Medicine", "Dosage", "Frequency", "Duration");
            int row = 0;
            for (MedicalRecord.Medicine m : record.medicines) {
                addTableRow(binding.tableMedicines, row++,
                        safe(m.name), safe(m.dosage), safe(m.frequency), safe(m.duration));
            }
        }

        // ── Lab tests table ───────────────────────────────────────────────────
        if (record.labTests != null && !record.labTests.isEmpty()) {
            binding.cardLabTests.setVisibility(View.VISIBLE);
            binding.tableLabTests.removeAllViews();
            addLabHeader(binding.tableLabTests);
            int row = 0;
            for (MedicalRecord.LabTest t : record.labTests) {
                addLabRow(binding.tableLabTests, row++, t);
            }
        }

        // ── Scan ──────────────────────────────────────────────────────────────
        if (notEmpty(record.scanType)) {
            binding.tvScanType.setText(record.scanType);
            binding.tvFindings.setText(notEmpty(record.findings) ? record.findings : "—");
            binding.cardScan.setVisibility(View.VISIBLE);
        }

        // ── Discharge ─────────────────────────────────────────────────────────
        if (notEmpty(record.admissionDate)) {
            binding.tvAdmissionDate.setText(record.admissionDate);
            binding.tvDischargeDate.setText(notEmpty(record.dischargeDate) ? record.dischargeDate : "—");
            binding.tvTreatmentSummary.setText(notEmpty(record.treatmentSummary) ? record.treatmentSummary : "—");
            binding.cardDischarge.setVisibility(View.VISIBLE);
        }
    }

    // ── Table helpers ─────────────────────────────────────────────────────────

    private void addTableHeader(TableLayout table, String... cols) {
        TableRow row = new TableRow(this);
        row.setBackgroundColor(getColor(com.aarogyarekha.R.color.primary));
        for (String col : cols) {
            TextView tv = makeCellW(col, true, 1f);
            tv.setTextColor(Color.WHITE);
            row.addView(tv);
        }
        table.addView(row);
    }

    private void addTableRow(TableLayout table, int rowIndex, String... cols) {
        TableRow row = new TableRow(this);
        row.setBackgroundColor(rowIndex % 2 == 0 ? Color.WHITE : 0xFFF0F4FF);
        for (String col : cols) {
            row.addView(makeCellW(col, false, 1f));
        }
        table.addView(row);
    }

    private void addLabHeader(TableLayout table) {
        TableRow row = new TableRow(this);
        row.setBackgroundColor(getColor(com.aarogyarekha.R.color.primary));
        // Weights: Test=2.5, Result=1.5, Unit=1, Ref.Range=2, Status=1
        String[] headers = {"Test", "Result", "Unit", "Ref. Range", "Status"};
        float[]  weights = {2.5f,   1.5f,     1.0f,  2.0f,          1.0f};
        for (int i = 0; i < headers.length; i++) {
            TextView tv = makeCellW(headers[i], true, weights[i]);
            tv.setTextColor(Color.WHITE);
            row.addView(tv);
        }
        table.addView(row);
    }

    private void addLabRow(TableLayout table, int rowIndex, MedicalRecord.LabTest t) {
        TableRow row = new TableRow(this);
        row.setBackgroundColor(rowIndex % 2 == 0 ? Color.WHITE : 0xFFF0F4FF);

        String status = resolveStatus(t);
        // Strip trailing H/L flag from displayed value
        String rawVal = safe(t.value).trim();
        String dispVal = rawVal;
        if (rawVal.length() > 1) {
            char last = rawVal.charAt(rawVal.length() - 1);
            if (last == 'H' || last == 'h' || last == 'L' || last == 'l')
                dispVal = rawVal.substring(0, rawVal.length() - 1);
        }

        // Test name — most space (weight 2.5)
        row.addView(makeCellW(safe(t.testName), false, 2.5f));

        // Value — colour-coded (weight 1.5)
        TextView tvVal = makeCellW(dispVal, true, 1.5f);
        tvVal.setTextColor(statusColor(status));
        row.addView(tvVal);

        row.addView(makeCellW(safe(t.unit), false, 1.0f));
        row.addView(makeCellW(safe(t.normalRange), false, 2.0f));

        // Status badge (weight 1)
        TextView tvStatus = makeCellW(statusLabel(status), true, 1.0f);
        tvStatus.setGravity(Gravity.CENTER);
        int[] colors = statusBgFg(status);
        tvStatus.setBackgroundColor(colors[0]);
        tvStatus.setTextColor(colors[1]);
        row.addView(tvStatus);
        table.addView(row);
    }

    private int statusColor(String status) {
        if ("high".equalsIgnoreCase(status) || "positive".equalsIgnoreCase(status))
            return getColor(com.aarogyarekha.R.color.color_error);
        if ("low".equalsIgnoreCase(status))
            return getColor(com.aarogyarekha.R.color.accent);
        return getColor(com.aarogyarekha.R.color.color_success);
    }

    private String statusLabel(String status) {
        if ("high".equalsIgnoreCase(status) || "positive".equalsIgnoreCase(status)) return "HIGH ↑";
        if ("low".equalsIgnoreCase(status)) return "LOW ↓";
        return "OK";
    }

    private int[] statusBgFg(String status) {
        if ("high".equalsIgnoreCase(status) || "positive".equalsIgnoreCase(status))
            return new int[]{0xFFFFEBEE, getColor(com.aarogyarekha.R.color.color_error)};
        if ("low".equalsIgnoreCase(status))
            return new int[]{0xFFEDE7F6, getColor(com.aarogyarekha.R.color.accent)};
        return new int[]{0xFFE8F5E9, getColor(com.aarogyarekha.R.color.color_success)};
    }

    /** Re-derive status: check raw value string for trailing H/L flag first,
     *  then numeric comparison with normalRange, then fall back to stored status. */
    private String resolveStatus(MedicalRecord.LabTest t) {
        String val = t.value != null ? t.value.trim() : "";

        // Trailing H / L flag (e.g. "134L", "4.9H")
        if (val.endsWith("H") || val.endsWith("h")) return "high";
        if (val.endsWith("L") || val.endsWith("l")) return "low";

        // Numeric range comparison
        if (t.normalRange != null && !t.normalRange.isEmpty()) {
            try {
                double numVal = Double.parseDouble(val.replaceAll("[^0-9.]", ""));
                String[] parts = t.normalRange.split("[\\-–—to]+");
                if (parts.length == 2) {
                    double lo = Double.parseDouble(parts[0].trim().replaceAll("[^0-9.]", ""));
                    double hi = Double.parseDouble(parts[1].trim().replaceAll("[^0-9.]", ""));
                    if (numVal < lo) return "low";
                    if (numVal > hi) return "high";
                    return "normal";
                }
            } catch (NumberFormatException ignored) {}
        }

        // Fall back to stored status
        return t.status != null && !t.status.isEmpty() ? t.status : "normal";
    }

    private TextView makeCell(String text, boolean bold) {
        return makeCellW(text, bold, 1f);
    }

    private TextView makeCellW(String text, boolean bold, float weight) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setPadding(8, 7, 8, 7);
        tv.setTextColor(getColor(com.aarogyarekha.R.color.text_primary));
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        TableRow.LayoutParams lp = new TableRow.LayoutParams(
                0, TableRow.LayoutParams.WRAP_CONTENT, weight);
        tv.setLayoutParams(lp);
        return tv;
    }

    // ── Download original file ────────────────────────────────────────────────

    private void viewOriginalFile() { fetchFile("view"); }

    private void saveToDownloads() { fetchFile("save"); }

    /** Fetches the file from the backend, then either opens it or saves to Downloads. */
    private void fetchFile(String mode) {
        if (recordId == null) return;
        final boolean isSave = "save".equals(mode);
        binding.btnDownload.setEnabled(false);
        binding.btnSave.setEnabled(false);
        binding.btnDownload.setText("…");

        ApiClient.getApiService()
                .downloadFile(SessionManager.getInstance(this).getBearerToken(), recordId)
                .enqueue(new Callback<ResponseBody>() {
                    @Override
                    public void onResponse(Call<ResponseBody> call,
                                           Response<ResponseBody> response) {
                        binding.btnDownload.setEnabled(true);
                        binding.btnSave.setEnabled(true);
                        binding.btnDownload.setText("View");

                        if (response.isSuccessful() && response.body() != null) {
                            try {
                                String fname = notEmpty(record != null ? record.fileOriginalName : null)
                                        ? record.fileOriginalName : "document_" + recordId;
                                String mime = response.headers().get("Content-Type");
                                if (mime == null || mime.contains("octet")) {
                                    mime = (record != null && notEmpty(record.fileMimeType))
                                            ? record.fileMimeType : guessMime(fname);
                                }
                                mime = mime.split(";")[0].trim();

                                if (isSave) {
                                    saveViaMediaStore(fname, mime, response.body().byteStream());
                                } else {
                                    openInViewer(fname, mime, response.body().byteStream());
                                }
                            } catch (Exception e) {
                                Toast.makeText(RecordDetailActivity.this,
                                        "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        } else {
                            Toast.makeText(RecordDetailActivity.this,
                                    response.code() == 404
                                            ? "File not found on server"
                                            : "Download failed (" + response.code() + ")",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override
                    public void onFailure(Call<ResponseBody> call, Throwable t) {
                        binding.btnDownload.setEnabled(true);
                        binding.btnSave.setEnabled(true);
                        binding.btnDownload.setText("View");
                        Toast.makeText(RecordDetailActivity.this,
                                "Network error. Try again.", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /** Saves the stream into the system Downloads collection — visible in the
     *  device's Downloads app and any file manager. No permission needed on API 29+. */
    private void saveViaMediaStore(String fileName, String mime, InputStream is) throws Exception {
        android.content.ContentValues values = new android.content.ContentValues();
        values.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(android.provider.MediaStore.Downloads.MIME_TYPE, mime);
        values.put(android.provider.MediaStore.Downloads.IS_PENDING, 1);

        android.net.Uri collection = android.provider.MediaStore.Downloads.getContentUri(
                android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY);
        android.net.Uri itemUri = getContentResolver().insert(collection, values);
        if (itemUri == null) throw new Exception("Could not create Downloads entry");

        try (java.io.OutputStream os = getContentResolver().openOutputStream(itemUri)) {
            if (os == null) throw new Exception("Could not open output stream");
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) != -1) os.write(buf, 0, len);
        }

        values.clear();
        values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0);
        getContentResolver().update(itemUri, values, null, null);

        Toast.makeText(this, "✓ Saved to Downloads: " + fileName, Toast.LENGTH_LONG).show();
    }

    /** Saves to app-private dir and opens with the device viewer. */
    private void openInViewer(String fileName, String mime, InputStream is) throws Exception {
        File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir != null && !dir.exists()) dir.mkdirs();
        File outFile = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) != -1) fos.write(buf, 0, len);
        }
        Uri uri = FileProvider.getUriForFile(this,
                BuildConfig.APPLICATION_ID + ".fileprovider", outFile);
        Intent open = new Intent(Intent.ACTION_VIEW);
        open.setDataAndType(uri, mime);
        open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(open, "Open with"));
    }

    private String guessMime(String fileName) {
        String lower = fileName != null ? fileName.toLowerCase() : "";
        if (lower.endsWith(".pdf"))  return "application/pdf";
        if (lower.endsWith(".png"))  return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Delete Record")
                .setMessage("Are you sure? This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> deleteRecord())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteRecord() {
        binding.btnDelete.setEnabled(false);
        binding.btnDelete.setText("Deleting…");
        ApiClient.getApiService()
                .deleteRecord(SessionManager.getInstance(this).getBearerToken(), recordId)
                .enqueue(new Callback<BaseResponse>() {
                    @Override
                    public void onResponse(Call<BaseResponse> call, Response<BaseResponse> response) {
                        binding.btnDelete.setEnabled(true);
                        binding.btnDelete.setText("Delete Record");
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            Toast.makeText(RecordDetailActivity.this,
                                    "Record deleted", Toast.LENGTH_SHORT).show();
                            setResult(RESULT_OK);
                            finish();
                        } else {
                            String msg = response.code() == 403
                                    ? "Access denied" : response.code() == 404
                                    ? "Record not found" : "Delete failed";
                            if (response.body() != null && response.body().message != null)
                                msg = response.body().message;
                            Toast.makeText(RecordDetailActivity.this, msg, Toast.LENGTH_LONG).show();
                        }
                    }
                    @Override
                    public void onFailure(Call<BaseResponse> call, Throwable t) {
                        binding.btnDelete.setEnabled(true);
                        binding.btnDelete.setText("Delete Record");
                        Toast.makeText(RecordDetailActivity.this,
                                "Network error. Try again.", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private boolean notEmpty(String s) { return s != null && !s.isEmpty(); }
    private String safe(String s) { return s != null ? s : ""; }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh after returning from EditRecordActivity so corrections show immediately
        if (recordId != null) loadRecord();
    }

    @Override
    public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
