package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public class DoctorListResponse extends BaseResponse {
    @SerializedName("doctors") public List<DoctorRelationship> doctors;
}
