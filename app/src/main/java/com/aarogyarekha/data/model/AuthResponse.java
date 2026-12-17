package com.aarogyarekha.data.model;

import com.google.gson.annotations.SerializedName;

public class AuthResponse extends BaseResponse {
    @SerializedName("token") public String token;
    @SerializedName("user")  public User user;
}
