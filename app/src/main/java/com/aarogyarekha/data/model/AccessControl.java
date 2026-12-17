package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class AccessControl {
    @SerializedName("_id")          public String id;
    @SerializedName("targetEmail")  public String targetEmail;
    @SerializedName("profileId")    public ProfileInfo profileId;
    @SerializedName("ownerUserId")  public OwnerInfo ownerUserId;
    @SerializedName("accessType")   public String accessType;
    @SerializedName("expiryDate")   public String expiryDate;
    @SerializedName("status")       public String status;
    @SerializedName("createdAt")    public String createdAt;

    public static class ProfileInfo {
        @SerializedName("_id")          public String id;
        @SerializedName("profileName")  public String profileName;
        @SerializedName("relationship") public String relationship;
        @SerializedName("actualName")   public String actualName;
    }

    public static class OwnerInfo {
        @SerializedName("_id")      public String id;
        @SerializedName("fullName") public String fullName;
        @SerializedName("email")    public String email;
    }
}
