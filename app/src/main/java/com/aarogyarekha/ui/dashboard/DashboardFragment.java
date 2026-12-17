package com.aarogyarekha.ui.dashboard;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.R;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.DashboardStatsResponse;
import com.aarogyarekha.data.model.ProfileListResponse;
import com.aarogyarekha.databinding.FragmentDashboardBinding;
import com.aarogyarekha.ui.records.RecordDetailActivity;
import com.aarogyarekha.ui.records.UploadRecordActivity;
import com.aarogyarekha.utils.SessionManager;
import java.util.ArrayList;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class DashboardFragment extends Fragment {

    private FragmentDashboardBinding binding;
    private RecentRecordsAdapter adapter;
    private boolean viewCreated = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        SessionManager session = SessionManager.getInstance(requireContext());

        String name = session.getUserName();
        String firstName = (name != null && !name.isEmpty()) ? name.split(" ")[0] : "there";
        binding.tvGreeting.setText("Good day, " + firstName + "!");
        binding.tvEmail.setText(session.getUserEmail() != null ? session.getUserEmail() : "");

        adapter = new RecentRecordsAdapter(new ArrayList<>(), record -> {
            Intent intent = new Intent(requireContext(), RecordDetailActivity.class);
            intent.putExtra("record_id", record.id);
            startActivity(intent);
        });
        binding.rvRecentRecords.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvRecentRecords.setAdapter(adapter);

        binding.btnUpload.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), UploadRecordActivity.class)));

        binding.btnViewHistory.setOnClickListener(v -> {
            try {
                Navigation.findNavController(requireActivity(), R.id.nav_host_fragment)
                        .navigate(R.id.nav_history);
            } catch (Exception ignored) {}
        });

        viewCreated = true;
        loadAll(session);
    }

    @Override
    public void onResume() {
        super.onResume();
        // Refresh every time the user returns to the dashboard (e.g. after upload)
        if (viewCreated && binding != null) {
            loadAll(SessionManager.getInstance(requireContext()));
        }
    }

    private void loadAll(SessionManager session) {
        loadDashboardStats(session);
        loadProfiles(session);
    }

    private void loadDashboardStats(SessionManager session) {
        if (binding == null) return;
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.tvNoRecords.setVisibility(View.GONE);

        ApiClient.getApiService()
                .getDashboardStats(session.getBearerToken())
                .enqueue(new Callback<DashboardStatsResponse>() {
                    @Override
                    public void onResponse(Call<DashboardStatsResponse> call,
                                           Response<DashboardStatsResponse> response) {
                        if (binding == null) return;
                        // Always hide spinner — regardless of outcome
                        binding.progressBar.setVisibility(View.GONE);

                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().success
                                && response.body().stats != null) {

                            DashboardStatsResponse.Stats stats = response.body().stats;
                            binding.tvTotalRecords.setText(String.valueOf(stats.totalRecords));
                            binding.tvThisMonth.setText(String.valueOf(stats.recordsThisMonth));

                            if (stats.recentRecords != null && !stats.recentRecords.isEmpty()) {
                                adapter.updateData(stats.recentRecords);
                                binding.tvNoRecords.setVisibility(View.GONE);
                            } else {
                                adapter.updateData(new ArrayList<>());
                                binding.tvNoRecords.setVisibility(View.VISIBLE);
                            }
                        } else {
                            // Non-success response — show empty state, not infinite spinner
                            binding.tvNoRecords.setText("Could not load records. Pull to refresh.");
                            binding.tvNoRecords.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onFailure(Call<DashboardStatsResponse> call, Throwable t) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        binding.tvNoRecords.setText("Network error. Check connection.");
                        binding.tvNoRecords.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void loadProfiles(SessionManager session) {
        if (binding == null) return;
        ApiClient.getApiService()
                .getProfiles(session.getBearerToken())
                .enqueue(new Callback<ProfileListResponse>() {
                    @Override
                    public void onResponse(Call<ProfileListResponse> call,
                                           Response<ProfileListResponse> response) {
                        if (binding == null) return;
                        if (response.isSuccessful()
                                && response.body() != null
                                && response.body().profiles != null) {
                            binding.tvProfileCount.setText(
                                    String.valueOf(response.body().profiles.size()));
                        }
                    }
                    @Override
                    public void onFailure(Call<ProfileListResponse> call, Throwable t) {}
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        viewCreated = false;
        binding = null;
    }
}
