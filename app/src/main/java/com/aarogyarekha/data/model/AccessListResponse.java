package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class AccessListResponse extends BaseResponse {
    @SerializedName("accessList") public List<AccessControl> accessList;
}
