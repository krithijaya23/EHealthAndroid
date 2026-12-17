package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class ProfileListResponse extends BaseResponse {
    @SerializedName("profiles") public List<FamilyProfile> profiles;
}
