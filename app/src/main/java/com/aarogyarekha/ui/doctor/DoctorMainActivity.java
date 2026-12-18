package com.aarogyarekha.ui.doctor;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;
import com.aarogyarekha.R;
import com.aarogyarekha.databinding.ActivityDoctorMainBinding;
import com.aarogyarekha.ui.auth.LoginActivity;
import com.aarogyarekha.utils.SessionManager;

/**
 * Root activity for VERIFIED doctors only.
 * Pending doctors are routed to DoctorPendingActivity and never reach this screen.
 * All data shown by its fragments is grant-scoped by the backend.
 */
public class DoctorMainActivity extends AppCompatActivity {

    private ActivityDoctorMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDoctorMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        SessionManager session = SessionManager.getInstance(this);
        if (!session.isLoggedIn() || session.getToken() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        if (!session.isDoctor()) {
            // Patients always belong to the patient interface
            startActivity(new Intent(this, com.aarogyarekha.ui.MainActivity.class));
            finish();
            return;
        }
        if (session.isPendingDoctor()) {
            startActivity(new Intent(this, DoctorPendingActivity.class));
            finish();
            return;
        }

        NavHostFragment navHost = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment_doctor);
        if (navHost != null) {
            NavController navController = navHost.getNavController();
            NavigationUI.setupWithNavController(binding.bottomNavigationDoctor, navController);
        }
    }

    public void logout() {
        SessionManager.getInstance(this).clearSession();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
