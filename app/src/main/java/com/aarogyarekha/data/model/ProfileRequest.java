package com.aarogyarekha.data.model;
import com.google.gson.annotations.SerializedName;

public class ProfileRequest {
    @SerializedName("profileName")  public String profileName;
    @SerializedName("actualName")   public String actualName;
    @SerializedName("age")          public int age;
    @SerializedName("gender")       public String gender;
    @SerializedName("bloodGroup")   public String bloodGroup;
    @SerializedName("relationship") public String relationship;
}
