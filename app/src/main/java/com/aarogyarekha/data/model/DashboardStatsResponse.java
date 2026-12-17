package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class DashboardStatsResponse extends BaseResponse {
    @SerializedName("stats") public Stats stats;

    public static class Stats {
        @SerializedName("totalRecords")     public int totalRecords;
        @SerializedName("recordsThisMonth") public int recordsThisMonth;
        @SerializedName("sharedCount")      public int sharedCount;
        @SerializedName("recentRecords")    public List<MedicalRecord> recentRecords;
    }
}
