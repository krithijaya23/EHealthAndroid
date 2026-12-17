package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class AccessResponse extends BaseResponse {
    @SerializedName("access") public AccessControl access;
}
