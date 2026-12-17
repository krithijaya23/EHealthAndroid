package com.aarogyarekha.ui.settings;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.BaseResponse;
import com.aarogyarekha.databinding.FragmentSettingsBinding;
import com.aarogyarekha.ui.MainActivity;
import com.aarogyarekha.ui.auth.LoginActivity;
import com.aarogyarekha.ui.reminder.RemindersActivity;
import com.aarogyarekha.utils.SessionManager;
import java.util.HashMap;
import java.util.Map;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        SessionManager session = SessionManager.getInstance(requireContext());
        binding.tvUserName.setText(session.getUserName() != null ? session.getUserName() : "");
        binding.tvUserEmail.setText(session.getUserEmail() != null ? session.getUserEmail() : "");
        String role = session.getUserRole();
        binding.tvUserRole.setText(role != null ? role.toUpperCase() : "PATIENT");

        binding.btnChangePassword.setOnClickListener(v -> showChangePasswordDialog(session));
        binding.btnAccessControl.setOnClickListener(v ->
                startActivity(new Intent(requireContext(),
                        com.aarogyarekha.ui.access.AccessControlActivity.class)));
        binding.btnReminders.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), RemindersActivity.class)));
        binding.btnLogout.setOnClickListener(v -> confirmLogout());
    }

    private void showChangePasswordDialog(SessionManager session) {
        View dialogView = LayoutInflater.from(requireContext())
                .inflate(com.aarogyarekha.R.layout.dialog_change_password, null);
        android.widget.EditText etCurrent = dialogView.findViewById(
                com.aarogyarekha.R.id.et_current_password);
        android.widget.EditText etNew     = dialogView.findViewById(
                com.aarogyarekha.R.id.et_new_password);
        android.widget.EditText etConfirm = dialogView.findViewById(
                com.aarogyarekha.R.id.et_confirm_password);

        new AlertDialog.Builder(requireContext())
                .setTitle("Change Password")
                .setView(dialogView)
                .setPositiveButton("Change", (d, w) -> {
                    String current = etCurrent.getText().toString().trim();
                    String newPass = etNew.getText().toString().trim();
                    String confirm = etConfirm.getText().toString().trim();
                    if (TextUtils.isEmpty(current) || TextUtils.isEmpty(newPass)) return;
                    if (!newPass.equals(confirm)) {
                        Toast.makeText(requireContext(), "Passwords don't match",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Map<String, String> body = new HashMap<>();
                    body.put("currentPassword", current);
                    body.put("newPassword", newPass);
                    ApiClient.getApiService()
                            .changePassword(session.getBearerToken(), body)
                            .enqueue(new Callback<BaseResponse>() {
                                @Override
                                public void onResponse(Call<BaseResponse> call,
                                                       Response<BaseResponse> response) {
                                    if (response.isSuccessful() && response.body() != null
                                            && response.body().success) {
                                        Toast.makeText(requireContext(),
                                                "Password changed successfully",
                                                Toast.LENGTH_SHORT).show();
                                    } else {
                                        Toast.makeText(requireContext(),
                                                "Failed to change password",
                                                Toast.LENGTH_SHORT).show();
                                    }
                                }
                                @Override
                                public void onFailure(Call<BaseResponse> call, Throwable t) {
                                    Toast.makeText(requireContext(),
                                            "Network error", Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Logout")
                .setMessage("Are you sure you want to logout?")
                .setPositiveButton("Logout", (d, w) -> {
                    SessionManager.getInstance(requireContext()).clearSession();
                    Intent intent = new Intent(requireContext(), LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); binding = null; }
}
