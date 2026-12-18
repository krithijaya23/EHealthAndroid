package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class DoctorRelationship {
    @SerializedName("relationshipId")   public String relationshipId;
    @SerializedName("doctorId")         public String doctorId;
    @SerializedName("fullName")         public String fullName;
    @SerializedName("email")            public String email;
    @SerializedName("profilePhoto")     public String profilePhoto;
    @SerializedName("verificationStatus") public String verificationStatus;
    @SerializedName("specialization")   public String specialization;
    @SerializedName("hospital")         public String hospital;
    @SerializedName("qualification")    public String qualification;
    @SerializedName("addedAt")          public String addedAt;
    @SerializedName("hasActiveGrant")   public boolean hasActiveGrant;
    @SerializedName("hasPendingGrant")  public boolean hasPendingGrant;
}
