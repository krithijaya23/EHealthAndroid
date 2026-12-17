package com.aarogyarekha.ui.analytics;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.aarogyarekha.data.api.ApiClient;
import com.aarogyarekha.data.model.AnalyticsResponse;
import com.aarogyarekha.data.model.SummaryResponse;
import com.aarogyarekha.databinding.FragmentAnalyticsBinding;
import com.aarogyarekha.utils.SessionManager;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.*;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import java.util.ArrayList;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AnalyticsFragment extends Fragment {

    private FragmentAnalyticsBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAnalyticsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        SessionManager session = SessionManager.getInstance(requireContext());
        String profileId = session.getActiveProfile();

        if (profileId == null) {
            binding.tvEmpty.setVisibility(View.VISIBLE);
            return;
        }

        loadAnalytics(session, profileId);
        loadSummary(session, profileId);
    }

    private void loadAnalytics(SessionManager session, String profileId) {
        binding.progressBar.setVisibility(View.VISIBLE);
        ApiClient.getApiService()
                .getAnalytics(session.getBearerToken(), profileId)
                .enqueue(new Callback<AnalyticsResponse>() {
                    @Override
                    public void onResponse(Call<AnalyticsResponse> call,
                                           Response<AnalyticsResponse> response) {
                        binding.progressBar.setVisibility(View.GONE);
                        if (response.isSuccessful() && response.body() != null
                                && response.body().analytics != null) {
                            AnalyticsResponse.Analytics a = response.body().analytics;
                            setupLineChart(a.monthlyVisits);
                            setupPieChart(a.diagnosisDistribution);
                            setupBarChart(a.hospitalVisits);
                        }
                    }
                    @Override
                    public void onFailure(Call<AnalyticsResponse> call, Throwable t) {
                        binding.progressBar.setVisibility(View.GONE);
                    }
                });
    }

    private void setupLineChart(List<AnalyticsResponse.MonthlyVisit> data) {
        if (data == null || data.isEmpty()) return;
        List<Entry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) {
            entries.add(new Entry(i, data.get(i).count));
            labels.add(data.get(i).month);
        }
        LineDataSet dataSet = new LineDataSet(entries, "Monthly Visits");
        dataSet.setColor(Color.parseColor("#2563EB"));
        dataSet.setCircleColor(Color.parseColor("#2563EB"));
        dataSet.setLineWidth(2f);
        dataSet.setCircleRadius(4f);
        dataSet.setDrawFilled(true);
        dataSet.setFillColor(Color.parseColor("#DBEAFE"));

        binding.lineChart.setData(new LineData(dataSet));
        binding.lineChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        binding.lineChart.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        binding.lineChart.getXAxis().setGranularity(1f);
        binding.lineChart.getDescription().setEnabled(false);
        binding.lineChart.getLegend().setEnabled(false);
        binding.lineChart.animateX(800);
        binding.lineChart.invalidate();
    }

    private void setupPieChart(List<AnalyticsResponse.DiagnosisItem> data) {
        if (data == null || data.isEmpty()) return;
        List<PieEntry> entries = new ArrayList<>();
        int[] colors = {
                Color.parseColor("#2563EB"), Color.parseColor("#7C3AED"),
                Color.parseColor("#059669"), Color.parseColor("#D97706"),
                Color.parseColor("#EF4444"), Color.parseColor("#0891B2")
        };
        for (AnalyticsResponse.DiagnosisItem item : data) {
            entries.add(new PieEntry(item.value, item.name));
        }
        PieDataSet dataSet = new PieDataSet(entries, "Diagnoses");
        dataSet.setColors(colors);
        dataSet.setSliceSpace(3f);
        dataSet.setValueTextSize(11f);

        binding.pieChart.setData(new PieData(dataSet));
        binding.pieChart.getDescription().setEnabled(false);
        binding.pieChart.setUsePercentValues(true);
        binding.pieChart.setCenterText("Diagnoses");
        binding.pieChart.setCenterTextSize(14f);
        binding.pieChart.animateY(800);
        binding.pieChart.invalidate();
    }

    private void setupBarChart(List<AnalyticsResponse.HospitalVisit> data) {
        if (data == null || data.isEmpty()) return;
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) {
            entries.add(new BarEntry(i, data.get(i).visits));
            labels.add(data.get(i).name);
        }
        BarDataSet dataSet = new BarDataSet(entries, "Hospital Visits");
        dataSet.setColor(Color.parseColor("#7C3AED"));
        dataSet.setValueTextSize(10f);

        binding.barChart.setData(new BarData(dataSet));
        binding.barChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        binding.barChart.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        binding.barChart.getXAxis().setGranularity(1f);
        binding.barChart.getDescription().setEnabled(false);
        binding.barChart.getLegend().setEnabled(false);
        binding.barChart.animateY(800);
        binding.barChart.invalidate();
    }

    private void loadSummary(SessionManager session, String profileId) {
        ApiClient.getApiService()
                .getSummary(session.getBearerToken(), profileId)
                .enqueue(new Callback<SummaryResponse>() {
                    @Override
                    public void onResponse(Call<SummaryResponse> call,
                                           Response<SummaryResponse> response) {
                        if (response.isSuccessful() && response.body() != null
                                && response.body().summary != null) {
                            SummaryResponse.Summary s = response.body().summary;
                            if (s.patientSummary != null)
                                binding.tvPatientSummary.setText(s.patientSummary);
                            if (s.insights != null && !s.insights.isEmpty()) {
                                StringBuilder sb = new StringBuilder();
                                for (String insight : s.insights)
                                    sb.append("• ").append(insight).append("\n");
                                binding.tvInsights.setText(sb.toString().trim());
                            }
                        }
                    }
                    @Override
                    public void onFailure(Call<SummaryResponse> call, Throwable t) {}
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
