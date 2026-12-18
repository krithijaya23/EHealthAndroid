package com.aarogyarekha.data.model;

import com.google.gson.annotations.SerializedName;

public class User {
    @SerializedName("_id")          public String id;
    @SerializedName("fullName")     public String fullName;
    @SerializedName("email")        public String email;
    @SerializedName("role")         public String role;
    /** 'pending' or 'verified'. Doctors start as pending. Used for UI routing only. */
    @SerializedName("verificationStatus") public String verificationStatus;
    @SerializedName("profilePhoto") public String profilePhoto;
    @SerializedName("authProvider") public String authProvider;
    @SerializedName("activeProfileId") public String activeProfileId;
}
