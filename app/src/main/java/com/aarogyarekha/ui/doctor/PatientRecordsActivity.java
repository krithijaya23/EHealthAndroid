package com.aarogyarekha.ui.doctor;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.RecordListResponse;
import com.aarogyarekha.databinding.ActivityPatientRecordsBinding;
import com.aarogyarekha.ui.records.RecordDetailActivity;
import com.aarogyarekha.ui.records.RecordsAdapter;
import com.aarogyarekha.utils.SessionManager;
import java.util.ArrayList;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Read-only record browser for one shared patient profile.
 * Opens record details with shared_can_edit=false — no upload, edit, or delete
 * affordances exist anywhere in the doctor interface.
 */
public class PatientRecordsActivity extends AppCompatActivity {

    public static final String EXTRA_OWNER_USER_ID = "owner_user_id";
    public static final String EXTRA_OWNER_NAME     = "owner_name";
    public static final String EXTRA_PROFILE_ID     = "profile_id";
    public static final String EXTRA_PROFILE_NAME   = "profile_name";

    private ActivityPatientRecordsBinding binding;
    private RecordsAdapter adapter;
    private String ownerUserId, ownerName, profileId, profileName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPatientRecordsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        ownerUserId = getIntent().getStringExtra(EXTRA_OWNER_USER_ID);
        ownerName   = getIntent().getStringExtra(EXTRA_OWNER_NAME);
        profileId   = getIntent().getStringExtra(EXTRA_PROFILE_ID);
        profileName = getIntent().getStringExtra(EXTRA_PROFILE_NAME);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle((ownerName != null ? ownerName : "Patient")
                    + (profileName != null && !profileName.isEmpty() ? " — " + profileName : ""));
        }

        adapter = new RecordsAdapter(new ArrayList<>(), record -> {
            Intent intent = new Intent(this, RecordDetailActivity.class);
            intent.putExtra("record_id", record.id);
            intent.putExtra("shared_can_edit", false); // doctors never edit
            startActivity(intent);
        });
        binding.rvPatientRecords.setLayoutManager(new LinearLayoutManager(this));
        binding.rvPatientRecords.setAdapter(adapter);
    }

    @Override
    protected void onResume() { super.onResume(); loadRecords(); }

    private void loadRecords() {
        if (ownerUserId == null) {
            Toast.makeText(this, "Shared owner missing — reopen from My Patients", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.tvAccessDenied.setVisibility(View.GONE);
        ApiClient.getApiService()
                .getRecords(SessionManager.getInstance(this).getBearerToken(),
                        ownerUserId, profileId, 1, 50, "", "")
                .enqueue(new Callback<RecordListResponse>() {
                    @Override
                    public void onResponse(Call<RecordListResponse> call,
                                           Response<RecordListResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().records != null) {
                            adapter.updateData(response.body().records);
                            binding.tvEmptyRecords.setVisibility(
                                    response.body().records.isEmpty() ? View.VISIBLE : View.GONE);
                        } else if (response.code() == 403) {
                            binding.tvAccessDenied.setVisibility(View.VISIBLE);
                        }
                    }
                    @Override
                    public void onFailure(Call<RecordListResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                        Toast.makeText(PatientRecordsActivity.this,
                                "Network error", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @Override
    public boolean onSupportNavigateUp() { onBackPressed(); return true; }
}
