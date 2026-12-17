package com.aarogyarekha.ui.records;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.MedicalRecord;
import com.aarogyarekha.data.model.RecordResponse;
import com.aarogyarekha.databinding.ActivityEditRecordBinding;
import com.aarogyarekha.utils.SessionManager;
import java.util.HashMap;
import java.util.Map;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Screen 5 (edit) — corrects OCR-extracted or existing record fields.
 * Saves via PUT /records/{id}; the backend updates the OWNER's original
 * document in place and records the editor's identity.
 */
public class EditRecordActivity extends AppCompatActivity {

    private ActivityEditRecordBinding binding;
    private MedicalRecord record;
    private String recordId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEditRecordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                getResources().getStringArray(R.array.record_types));
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerRecordType.setAdapter(adapter);

        recordId = getIntent().getStringExtra("record_id");
        if (recordId != null) loadRecord();

        binding.btnCancel.setOnClickListener(v -> finish());
        binding.btnSaveChanges.setOnClickListener(v -> save());
    }

    private void loadRecord() {
        binding.progressBar.setVisibility(View.VISIBLE);
        ApiClient.getApiService()
                .getRecord(SessionManager.getInstance(this).getBearerToken(), recordId)
                .enqueue(new Callback<RecordResponse>() {
                    @Override public void onResponse(Call<RecordResponse> call,
                                                    Response<RecordResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success && response.body().record != null) {
                            record = response.body().record;
                            prefill();
                        } else {
                            Toast.makeText(EditRecordActivity.this,
                                    response.code() == 403
                                            ? "You do not have permission to edit this record"
                                            : "Failed to load record",
                                    Toast.LENGTH_LONG).show();
                            finish();
                        }
                    }
                    @Override public void onFailure(Call<RecordResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        Toast.makeText(EditRecordActivity.this, "Network error", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
    }

    private void prefill() {
        setSpinner(binding.spinnerRecordType, record.recordType);
        binding.etDoctorName.setText(orEmpty(record.doctorName));
        binding.etHospitalName.setText(orEmpty(record.hospitalName));
        binding.etPatientName.setText(orEmpty(record.patientName));
        binding.etLabName.setText(orEmpty(record.labName));
        binding.etDiagnosis.setText(orEmpty(record.diagnosis));
        binding.etVisitDate.setText(record.visitDate != null
                ? record.visitDate.substring(0, Math.min(10, record.visitDate.length())) : "");
        binding.etNotes.setText(orEmpty(record.notes));
    }

    private void setSpinner(Spinner spinner, String value) {
        if (value == null) return;
        ArrayAdapter<?> adapter = (ArrayAdapter<?>) spinner.getAdapter();
        for (int i = 0; i < adapter.getCount(); i++) {
            if (adapter.getItem(i).toString().equals(value)) { spinner.setSelection(i); return; }
        }
    }

    private void save() {
        if (recordId == null) return;

        Map<String, Object> body = new HashMap<>();
        body.put("recordType",    binding.spinnerRecordType.getSelectedItem().toString());
        body.put("doctorName",    txt(binding.etDoctorName));
        body.put("hospitalName",  txt(binding.etHospitalName));
        body.put("patientName",   txt(binding.etPatientName));
        body.put("labName",       txt(binding.etLabName));
        body.put("diagnosis",     txt(binding.etDiagnosis));
        String visit = txt(binding.etVisitDate);
        if (!visit.isEmpty()) body.put("visitDate", visit);
        body.put("notes",         txt(binding.etNotes));

        binding.progressBar.setVisibility(View.VISIBLE);
        binding.btnSaveChanges.setEnabled(false);
        ApiClient.getApiService()
                .updateRecord(SessionManager.getInstance(this).getBearerToken(), recordId, body)
                .enqueue(new Callback<RecordResponse>() {
                    @Override public void onResponse(Call<RecordResponse> call,
                                                    Response<RecordResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnSaveChanges.setEnabled(true);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            Toast.makeText(EditRecordActivity.this,
                                    "✓ Record updated", Toast.LENGTH_SHORT).show();
                            setResult(RESULT_OK);
                            finish();
                        } else {
                            Toast.makeText(EditRecordActivity.this,
                                    response.code() == 403
                                            ? "Edit permission missing or expired"
                                            : "Update failed",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                    @Override public void onFailure(Call<RecordResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnSaveChanges.setEnabled(true);
                        Toast.makeText(EditRecordActivity.this, "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private String txt(com.google.android.material.textfield.TextInputEditText et) {
        return et.getText().toString().trim();
    }

    private String orEmpty(String s) { return s != null ? s : ""; }

    @Override public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
