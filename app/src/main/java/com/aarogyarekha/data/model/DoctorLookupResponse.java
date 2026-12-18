package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class DoctorLookupResponse extends BaseResponse {
    @SerializedName("doctor")    public DoctorInfo doctor;
    @SerializedName("errorCode") public String errorCode;

    public static class DoctorInfo {
        @SerializedName("_id")              public String id;
        @SerializedName("fullName")         public String fullName;
        @SerializedName("email")            public String email;
        @SerializedName("verificationStatus") public String verificationStatus;
        @SerializedName("specialization")   public String specialization;
        @SerializedName("hospital")         public String hospital;
        @SerializedName("qualification")    public String qualification;
    }
}
