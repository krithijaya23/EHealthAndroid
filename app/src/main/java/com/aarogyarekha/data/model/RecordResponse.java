package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class RecordResponse extends BaseResponse {
    @SerializedName("record") public MedicalRecord record;
}
