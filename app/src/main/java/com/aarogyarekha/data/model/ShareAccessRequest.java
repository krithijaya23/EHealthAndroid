package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

/** Body for POST access/share and PUT access/permissions/{id}. */
public class ShareAccessRequest {
    @SerializedName("targetEmail") public String targetEmail;
    @SerializedName("profileId")   public String profileId;
    @SerializedName("canView")     public boolean canView;
    @SerializedName("canUpload")   public boolean canUpload;
    @SerializedName("canEdit")     public boolean canEdit;
    /** ISO-8601 UTC timestamp chosen with the date + time pickers. */
    @SerializedName("expiresAt")   public String expiresAt;
}
