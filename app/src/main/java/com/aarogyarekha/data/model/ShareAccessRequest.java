package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class ShareAccessRequest {
    @SerializedName("targetEmail") public String targetEmail;
    @SerializedName("profileId")   public String profileId;
    @SerializedName("accessType")  public String accessType;
    @SerializedName("expiryDays")  public String expiryDays;

    public ShareAccessRequest(String targetEmail, String profileId,
                               String accessType, String expiryDays) {
        this.targetEmail = targetEmail;
        this.profileId   = profileId;
        this.accessType  = accessType;
        this.expiryDays  = expiryDays;
    }
}
