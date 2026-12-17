package com.aarogyarekha.ui.records;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.RecordListResponse;
import com.aarogyarekha.databinding.FragmentHistoryBinding;
import com.aarogyarekha.utils.SessionManager;
import java.util.ArrayList;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class HistoryFragment extends Fragment {

    private FragmentHistoryBinding binding;
    private RecordsAdapter adapter;
    private String currentSearch = "";
    private String currentType   = "";
    private boolean loaded       = false;

    // Debounce handler — waits 400ms after last keystroke before searching
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable searchRunnable;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        adapter = new RecordsAdapter(new ArrayList<>(), record -> {
            Intent intent = new Intent(requireContext(), RecordDetailActivity.class);
            intent.putExtra("record_id", record.id);
            startActivity(intent);
        });
        binding.rvRecords.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvRecords.setAdapter(adapter);

        binding.fabUpload.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), UploadRecordActivity.class)));

        // Debounced search — waits 400ms after user stops typing
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                currentSearch = s.toString();
                if (searchRunnable != null) searchHandler.removeCallbacks(searchRunnable);
                searchRunnable = () -> loadRecords();
                searchHandler.postDelayed(searchRunnable, 400);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.chipAll.setOnClickListener(v -> { currentType = ""; loadRecords(); });
        binding.chipPrescription.setOnClickListener(v -> { currentType = "Prescription"; loadRecords(); });
        binding.chipLab.setOnClickListener(v -> { currentType = "Lab Report"; loadRecords(); });
        binding.chipScan.setOnClickListener(v -> { currentType = "Scan"; loadRecords(); });

        binding.swipeRefresh.setOnRefreshListener(this::loadRecords);
        loadRecords();
        loaded = true;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Only reload on subsequent resumes (not on first creation)
        if (loaded) loadRecords();
    }

    private void loadRecords() {
        if (binding == null) return;
        SessionManager session = SessionManager.getInstance(requireContext());
        String profileId = session.getActiveProfile();
        if (profileId == null) {
            binding.tvEmpty.setText("Please select a family profile first.");
            binding.tvEmpty.setVisibility(View.VISIBLE);
            binding.progressBar.setVisibility(View.GONE);
            return;
        }

        // Reset empty text before each fresh load
        binding.tvEmpty.setText(getString(com.aarogyarekha.R.string.no_records));
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.tvEmpty.setVisibility(View.GONE);

        ApiClient.getApiService()
                .getRecords(session.getBearerToken(), null, profileId,
                        1, 20, currentSearch, currentType)
                .enqueue(new Callback<RecordListResponse>() {
                    @Override
                    public void onResponse(Call<RecordListResponse> call,
                                           Response<RecordListResponse> response) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        binding.swipeRefresh.setRefreshing(false);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().records != null) {
                            adapter.updateData(response.body().records);
                            boolean empty = response.body().records.isEmpty();
                            binding.tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
                        }
                    }
                    @Override
                    public void onFailure(Call<RecordListResponse> call, Throwable t) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        binding.swipeRefresh.setRefreshing(false);
                        binding.tvEmpty.setText("Network error. Pull to refresh.");
                        binding.tvEmpty.setVisibility(View.VISIBLE);
                    }
                });
    }

    @Override
    public void onDestroyView() {
        if (searchRunnable != null) searchHandler.removeCallbacks(searchRunnable);
        super.onDestroyView();
        binding = null;
    }
}
