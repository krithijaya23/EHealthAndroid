package com.aarogyarekha.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AuthResponse;
import com.aarogyarekha.data.model.LoginRequest;
import com.aarogyarekha.databinding.ActivityLoginBinding;
import com.aarogyarekha.ui.MainActivity;
import com.aarogyarekha.utils.SessionManager;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnLogin.setOnClickListener(v -> attemptLogin());

        binding.tvSignup.setOnClickListener(v ->
                startActivity(new Intent(this, SignupActivity.class)));

        binding.tvForgotPassword.setOnClickListener(v ->
                startActivity(new Intent(this, ForgotPasswordActivity.class)));
    }

    private void attemptLogin() {
        String email    = binding.etEmail.getText().toString().trim();
        String password = binding.etPassword.getText().toString().trim();

        if (TextUtils.isEmpty(email)) {
            binding.etEmail.setError("Email is required");
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etEmail.setError("Enter a valid email address");
            return;
        }
        if (TextUtils.isEmpty(password)) {
            binding.etPassword.setError("Password is required");
            return;
        }

        setLoading(true);

        ApiClient.getApiService()
                .login(new LoginRequest(email, password))
                .enqueue(new Callback<AuthResponse>() {
                    @Override
                    public void onResponse(Call<AuthResponse> call,
                                           Response<AuthResponse> response) {
                        setLoading(false);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success
                                && response.body().user != null) {
                            AuthResponse body = response.body();
                            SessionManager.getInstance(LoginActivity.this)
                                    .saveSession(body.token, body.user.id,
                                            body.user.fullName, body.user.email,
                                            body.user.role, body.user.verificationStatus);
                            if (body.user.activeProfileId != null)
                                SessionManager.getInstance(LoginActivity.this)
                                        .setActiveProfile(body.user.activeProfileId);

                            // Route by role + verificationStatus (UI only — backend enforces)
                            Class<?> destination = resolveDestination(body.user.role, body.user.verificationStatus);
                            Intent intent = new Intent(LoginActivity.this, destination);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                        } else {
                            String msg = "Invalid email or password";
                            if (response.body() != null
                                    && response.body().message != null)
                                msg = response.body().message;
                            binding.tvError.setText(msg);
                            binding.tvError.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onFailure(Call<AuthResponse> call, Throwable t) {
                        setLoading(false);
                        String msg = "Network error. Check your connection.";
                        if (t.getMessage() != null && t.getMessage().contains("timeout"))
                            msg = "Request timed out. Try again.";
                        binding.tvError.setText(msg);
                        binding.tvError.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void setLoading(boolean loading) {
        binding.btnLogin.setEnabled(!loading);
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.tvError.setVisibility(View.GONE);
    }

    /** UI-only routing — backend enforces actual authorization independently. */
    private Class<?> resolveDestination(String role, String verificationStatus) {
        if ("doctor".equals(role)) {
            if ("verified".equals(verificationStatus)) {
                return com.aarogyarekha.ui.doctor.DoctorMainActivity.class;
            } else {
                return com.aarogyarekha.ui.doctor.DoctorPendingActivity.class;
            }
        }
        return MainActivity.class; // patient default
    }
}
