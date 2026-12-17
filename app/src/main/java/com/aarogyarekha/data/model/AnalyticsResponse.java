package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class AnalyticsResponse extends BaseResponse {
    @SerializedName("analytics") public Analytics analytics;

    public static class Analytics {
        @SerializedName("totalRecords")           public int totalRecords;
        @SerializedName("monthlyVisits")          public List<MonthlyVisit> monthlyVisits;
        @SerializedName("diagnosisDistribution")  public List<DiagnosisItem> diagnosisDistribution;
        @SerializedName("hospitalVisits")         public List<HospitalVisit> hospitalVisits;
        @SerializedName("recordTypeDistribution") public List<RecordTypeItem> recordTypeDistribution;
    }

    public static class MonthlyVisit {
        @SerializedName("month") public String month;
        @SerializedName("count") public int count;
    }

    public static class DiagnosisItem {
        @SerializedName("name")  public String name;
        @SerializedName("value") public int value;
    }

    public static class HospitalVisit {
        @SerializedName("name")   public String name;
        @SerializedName("visits") public int visits;
    }

    public static class RecordTypeItem {
        @SerializedName("name")  public String name;
        @SerializedName("value") public int value;
    }
}
