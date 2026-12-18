package com.aarogyarekha.ui.doctor;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.BaseResponse;
import com.aarogyarekha.databinding.FragmentDoctorSettingsBinding;
import com.aarogyarekha.ui.auth.LoginActivity;
import com.aarogyarekha.utils.SessionManager;
import java.util.HashMap;
import java.util.Map;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Doctor settings — profile summary, change password, logout. No patient-data controls. */
public class DoctorSettingsFragment extends Fragment {

    private FragmentDoctorSettingsBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDoctorSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        SessionManager session = SessionManager.getInstance(requireContext());
        binding.tvDocUserName.setText(session.getUserName() != null ? session.getUserName() : "");
        binding.tvDocUserEmail.setText(session.getUserEmail() != null ? session.getUserEmail() : "");
        binding.tvDocUserRole.setText("VERIFIED DOCTOR");

        binding.btnDocChangePassword.setOnClickListener(v -> showChangePasswordDialog(session));
        binding.btnDocLogout.setOnClickListener(v -> confirmLogout());
    }

    private void showChangePasswordDialog(SessionManager session) {
        View dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_change_password, null);
        EditText etCurrent = dialogView.findViewById(R.id.et_current_password);
        EditText etNew     = dialogView.findViewById(R.id.et_new_password);
        EditText etConfirm = dialogView.findViewById(R.id.et_confirm_password);

        new AlertDialog.Builder(requireContext())
                .setTitle("Change Password")
                .setView(dialogView)
                .setPositiveButton("Change", (d, w) -> {
                    String current = etCurrent.getText().toString().trim();
                    String newPass = etNew.getText().toString().trim();
                    String confirm = etConfirm.getText().toString().trim();
                    if (TextUtils.isEmpty(current) || TextUtils.isEmpty(newPass)) return;
                    if (!newPass.equals(confirm)) {
                        Toast.makeText(requireContext(), "Passwords don't match", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Map<String, String> body = new HashMap<>();
                    body.put("currentPassword", current);
                    body.put("newPassword", newPass);
                    ApiClient.getApiService()
                            .changePassword(session.getBearerToken(), body)
                            .enqueue(new Callback<BaseResponse>() {
                                @Override public void onResponse(Call<BaseResponse> call,
                                                                Response<BaseResponse> response) {
                                    Toast.makeText(requireContext(),
                                            response.isSuccessful() ? "Password changed successfully"
                                                                   : "Failed to change password",
                                            Toast.LENGTH_SHORT).show();
                                }
                                @Override public void onFailure(Call<BaseResponse> call, Throwable t) {
                                    Toast.makeText(requireContext(), "Network error", Toast.LENGTH_SHORT).show();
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
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); binding = null; }
}
