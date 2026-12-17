package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class AccessControl {
    @SerializedName("_id")          public String id;
    @SerializedName("targetEmail")  public String targetEmail;
    @SerializedName("profileId")    public ProfileInfo profileId;   // populated profile (or null)
    @SerializedName("ownerUserId")  public OwnerInfo ownerUserId;   // populated owner (shared-with-me)
    @SerializedName("targetUserId") public TargetInfo targetUserId; // populated recipient (shared-by-me)

    // Combined capabilities
    @SerializedName("canView")      public boolean canView;
    @SerializedName("canUpload")     public boolean canUpload;
    @SerializedName("canEdit")      public boolean canEdit;

    // Legacy single capability (kept for backward compatibility)
    @SerializedName("accessType")   public String accessType;

    @SerializedName("expiryDate")   public String expiryDate;      // ISO UTC
    @SerializedName("status")       public String status;          // pending | active | expired | revoked
    @SerializedName("acceptedAt")   public String acceptedAt;
    @SerializedName("createdAt")    public String createdAt;
    @SerializedName("sharedBy")     public String sharedBy;

    public static class ProfileInfo {
        @SerializedName("_id")          public String id;
        @SerializedName("profileName")  public String profileName;
        @SerializedName("relationship") public String relationship;
        @SerializedName("actualName")   public String actualName;

        public String displayName() {
            return actualName != null && !actualName.isEmpty() ? actualName
                 : profileName != null ? profileName : "";
        }
    }

    public static class OwnerInfo {
        @SerializedName("_id")      public String id;
        @SerializedName("fullName") public String fullName;
        @SerializedName("email")    public String email;
    }

    public static class TargetInfo {
        @SerializedName("_id")      public String id;
        @SerializedName("fullName") public String fullName;
        @SerializedName("email")    public String email;
        @SerializedName("role")     public String role;
    }

    /** Human summary of granted capabilities, e.g. "View + Upload + Edit". */
    public String permissionSummary() {
        StringBuilder sb = new StringBuilder(canView ? "View" : "");
        if (canUpload) sb.append(sb.length() > 0 ? " + " : "").append("Upload");
        if (canEdit)   sb.append(sb.length() > 0 ? " + " : "").append("Edit");
        return sb.length() > 0 ? sb.toString() : "None";
    }

    public boolean isActive()     { return "active".equalsIgnoreCase(status); }
    public boolean isPending()   { return "pending".equalsIgnoreCase(status); }
    public boolean isExpired()   { return "expired".equalsIgnoreCase(status); }
    public boolean isRevoked()   { return "revoked".equalsIgnoreCase(status); }

    /** Recipient-side display: who shared with me. */
    public String ownerName() {
        return ownerUserId != null && ownerUserId.fullName != null ? ownerUserId.fullName : targetEmail;
    }

    /** Owner-side display: who received access. */
    public String recipientName() {
        if (targetUserId != null && targetUserId.fullName != null) return targetUserId.fullName;
        return targetEmail != null ? targetEmail : "";
    }
}
