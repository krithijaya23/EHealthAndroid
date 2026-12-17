package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class RecordListResponse extends BaseResponse {
    @SerializedName("records")    public List<MedicalRecord> records;
    @SerializedName("pagination") public Pagination pagination;

    public static class Pagination {
        @SerializedName("total") public int total;
        @SerializedName("page")  public int page;
        @SerializedName("pages") public int pages;
        @SerializedName("limit") public int limit;
    }
}
