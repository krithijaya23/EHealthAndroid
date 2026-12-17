package com.aarogyarekha.data.model;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class MedicalRecord {
    @SerializedName("_id")             public String id;
    @SerializedName("ownerUserId")     public String ownerUserId;
    @SerializedName("uploadedByUserId") public String uploadedByUserId;
    @SerializedName("profileId")       public String profileId;
    @SerializedName("recordType")      public String recordType;
    @SerializedName("doctorName")      public String doctorName;
    @SerializedName("hospitalName")    public String hospitalName;
    @SerializedName("diagnosis")       public String diagnosis;
    @SerializedName("notes")           public String notes;
    @SerializedName("visitDate")       public String visitDate;
    @SerializedName("extractedText")   public String extractedText;
    @SerializedName("ocrProcessed")    public boolean ocrProcessed;
    @SerializedName("ocrConfidence")   public String ocrConfidence;
    @SerializedName("createdAt")       public String createdAt;
    @SerializedName("updatedAt")       public String updatedAt;

    // Prescription
    @SerializedName("medicines")       public List<Medicine> medicines;

    // Lab Report
    @SerializedName("labName")         public String labName;
    @SerializedName("patientName")     public String patientName;
    @SerializedName("labTests")        public List<LabTest> labTests;
    @SerializedName("impression")      public String impression;

    // Scan
    @SerializedName("scanType")        public String scanType;
    @SerializedName("bodyPart")        public String bodyPart;
    @SerializedName("findings")        public String findings;

    // Discharge
    @SerializedName("admissionDate")   public String admissionDate;
    @SerializedName("dischargeDate")   public String dischargeDate;
    @SerializedName("treatmentSummary") public String treatmentSummary;

    @SerializedName("uploadedByName")   public String uploadedByName;
    @SerializedName("lastEditedByName") public String lastEditedByName;
    @SerializedName("lastEditedAt")     public String lastEditedAt;

    // File
    @SerializedName("filePath")        public String filePath;
    @SerializedName("fileOriginalName") public String fileOriginalName;
    @SerializedName("fileMimeType")    public String fileMimeType;

    public static class Medicine {
        @SerializedName("name")      public String name;
        @SerializedName("dosage")    public String dosage;
        @SerializedName("frequency") public String frequency;
        @SerializedName("duration")  public String duration;
    }

    public static class LabTest {
        @SerializedName("testName")    public String testName;
        @SerializedName("value")       public String value;
        @SerializedName("unit")        public String unit;
        @SerializedName("normalRange") public String normalRange;
        @SerializedName("status")      public String status;
    }

    public String getDisplayTitle() {
        if (hospitalName != null && !hospitalName.isEmpty()) return hospitalName;
        if (diagnosis != null && !diagnosis.isEmpty())       return diagnosis;
        if (doctorName != null && !doctorName.isEmpty())     return "Dr. " + doctorName;
        return recordType != null ? recordType : "Medical Record";
    }
}
