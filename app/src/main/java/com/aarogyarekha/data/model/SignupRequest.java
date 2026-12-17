package com.aarogyarekha.data.model;

import com.google.gson.annotations.SerializedName;

public class SignupRequest {
    @SerializedName("fullName") public String fullName;
    @SerializedName("email")    public String email;
    @SerializedName("password") public String password;
    @SerializedName("role")     public String role;

    public SignupRequest(String fullName, String email, String password, String role) {
        this.fullName = fullName;
        this.email    = email;
        this.password = password;
        this.role     = role;
    }
}
