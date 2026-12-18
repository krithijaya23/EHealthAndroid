package com.aarogyarekha.ui.access;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AccessResponse;
import com.aarogyarekha.data.model.FamilyProfile;
import com.aarogyarekha.data.model.ProfileListResponse;
import com.aarogyarekha.data.model.ShareAccessRequest;
import com.aarogyarekha.databinding.ActivityGrantAccessBinding;
import com.aarogyarekha.utils.SessionManager;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Screen 2 — Grant Access: email + profile + permissions + expiry pickers. */
public class GrantAccessActivity extends AppCompatActivity {

    // Optional extras — used when launching from a doctor card so the flow
    // starts pre-targeted at that doctor and locks permissions to view-only.
    public static final String EXTRA_PREFILL_EMAIL  = "prefill_email";
    public static final String EXTRA_RECIPIENT_ROLE = "recipient_role";

    private ActivityGrantAccessBinding binding;
    private List<FamilyProfile> profiles;
    private FamilyProfile selectedProfile;
    private final Calendar expiry = Calendar.getInstance();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGrantAccessBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        binding.btnPickExpiryDate.setOnClickListener(v -> pickDate());
        binding.btnPickExpiryTime.setOnClickListener(v -> pickTime());
        binding.btnGrant.setOnClickListener(v -> grant());

        // Pre-fill for doctor-targeted grants launched from the doctor list
        String prefillEmail = getIntent().getStringExtra(EXTRA_PREFILL_EMAIL);
        String recipientRole = getIntent().getStringExtra(EXTRA_RECIPIENT_ROLE);
        if (prefillEmail != null && !prefillEmail.isEmpty()) {
            binding.etRecipientEmail.setText(prefillEmail);
        }
        applyRecipientRoleUi(recipientRole);

        loadProfiles();
    }

    /** Doctors always receive VIEW-only access — the backend enforces this too,
     *  but the UI reflects it by disabling the extra permission checkboxes. */
    private void applyRecipientRoleUi(String role) {
        boolean isDoctor = "doctor".equals(role);
        binding.cbPermUpload.setEnabled(!isDoctor);
        binding.cbPermEdit.setEnabled(!isDoctor);
        if (isDoctor) {
            binding.cbPermUpload.setChecked(false);
            binding.cbPermEdit.setChecked(false);
            binding.cbPermUpload.setAlpha(0.45f);
            binding.cbPermEdit.setAlpha(0.45f);
            binding.tvExpiryPreview.setText("Doctor grants are view-only");
            binding.tvExpiryPreview.setVisibility(View.VISIBLE);
        }
    }

    private void loadProfiles() {
        ApiClient.getApiService()
                .getProfiles(SessionManager.getInstance(this).getBearerToken())
                .enqueue(new Callback<ProfileListResponse>() {
                    @Override public void onResponse(Call<ProfileListResponse> call,
                                                    Response<ProfileListResponse> response) {
                        if (response.isSuccessful() && response.body() != null
                                && response.body().profiles != null) {
                            profiles = response.body().profiles;
                            String[] names = new String[profiles.size()];
                            for (int i = 0; i < profiles.size(); i++) {
                                FamilyProfile p = profiles.get(i);
                                names[i] = (p.actualName != null && !p.actualName.isEmpty()
                                        ? p.actualName : p.profileName)
                                        + (p.relationship != null ? " (" + p.relationship + ")" : "");
                            }
                            ArrayAdapter<String> adapter = new ArrayAdapter<>(
                                    GrantAccessActivity.this,
                                    android.R.layout.simple_dropdown_item_1line, names);
                            ((AutoCompleteTextView) binding.etSharedProfile).setAdapter(adapter);
                            binding.etSharedProfile.setOnItemClickListener((parent, view, pos, id) ->
                                    selectedProfile = profiles.get(pos));
                            if (profiles.size() > 0) {
                                binding.etSharedProfile.setText(names[0], false);
                                selectedProfile = profiles.get(0);
                            }
                        }
                    }
                    @Override public void onFailure(Call<ProfileListResponse> call, Throwable t) {
                        Toast.makeText(GrantAccessActivity.this,
                                "Could not load profiles", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void pickDate() {
        Calendar now = Calendar.getInstance();
        new DatePickerDialog(this, (d, y, m, day) -> {
            expiry.set(y, m, day);
            updateExpiryPreview();
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickTime() {
        Calendar now = Calendar.getInstance();
        new TimePickerDialog(this, (t, h, min) -> {
            expiry.set(Calendar.HOUR_OF_DAY, h);
            expiry.set(Calendar.MINUTE, min);
            expiry.set(Calendar.SECOND, 0);
            updateExpiryPreview();
        }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show();
    }

    private void updateExpiryPreview() {
        SimpleDateFormat local = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        binding.tvExpiryPreview.setText("Expires: " + local.format(expiry.getTime()));
        binding.tvExpiryPreview.setVisibility(View.VISIBLE);
    }

    private void grant() {
        String email = binding.etRecipientEmail.getText().toString().trim();
        if (TextUtils.isEmpty(email) || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etRecipientEmail.setError("Enter the recipient's registered email");
            return;
        }
        if (selectedProfile == null) {
            Toast.makeText(this, "Select which profile to share", Toast.LENGTH_SHORT).show();
            return;
        }
        if (expiry.getTimeInMillis() <= System.currentTimeMillis()) {
            Toast.makeText(this, "Set an expiration date and time in the future", Toast.LENGTH_LONG).show();
            return;
        }

        // Serialize the chosen local date/time as a UTC ISO-8601 timestamp
        SimpleDateFormat utc = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        utc.setTimeZone(TimeZone.getTimeZone("UTC"));
        String expiresAt = utc.format(new Date(expiry.getTimeInMillis()));

        ShareAccessRequest body = new ShareAccessRequest();
        body.targetEmail = email.toLowerCase(Locale.getDefault());
        body.profileId   = selectedProfile.id;
        body.canView     = binding.cbPermView.isChecked();
        body.canUpload   = binding.cbPermUpload.isChecked();
        body.canEdit     = binding.cbPermEdit.isChecked();
        body.expiresAt   = expiresAt;

        if (!body.canView) {
            Toast.makeText(this, "View permission is required with any access", Toast.LENGTH_SHORT).show();
            return;
        }

        binding.progressBar.setVisibility(View.VISIBLE);
        binding.btnGrant.setEnabled(false);
        ApiClient.getApiService()
                .shareAccess(SessionManager.getInstance(this).getBearerToken(), body)
                .enqueue(new Callback<AccessResponse>() {
                    @Override public void onResponse(Call<AccessResponse> call,
                                                    Response<AccessResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnGrant.setEnabled(true);
                        if (response.isSuccessful() && response.body() != null && response.body().success) {
                            Toast.makeText(GrantAccessActivity.this,
                                    response.body().message != null ? response.body().message
                                            : "Access granted",
                                    Toast.LENGTH_LONG).show();
                            setResult(RESULT_OK);
                            finish();
                        } else {
                            String msg = "Could not grant access";
                            if (response.body() != null && response.body().message != null)
                                msg = response.body().message;
                            Toast.makeText(GrantAccessActivity.this, msg, Toast.LENGTH_LONG).show();
                        }
                    }
                    @Override public void onFailure(Call<AccessResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnGrant.setEnabled(true);
                        Toast.makeText(GrantAccessActivity.this, "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @Override public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
