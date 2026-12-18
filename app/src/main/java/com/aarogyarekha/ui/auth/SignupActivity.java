package com.aarogyarekha.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AuthResponse;
import com.aarogyarekha.data.model.SignupRequest;
import com.aarogyarekha.databinding.ActivitySignupBinding;
import com.aarogyarekha.ui.MainActivity;
import com.aarogyarekha.utils.SessionManager;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SignupActivity extends AppCompatActivity {

    private ActivitySignupBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySignupBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnSignup.setOnClickListener(v -> attemptSignup());
        binding.tvLogin.setOnClickListener(v -> finish());
    }

    private void attemptSignup() {
        String name     = binding.etFullName.getText().toString().trim();
        String email    = binding.etEmail.getText().toString().trim();
        String password = binding.etPassword.getText().toString().trim();
        String confirm  = binding.etConfirmPassword.getText().toString().trim();
        String role     = binding.rbDoctor.isChecked() ? "doctor" : "patient";

        if (TextUtils.isEmpty(name))    { binding.etFullName.setError("Required"); return; }
        if (TextUtils.isEmpty(email))   { binding.etEmail.setError("Required"); return; }
        if (password.length() < 6)      { binding.etPassword.setError("Min 6 characters"); return; }
        if (!password.equals(confirm))  { binding.etConfirmPassword.setError("Passwords don't match"); return; }

        setLoading(true);

        ApiClient.getApiService()
                .signup(new SignupRequest(name, email, password, role))
                .enqueue(new Callback<AuthResponse>() {
                    @Override
                    public void onResponse(Call<AuthResponse> call,
                                           Response<AuthResponse> response) {
                        setLoading(false);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            AuthResponse body = response.body();
                            SessionManager.getInstance(SignupActivity.this)
                                    .saveSession(body.token, body.user.id,
                                            body.user.fullName, body.user.email,
                                            body.user.role, body.user.verificationStatus);
                            if (body.user.activeProfileId != null)
                                SessionManager.getInstance(SignupActivity.this)
                                        .setActiveProfile(body.user.activeProfileId);

                            Class<?> destination;
                            if ("doctor".equals(body.user.role)) {
                                destination = "verified".equals(body.user.verificationStatus)
                                        ? com.aarogyarekha.ui.doctor.DoctorMainActivity.class
                                        : com.aarogyarekha.ui.doctor.DoctorPendingActivity.class;
                            } else {
                                destination = MainActivity.class;
                            }
                            Intent intent = new Intent(SignupActivity.this, destination);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                    | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                        } else {
                            String msg = "Signup failed";
                            if (response.body() != null && response.body().message != null)
                                msg = response.body().message;
                            binding.tvError.setText(msg);
                            binding.tvError.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onFailure(Call<AuthResponse> call, Throwable t) {
                        setLoading(false);
                        binding.tvError.setText("Network error. Check your connection.");
                        binding.tvError.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void setLoading(boolean loading) {
        binding.btnSignup.setEnabled(!loading);
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.tvError.setVisibility(View.GONE);
    }
}
