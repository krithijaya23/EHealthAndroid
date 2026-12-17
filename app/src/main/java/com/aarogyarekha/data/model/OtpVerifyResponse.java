package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class OtpVerifyResponse extends BaseResponse {
    @SerializedName("resetToken") public String resetToken;
}
