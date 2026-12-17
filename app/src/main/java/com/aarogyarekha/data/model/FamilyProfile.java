package com.aarogyarekha.data.model;

import com.google.gson.annotations.SerializedName;

public class FamilyProfile {
    @SerializedName("_id")             public String id;
    @SerializedName("profileName")     public String profileName;
    @SerializedName("actualName")      public String actualName;
    @SerializedName("age")             public int age;
    @SerializedName("gender")          public String gender;
    @SerializedName("bloodGroup")      public String bloodGroup;
    @SerializedName("relationship")    public String relationship;
    @SerializedName("isDefaultProfile") public boolean isDefaultProfile;
    @SerializedName("allergies")       public java.util.List<String> allergies;
    @SerializedName("chronicConditions") public java.util.List<String> chronicConditions;
}
