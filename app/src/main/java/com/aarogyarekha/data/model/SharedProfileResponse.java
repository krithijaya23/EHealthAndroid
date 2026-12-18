package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;
import java.util.List;

/**
 * Response from GET /api/access/shared-profile/:profileId
 * Returns the owner's records AND the caller's permissions, so the UI can
 * show/hide the Upload FAB and Edit button based on live server data rather than
 * relying solely on the extras passed at activity launch.
 */
public class SharedProfileResponse extends BaseResponse {
    @SerializedName("records")     public List<MedicalRecord> records;
    @SerializedName("ownerUserId") public String ownerUserId;
    @SerializedName("profileId")   public String profileId;
    @SerializedName("accessId")    public String accessId;
    @SerializedName("expiryDate")  public String expiryDate;
    @SerializedName("permissions") public Permissions permissions;

    public static class Permissions {
        @SerializedName("canView")   public boolean canView;
        @SerializedName("canUpload") public boolean canUpload;
        @SerializedName("canEdit")   public boolean canEdit;
    }
}
