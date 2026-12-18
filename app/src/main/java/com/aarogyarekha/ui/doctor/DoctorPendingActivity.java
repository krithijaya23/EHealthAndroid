package com.aarogyarekha.ui.doctor;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.databinding.ActivityDoctorPendingBinding;
import com.aarogyarekha.ui.auth.LoginActivity;
import com.aarogyarekha.utils.SessionManager;

/**
 * Shown when a doctor account has verificationStatus = 'pending'.
 *
 * This activity has NO data access. It only displays a status message
 * and provides a logout button. The token stored in SessionManager is
 * valid for authentication but every protected backend route independently
 * rejects it via blockPendingDoctors middleware.
 *
 * To verify a doctor: set verificationStatus = 'verified' in MongoDB Atlas,
 * then the doctor logs in again and is routed to the main doctor dashboard.
 */
public class DoctorPendingActivity extends AppCompatActivity {

    private ActivityDoctorPendingBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDoctorPendingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        SessionManager session = SessionManager.getInstance(this);

        // Show the doctor's name so they confirm it is their account
        String name = session.getUserName();
        if (name != null && !name.isEmpty()) {
            binding.tvDoctorName.setText("Hello, " + name);
        }
        binding.tvEmail.setText(session.getUserEmail() != null ? session.getUserEmail() : "");

        binding.btnLogout.setOnClickListener(v -> confirmLogout());

        // Allow re-checking status (doctor may have been verified while app was open)
        binding.btnRefresh.setOnClickListener(v -> refreshStatus());
    }

    private void refreshStatus() {
        binding.btnRefresh.setEnabled(false);
        SessionManager session = SessionManager.getInstance(this);

        // Call GET /auth/me to get the latest verificationStatus from the server
        com.aarogyarekha.data.api.ApiClient.getApiService()
                .getMe(session.getBearerToken())
                .enqueue(new retrofit2.Callback<com.aarogyarekha.data.model.UserResponse>() {
                    @Override
                    public void onResponse(
                            retrofit2.Call<com.aarogyarekha.data.model.UserResponse> call,
                            retrofit2.Response<com.aarogyarekha.data.model.UserResponse> response) {
                        binding.btnRefresh.setEnabled(true);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().user != null) {
                            String newStatus = response.body().user.verificationStatus;
                            if ("verified".equals(newStatus)) {
                                // Update session and navigate to main doctor dashboard
                                session.saveSession(
                                        session.getToken(),
                                        session.getUserId(),
                                        session.getUserName(),
                                        session.getUserEmail(),
                                        session.getUserRole(),
                                        "verified");
                                Toast.makeText(DoctorPendingActivity.this,
                                        "Your account has been verified! Welcome.",
                                        android.widget.Toast.LENGTH_LONG).show();
                                Intent intent = new Intent(DoctorPendingActivity.this,
                                        com.aarogyarekha.ui.doctor.DoctorMainActivity.class);
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                        | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(intent);
                            } else {
                                Toast.makeText(DoctorPendingActivity.this,
                                        "Account still pending verification. Please check back later.",
                                        android.widget.Toast.LENGTH_SHORT).show();
                            }
                        } else {
                            Toast.makeText(DoctorPendingActivity.this,
                                    "Could not check status. Try again.", android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override
                    public void onFailure(
                            retrofit2.Call<com.aarogyarekha.data.model.UserResponse> call,
                            Throwable t) {
                        binding.btnRefresh.setEnabled(true);
                        Toast.makeText(DoctorPendingActivity.this,
                                "Network error. Try again.", android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Logout", (d, w) -> {
                    SessionManager.getInstance(this).clearSession();
                    Intent intent = new Intent(this, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        // Prevent back-navigation to patient screens
        confirmLogout();
    }
}
