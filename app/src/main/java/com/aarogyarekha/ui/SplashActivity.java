package com.aarogyarekha.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.R;
import com.aarogyarekha.ui.auth.LoginActivity;
import com.aarogyarekha.utils.SessionManager;

public class SplashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            SessionManager session = SessionManager.getInstance(this);
            Intent intent;
            if (session.isLoggedIn() && session.getToken() != null) {
                if (session.isPendingDoctor()) {
                    intent = new Intent(this, com.aarogyarekha.ui.doctor.DoctorPendingActivity.class);
                } else if (session.isVerifiedDoctor()) {
                    intent = new Intent(this, com.aarogyarekha.ui.doctor.DoctorMainActivity.class);
                } else {
                    intent = new Intent(this, MainActivity.class);
                }
            } else {
                intent = new Intent(this, LoginActivity.class);
            }
            startActivity(intent);
            finish();
        }, 1800);
    }
}
