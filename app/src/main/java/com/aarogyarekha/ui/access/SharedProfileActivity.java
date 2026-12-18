package com.aarogyarekha.ui.access;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.MedicalRecord;
import com.aarogyarekha.data.model.SharedProfileResponse;
import com.aarogyarekha.databinding.ActivitySharedProfileBinding;
import com.aarogyarekha.ui.records.EditRecordActivity;
import com.aarogyarekha.ui.records.RecordDetailActivity;
import com.aarogyarekha.ui.records.RecordsAdapter;
import com.aarogyarekha.ui.records.UploadRecordActivity;
import com.aarogyarekha.utils.SessionManager;
import java.util.ArrayList;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Screen 4/5 — Shared With Me: lists the OWNER's records for a shared profile,
 * lets a permitted recipient view details, upload through the existing OCR flow,
 * and edit records when the edit permission is granted.
 */
public class SharedProfileActivity extends AppCompatActivity {

    public static final String EXTRA_OWNER_USER_ID = "owner_user_id";
    public static final String EXTRA_OWNER_NAME     = "owner_name";
    public static final String EXTRA_PROFILE_ID     = "profile_id";
    public static final String EXTRA_PROFILE_NAME   = "profile_name";
    public static final String EXTRA_CAN_UPLOAD     = "can_upload";
    public static final String EXTRA_CAN_EDIT       = "can_edit";
    public static final String EXTRA_EXPIRY         = "expiry";

    private ActivitySharedProfileBinding binding;
    private RecordsAdapter adapter;
    private String ownerUserId, ownerName, profileId, profileName;
    private boolean canUpload, canEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySharedProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ownerUserId = getIntent().getStringExtra(EXTRA_OWNER_USER_ID);
        ownerName   = getIntent().getStringExtra(EXTRA_OWNER_NAME);
        profileId   = getIntent().getStringExtra(EXTRA_PROFILE_ID);
        profileName = getIntent().getStringExtra(EXTRA_PROFILE_NAME);
        canUpload   = getIntent().getBooleanExtra(EXTRA_CAN_UPLOAD, false);
        canEdit     = getIntent().getBooleanExtra(EXTRA_CAN_EDIT, false);

        binding.tvSharedOwner.setText((ownerName != null ? ownerName : "Shared")
                + " — " + (profileName != null ? profileName : "Profile"));

        StringBuilder perms = new StringBuilder("You can: View");
        if (canUpload) perms.append(" · Upload");
        if (canEdit)   perms.append(" · Edit");
        binding.tvSharedPermissions.setText(perms.toString());

        String expiry = getIntent().getStringExtra(EXTRA_EXPIRY);
        if (expiry != null) binding.tvSharedExpiry.setText("Access expires: " + expiry);

        adapter = new RecordsAdapter(new ArrayList<>(), record -> {
            Intent intent = new Intent(this, RecordDetailActivity.class);
            intent.putExtra("record_id", record.id);
            intent.putExtra("shared_can_edit", canEdit);
            intent.putExtra("shared_owner_user_id", ownerUserId);
            startActivity(intent);
        });
        binding.rvSharedRecords.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSharedRecords.setAdapter(adapter);

        binding.fabSharedUpload.setVisibility(canUpload ? View.VISIBLE : View.GONE);
        binding.fabSharedUpload.setOnClickListener(v -> {
            Intent intent = new Intent(this, UploadRecordActivity.class);
            intent.putExtra(UploadRecordActivity.EXTRA_SHARED_OWNER_ID, ownerUserId);
            intent.putExtra(UploadRecordActivity.EXTRA_SHARED_OWNER_NAME, ownerName);
            intent.putExtra(UploadRecordActivity.EXTRA_SHARED_PROFILE_ID, profileId);
            intent.putExtra(UploadRecordActivity.EXTRA_SHARED_PROFILE_NAME, profileName);
            startActivity(intent);
        });
    }

    @Override
    protected void onResume() { super.onResume(); loadRecords(); }

    private void loadRecords() {
        if (ownerUserId == null) {
            Toast.makeText(this, "Shared owner missing — reopen from Access Control", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        // profileId must be non-null for a profile-scoped grant
        if (profileId == null) {
            Toast.makeText(this, "No profile specified for this shared access", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        binding.progressBar.setVisibility(View.VISIBLE);
        // Use the dedicated shared-profile endpoint — validates the grant server-side,
        // returns only records covered by the grant, and writes the audit log entry.
        ApiClient.getApiService()
                .getSharedProfileRecords(
                        SessionManager.getInstance(this).getBearerToken(), profileId)
                .enqueue(new Callback<SharedProfileResponse>() {
                    @Override public void onResponse(Call<SharedProfileResponse> call,
                                                    Response<SharedProfileResponse> response) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null) {
                            SharedProfileResponse body = response.body();

                            // Update permissions from server — overrides intent extras so they
                            // stay accurate even if the grant was modified since the list screen.
                            if (body.permissions != null) {
                                canUpload = body.permissions.canUpload;
                                canEdit   = body.permissions.canEdit;
                                binding.fabSharedUpload.setVisibility(
                                        canUpload ? View.VISIBLE : View.GONE);
                                StringBuilder perms = new StringBuilder("You can: View");
                                if (canUpload) perms.append(" · Upload");
                                if (canEdit)   perms.append(" · Edit");
                                binding.tvSharedPermissions.setText(perms.toString());
                            }

                            if (body.records != null) {
                                adapter.updateData(body.records);
                                binding.tvEmptyRecords.setVisibility(
                                        body.records.isEmpty() ? View.VISIBLE : View.GONE);
                            } else {
                                binding.tvEmptyRecords.setVisibility(View.VISIBLE);
                            }
                        } else if (response.code() == 403) {
                            binding.tvEmptyRecords.setText(
                                    "Access denied or expired — ask the owner to renew it");
                            binding.tvEmptyRecords.setVisibility(View.VISIBLE);
                            binding.fabSharedUpload.setVisibility(View.GONE);
                        } else {
                            Toast.makeText(SharedProfileActivity.this,
                                    "Failed to load records (HTTP " + response.code() + ")",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                    @Override public void onFailure(Call<SharedProfileResponse> call, Throwable t) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        Toast.makeText(SharedProfileActivity.this,
                                "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // Referenced so EditRecordActivity stays a first-class target from detail screen
    @SuppressWarnings("unused")
    private void openEditor(MedicalRecord record) {
        Intent intent = new Intent(this, EditRecordActivity.class);
        intent.putExtra("record_id", record.id);
        startActivity(intent);
    }
}
