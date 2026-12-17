package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class SummaryResponse extends BaseResponse {
    @SerializedName("summary") public Summary summary;

    public static class Summary {
        @SerializedName("totalVisits")         public int totalVisits;
        @SerializedName("patientSummary")      public String patientSummary;
        @SerializedName("doctorSummary")       public String doctorSummary;
        @SerializedName("insights")            public List<String> insights;
        @SerializedName("frequentDiagnoses")   public List<NameCount> frequentDiagnoses;
        @SerializedName("currentMedications")  public List<NameCount> currentMedications;
        @SerializedName("recentTrends")        public List<String> recentTrends;
    }

    public static class NameCount {
        @SerializedName("name")  public String name;
        @SerializedName("count") public int count;
    }
}
