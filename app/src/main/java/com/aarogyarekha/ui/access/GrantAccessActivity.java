package com.aarogyarekha.ui.access;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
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
    private boolean expiryPickedByUser = false; // true once the user touches the pickers

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGrantAccessBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        // Pre-set expiry to 7 days from now so the user always has a sane default
        expiry.add(Calendar.DAY_OF_YEAR, 7);
        updateExpiryPreview();

        binding.btnPickExpiryDate.setOnClickListener(v -> pickDate());
        binding.btnPickExpiryTime.setOnClickListener(v -> pickTime());
        binding.btnGrant.setOnClickListener(v -> confirmAndGrant());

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
        // Start date picker from current expiry value (not today) so the
        // existing selection is preserved when re-opening.
        new DatePickerDialog(this, (d, y, m, day) -> {
            expiry.set(y, m, day);
            expiryPickedByUser = true;
            updateExpiryPreview();
        }, expiry.get(Calendar.YEAR), expiry.get(Calendar.MONTH),
                expiry.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickTime() {
        new TimePickerDialog(this, (t, h, min) -> {
            expiry.set(Calendar.HOUR_OF_DAY, h);
            expiry.set(Calendar.MINUTE, min);
            expiry.set(Calendar.SECOND, 0);
            expiryPickedByUser = true;
            updateExpiryPreview();
        }, expiry.get(Calendar.HOUR_OF_DAY), expiry.get(Calendar.MINUTE), true).show();
    }

    private void updateExpiryPreview() {
        SimpleDateFormat local = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        long remaining = expiry.getTimeInMillis() - System.currentTimeMillis();
        String warning = "";
        if (remaining < 60 * 60 * 1000L) {
            // Less than 1 hour — show a prominent warning
            warning = "\n⚠️ Less than 1 hour — recipient won't have time to accept!";
        } else if (remaining < 24 * 60 * 60 * 1000L) {
            warning = "\n⚠️ Less than 24 hours remaining.";
        }
        binding.tvExpiryPreview.setText("Expires: " + local.format(expiry.getTime()) + warning);
        binding.tvExpiryPreview.setVisibility(View.VISIBLE);
    }

    /** Show a confirmation dialog before submitting so the user can review exactly
     *  what profile is being shared, with whom, and until when. */
    private void confirmAndGrant() {
        String email = binding.etRecipientEmail.getText().toString().trim();
        if (TextUtils.isEmpty(email) || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etRecipientEmail.setError("Enter the recipient's registered email");
            return;
        }
        if (selectedProfile == null) {
            Toast.makeText(this, "Select which profile to share", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!binding.cbPermView.isChecked()) {
            Toast.makeText(this, "View permission is required with any access", Toast.LENGTH_SHORT).show();
            return;
        }

        // Enforce minimum 1-hour expiry
        long remaining = expiry.getTimeInMillis() - System.currentTimeMillis();
        if (remaining <= 0) {
            Toast.makeText(this, "Expiry must be in the future. Adjust the date/time.", Toast.LENGTH_LONG).show();
            return;
        }
        if (remaining < 60 * 60 * 1000L) {
            Toast.makeText(this,
                    "Expiry must be at least 1 hour from now so the recipient has time to accept.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        String profileLabel = selectedProfile.actualName != null && !selectedProfile.actualName.isEmpty()
                ? selectedProfile.actualName : selectedProfile.profileName;
        SimpleDateFormat local = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        String expiryLabel = local.format(expiry.getTime());

        // Build permissions summary for the confirmation dialog
        StringBuilder perms = new StringBuilder("View");
        if (binding.cbPermUpload.isChecked()) perms.append(" + Upload");
        if (binding.cbPermEdit.isChecked()) perms.append(" + Edit");

        new AlertDialog.Builder(this)
                .setTitle("Confirm Access Grant")
                .setMessage(
                        "Profile:     " + profileLabel + "\n" +
                        "Recipient:   " + email + "\n" +
                        "Permissions: " + perms + "\n" +
                        "Expires:     " + expiryLabel + "\n\n" +
                        "The recipient will see a pending invitation and must accept it " +
                        "before viewing any records.")
                .setPositiveButton("Grant Access", (d, w) -> submitGrant(email))
                .setNegativeButton("Go Back", null)
                .show();
    }

    private void submitGrant(String email) {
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

        binding.progressBar.setVisibility(View.VISIBLE);
        binding.btnGrant.setEnabled(false);
        ApiClient.getApiService()
                .shareAccess(SessionManager.getInstance(this).getBearerToken(), body)
                .enqueue(new Callback<AccessResponse>() {
                    @Override public void onResponse(Call<AccessResponse> call,
                                                    Response<AccessResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnGrant.setEnabled(true);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().success) {
                            String msg = response.body().message != null
                                    ? response.body().message
                                    : "Invitation created — recipient must accept it";
                            Toast.makeText(GrantAccessActivity.this, msg, Toast.LENGTH_LONG).show();
                            setResult(RESULT_OK);
                            finish();
                        } else {
                            // Parse the error body — Retrofit returns null body on 4xx/5xx
                            String msg = "Could not grant access";
                            if (response.body() != null && response.body().message != null) {
                                msg = response.body().message;
                            } else {
                                try {
                                    if (response.errorBody() != null) {
                                        String raw = response.errorBody().string();
                                        // Extract "message":"..." from JSON without a full parser
                                        int start = raw.indexOf("\"message\":\"");
                                        if (start >= 0) {
                                            start += 11;
                                            int end = raw.indexOf("\"", start);
                                            if (end > start) msg = raw.substring(start, end);
                                        }
                                    }
                                } catch (Exception ignored) {}
                            }
                            Toast.makeText(GrantAccessActivity.this,
                                    "Failed: " + msg, Toast.LENGTH_LONG).show();
                        }
                    }
                    @Override public void onFailure(Call<AccessResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnGrant.setEnabled(true);
                        Toast.makeText(GrantAccessActivity.this,
                                "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @Override public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
