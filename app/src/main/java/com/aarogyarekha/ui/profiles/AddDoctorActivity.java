package com.aarogyarekha.ui.profiles;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AddDoctorRequest;
import com.aarogyarekha.data.model.BaseResponse;
import com.aarogyarekha.data.model.DoctorLookupResponse;
import com.aarogyarekha.databinding.ActivityAddDoctorBinding;
import com.aarogyarekha.utils.SessionManager;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Add Doctor screen — email-driven with full inline validation.
 *
 * Error cases handled (all surfaced as inline TextInputLayout errors,
 * keeping focus on the email field and never clearing its content):
 *   1. Empty / malformed email
 *   2. No registered account with that email
 *   3. Account exists but is not a doctor
 *   4. Doctor exists but pending verification
 *   5. Doctor already added
 */
public class AddDoctorActivity extends AppCompatActivity {

    private ActivityAddDoctorBinding binding;
    private String verifiedDoctorId; // only set after a successful lookup

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddDoctorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        binding.btnCheckEmail.setOnClickListener(v -> checkEmail());
        binding.btnAddDoctor.setOnClickListener(v -> addDoctor());
        binding.etDoctorEmail.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                checkEmail();
                return true;
            }
            return false;
        });
    }

    private void checkEmail() {
        String email = binding.etDoctorEmail.getText().toString().trim();

        // Case 1 — inline format error, keep focus, do not clear field
        if (TextUtils.isEmpty(email) || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError("Invalid email address. Please enter a registered doctor email.");
            binding.etDoctorEmail.requestFocus();
            binding.btnAddDoctor.setEnabled(false);
            return;
        }
        binding.tilEmail.setError(null);

        // Cannot add yourself
        SessionManager session = SessionManager.getInstance(this);
        if (email.equalsIgnoreCase(session.getUserEmail())) {
            binding.tilEmail.setError("You cannot add yourself as a doctor.");
            binding.etDoctorEmail.requestFocus();
            binding.btnAddDoctor.setEnabled(false);
            return;
        }

        binding.progressBar.setVisibility(View.VISIBLE);
        binding.btnCheckEmail.setEnabled(false);
        binding.btnAddDoctor.setEnabled(false);

        ApiClient.getApiService()
                .lookupDoctor(session.getBearerToken(), email)
                .enqueue(new Callback<DoctorLookupResponse>() {
                    @Override
                    public void onResponse(Call<DoctorLookupResponse> call,
                                           Response<DoctorLookupResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnCheckEmail.setEnabled(true);

                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().success
                                && response.body().doctor != null) {

                            DoctorLookupResponse.DoctorInfo d = response.body().doctor;
                            verifiedDoctorId = d.id;
                            showPreview(d);
                            binding.btnAddDoctor.setEnabled(true);
                        } else {
                            verifiedDoctorId = null;
                            binding.btnAddDoctor.setEnabled(false);
                            binding.layoutDoctorPreview.setVisibility(View.GONE);

                            // Surface the exact backend error inline
                            String message = readErrorMessage(response);
                            binding.tilEmail.setError(message != null ? message
                                    : "Invalid email address. Please enter a registered doctor email.");
                            binding.etDoctorEmail.requestFocus();
                        }
                    }

                    @Override
                    public void onFailure(Call<DoctorLookupResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnCheckEmail.setEnabled(true);
                        binding.btnAddDoctor.setEnabled(false);
                        binding.tilEmail.setError("Network error. Check your connection and try again.");
                        binding.etDoctorEmail.requestFocus();
                    }
                });
    }

    private void showPreview(DoctorLookupResponse.DoctorInfo d) {
        binding.layoutDoctorPreview.setVisibility(View.VISIBLE);
        binding.tvPreviewName.setText(d.fullName != null ? d.fullName : "");
        binding.tvPreviewEmail.setText(d.email != null ? d.email : "");
        String spec = d.specialization != null && !d.specialization.isEmpty()
                ? d.specialization : "Specialization not provided";
        String hosp = d.hospital != null && !d.hospital.isEmpty()
                ? d.hospital : "Hospital/clinic not provided";
        binding.tvPreviewSpecialization.setText(spec);
        binding.tvPreviewHospital.setText(hosp);
        binding.tvPreviewVerified.setText("✓ Verified doctor");
    }

    private void addDoctor() {
        String email = binding.etDoctorEmail.getText().toString().trim();
        if (verifiedDoctorId == null) {
            // Never add without a confirmed backend lookup
            binding.tilEmail.setError("Please check the email first.");
            binding.etDoctorEmail.requestFocus();
            return;
        }

        binding.btnAddDoctor.setEnabled(false);
        binding.progressBar.setVisibility(View.VISIBLE);

        ApiClient.getApiService()
                .addDoctor(SessionManager.getInstance(this).getBearerToken(),
                        new AddDoctorRequest(email))
                .enqueue(new Callback<BaseResponse>() {
                    @Override
                    public void onResponse(Call<BaseResponse> call,
                                           Response<BaseResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnAddDoctor.setEnabled(true);
                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().success) {
                            Toast.makeText(AddDoctorActivity.this,
                                    "✓ Doctor added successfully",
                                    Toast.LENGTH_SHORT).show();
                            setResult(RESULT_OK);
                            finish();
                        } else {
                            String message = readErrorMessage(response);
                            binding.tilEmail.setError(message != null ? message : "Could not add this doctor.");
                            binding.etDoctorEmail.requestFocus();
                        }
                    }

                    @Override
                    public void onFailure(Call<BaseResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnAddDoctor.setEnabled(true);
                        Toast.makeText(AddDoctorActivity.this,
                                "Network error. Try again.", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /** Extracts the backend error message from either the parsed body or the raw error body. */
    private String readErrorMessage(retrofit2.Response<?> response) {
        if (response.body() instanceof BaseResponse) {
            BaseResponse b = (BaseResponse) response.body();
            if (b.message != null) return b.message;
        }
        // Error responses have a different shape — parse raw
        try {
            okhttp3.ResponseBody err = response.errorBody();
            if (err != null) {
                JsonObject obj = new Gson().fromJson(err.string(), JsonObject.class);
                if (obj != null && obj.has("message"))
                    return obj.get("message").getAsString();
            }
        } catch (IOException ignored) {}
        return null;
    }

    @Override
    public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
