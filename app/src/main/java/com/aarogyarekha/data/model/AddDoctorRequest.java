package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class AddDoctorRequest {
    @SerializedName("doctorEmail") public String doctorEmail;
    public AddDoctorRequest(String email) { this.doctorEmail = email; }
}
