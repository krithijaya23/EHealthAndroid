package com.aarogyarekha.ui.doctor;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AccessControl;
import com.aarogyarekha.data.model.AccessListResponse;
import com.aarogyarekha.data.model.DashboardStatsResponse;
import com.aarogyarekha.databinding.FragmentDoctorDashboardBinding;
import com.aarogyarekha.ui.dashboard.RecentRecordsAdapter;
import com.aarogyarekha.ui.records.RecordDetailActivity;
import com.aarogyarekha.utils.SessionManager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Doctor dashboard — every number comes from backend endpoints that are
 * grant-scoped for doctor role tokens (analytics/dashboard doctor branch and
 * access/shared-with-me). Read-only by construction: no upload/edit affordances.
 */
public class DoctorDashboardFragment extends Fragment {

    private FragmentDoctorDashboardBinding binding;
    private RecentRecordsAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDoctorDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        SessionManager session = SessionManager.getInstance(requireContext());
        binding.tvDocGreeting.setText("Welcome, Dr. " + firstName(session.getUserName()));
        binding.tvDocEmail.setText(session.getUserEmail() != null ? session.getUserEmail() : "");

        adapter = new RecentRecordsAdapter(new ArrayList<>(), record -> {
            Intent intent = new Intent(requireContext(), RecordDetailActivity.class);
            intent.putExtra("record_id", record.id);
            intent.putExtra("shared_can_edit", false); // doctors are strictly read-only
            startActivity(intent);
        });
        binding.rvDocRecentRecords.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvDocRecentRecords.setAdapter(adapter);

        loadStats(session);
        loadGrants(session);
    }

    @Override
    public void onResume() { super.onResume(); if (binding != null) {
        SessionManager s = SessionManager.getInstance(requireContext());
        loadStats(s); loadGrants(s);
    } }

    private String firstName(String name) {
        if (name == null || name.isEmpty()) return "";
        return name.split(" ")[0];
    }

    private void loadStats(SessionManager session) {
        binding.progressBar.setVisibility(View.VISIBLE);
        ApiClient.getApiService()
                .getDashboardStats(session.getBearerToken())
                .enqueue(new Callback<DashboardStatsResponse>() {
                    @Override
                    public void onResponse(Call<DashboardStatsResponse> call,
                                           Response<DashboardStatsResponse> response) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().stats != null) {
                            binding.tvAccessibleRecords.setText(
                                    String.valueOf(response.body().stats.totalRecords));
                            binding.tvPatientsCount.setText(
                                    String.valueOf(response.body().stats.sharedCount));
                            if (response.body().stats.recentRecords != null
                                    && !response.body().stats.recentRecords.isEmpty()) {
                                adapter.updateData(response.body().stats.recentRecords);
                                binding.tvNoRecords.setVisibility(View.GONE);
                            } else {
                                binding.tvNoRecords.setVisibility(View.VISIBLE);
                            }
                        } else {
                            binding.tvNoRecords.setVisibility(View.VISIBLE);
                        }
                    }
                    @Override
                    public void onFailure(Call<DashboardStatsResponse> call, Throwable t) {
                        if (binding == null) return;
                        binding.progressBar.setVisibility(View.GONE);
                        binding.tvNoRecords.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void loadGrants(SessionManager session) {
        ApiClient.getApiService()
                .getSharedWithMe(session.getBearerToken())
                .enqueue(new Callback<AccessListResponse>() {
                    @Override
                    public void onResponse(Call<AccessListResponse> call,
                                           Response<AccessListResponse> response) {
                        if (binding == null) return;
                        int expiring = 0;
                        long week = 7L * 24 * 3600 * 1000;
                        if (response.isSuccessful() && response.body() != null
                                && response.body().accessList != null) {
                            for (AccessControl g : response.body().accessList) {
                                if (!g.isActive()) continue;
                                Date d = parseIso(g.expiryDate);
                                if (d != null && d.getTime() - System.currentTimeMillis() <= week) expiring++;
                            }
                        }
                        binding.tvExpiringCount.setText(String.valueOf(expiring));
                    }
                    @Override
                    public void onFailure(Call<AccessListResponse> call, Throwable t) {}
                });
    }

    static Date parseIso(String iso) {
        if (iso == null || iso.isEmpty()) return null;
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            return in.parse(iso);
        } catch (Exception e) {
            try { return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).parse(iso); }
            catch (Exception ignored) { return null; }
        }
    }

    @Override
    public void onDestroyView() { super.onDestroyView(); binding = null; }
}
