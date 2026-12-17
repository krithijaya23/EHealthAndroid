package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class ProfileResponse extends BaseResponse {
    @SerializedName("profile") public FamilyProfile profile;
}
