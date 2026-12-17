package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class UserResponse extends BaseResponse {
    @SerializedName("user") public User user;
}
