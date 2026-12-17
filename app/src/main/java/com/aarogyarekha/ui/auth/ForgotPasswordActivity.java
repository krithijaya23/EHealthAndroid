package com.aarogyarekha.ui.auth;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.BaseResponse;
import com.aarogyarekha.data.model.OtpVerifyResponse;
import com.aarogyarekha.databinding.ActivityForgotPasswordBinding;
import java.util.HashMap;
import java.util.Map;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ForgotPasswordActivity extends AppCompatActivity {

    private ActivityForgotPasswordBinding binding;
    private int step = 0; // 0=email, 1=otp, 2=newpass
    private String email;
    private String resetToken;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        showStep(0);
        binding.btnAction.setOnClickListener(v -> handleAction());
        binding.tvBack.setOnClickListener(v -> finish());
    }

    private void showStep(int s) {
        step = s;
        binding.tvError.setVisibility(View.GONE);
        switch (s) {
            case 0:
                binding.layoutEmail.setVisibility(View.VISIBLE);
                binding.layoutOtp.setVisibility(View.GONE);
                binding.layoutNewPassword.setVisibility(View.GONE);
                binding.tvTitle.setText("Forgot Password");
                binding.tvSubtitle.setText("Enter your email to receive an OTP");
                binding.btnAction.setText("Send OTP");
                break;
            case 1:
                binding.layoutEmail.setVisibility(View.GONE);
                binding.layoutOtp.setVisibility(View.VISIBLE);
                binding.layoutNewPassword.setVisibility(View.GONE);
                binding.tvTitle.setText("Enter OTP");
                binding.tvSubtitle.setText("OTP sent to " + email);
                binding.btnAction.setText("Verify OTP");
                break;
            case 2:
                binding.layoutEmail.setVisibility(View.GONE);
                binding.layoutOtp.setVisibility(View.GONE);
                binding.layoutNewPassword.setVisibility(View.VISIBLE);
                binding.tvTitle.setText("New Password");
                binding.tvSubtitle.setText("Enter your new password");
                binding.btnAction.setText("Reset Password");
                break;
        }
    }

    private void handleAction() {
        if (step == 0) sendOtp();
        else if (step == 1) verifyOtp();
        else resetPassword();
    }

    private void sendOtp() {
        email = binding.etEmail.getText().toString().trim();
        if (TextUtils.isEmpty(email)) { binding.etEmail.setError("Required"); return; }
        setLoading(true);
        Map<String, String> body = new HashMap<>();
        body.put("email", email);
        ApiClient.getApiService().forgotPassword(body)
                .enqueue(new Callback<BaseResponse>() {
                    @Override
                    public void onResponse(Call<BaseResponse> call, Response<BaseResponse> res) {
                        setLoading(false);
                        if (res.isSuccessful() && res.body() != null && res.body().success) {
                            showStep(1);
                        } else {
                            showError("Failed to send OTP");
                        }
                    }
                    @Override
                    public void onFailure(Call<BaseResponse> call, Throwable t) {
                        setLoading(false); showError("Network error");
                    }
                });
    }

    private void verifyOtp() {
        String otp = binding.etOtp.getText().toString().trim();
        if (otp.length() < 6) { binding.etOtp.setError("Enter 6-digit OTP"); return; }
        setLoading(true);
        Map<String, String> body = new HashMap<>();
        body.put("email", email);
        body.put("otp", otp);
        ApiClient.getApiService().verifyOtp(body)
                .enqueue(new Callback<OtpVerifyResponse>() {
                    @Override
                    public void onResponse(Call<OtpVerifyResponse> call,
                                           Response<OtpVerifyResponse> res) {
                        setLoading(false);
                        if (res.isSuccessful() && res.body() != null && res.body().success) {
                            resetToken = res.body().resetToken;
                            showStep(2);
                        } else {
                            showError("Invalid OTP");
                        }
                    }
                    @Override
                    public void onFailure(Call<OtpVerifyResponse> call, Throwable t) {
                        setLoading(false); showError("Network error");
                    }
                });
    }

    private void resetPassword() {
        String newPass  = binding.etNewPassword.getText().toString().trim();
        String confirm  = binding.etConfirmNewPassword.getText().toString().trim();
        if (newPass.length() < 6) { binding.etNewPassword.setError("Min 6 chars"); return; }
        if (!newPass.equals(confirm)) { binding.etConfirmNewPassword.setError("Doesn't match"); return; }
        setLoading(true);
        Map<String, String> body = new HashMap<>();
        body.put("email", email);
        body.put("resetToken", resetToken);
        body.put("newPassword", newPass);
        ApiClient.getApiService().resetPassword(body)
                .enqueue(new Callback<BaseResponse>() {
                    @Override
                    public void onResponse(Call<BaseResponse> call, Response<BaseResponse> res) {
                        setLoading(false);
                        if (res.isSuccessful() && res.body() != null && res.body().success) {
                            Toast.makeText(ForgotPasswordActivity.this,
                                    "Password reset! Please login.", Toast.LENGTH_LONG).show();
                            finish();
                        } else {
                            showError("Reset failed. Please start over.");
                        }
                    }
                    @Override
                    public void onFailure(Call<BaseResponse> call, Throwable t) {
                        setLoading(false); showError("Network error");
                    }
                });
    }

    private void setLoading(boolean loading) {
        binding.btnAction.setEnabled(!loading);
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void showError(String msg) {
        binding.tvError.setText(msg);
        binding.tvError.setVisibility(View.VISIBLE);
    }
}
