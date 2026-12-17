package com.aarogyarekha.data.model;

import com.google.gson.annotations.SerializedName;

public class BaseResponse {
    @SerializedName("success") public boolean success;
    @SerializedName("message") public String message;
}
