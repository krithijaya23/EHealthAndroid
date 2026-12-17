package com.aarogyarekha.data.model;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class OcrExtractResponse extends BaseResponse {
    @SerializedName("extracted") public ExtractedData extracted;

    public static class ExtractedData {
        @SerializedName("documentType")         public String documentType;
        @SerializedName("ocrConfidence")        public String ocrConfidence;
        @SerializedName("extractedText")        public String extractedText;

        // Common fields
        @SerializedName("doctorName")           public String doctorName;
        @SerializedName("hospitalName")         public String hospitalName;
        @SerializedName("diagnosis")            public String diagnosis;
        @SerializedName("notes")                public String notes;
        @SerializedName("visitDate")            public String visitDate;

        // Lab Report
        @SerializedName("labName")              public String labName;
        @SerializedName("labReportName")        public String labReportName;
        @SerializedName("patientName")          public String patientName;
        @SerializedName("labTests")             public List<MedicalRecord.LabTest> labTests;
        @SerializedName("impression")           public String impression;

        // Scan
        @SerializedName("scanType")             public String scanType;
        @SerializedName("bodyPart")             public String bodyPart;
        @SerializedName("findings")             public String findings;

        // Prescription
        @SerializedName("medicines")            public List<MedicalRecord.Medicine> medicines;

        // Discharge
        @SerializedName("admissionDate")        public String admissionDate;
        @SerializedName("dischargeDate")        public String dischargeDate;
        @SerializedName("treatmentSummary")     public String treatmentSummary;
        @SerializedName("dischargeAdvice")      public String dischargeAdvice;
        @SerializedName("conditionAtDischarge") public String conditionAtDischarge;

        // Bill
        @SerializedName("billNumber")           public String billNumber;
        @SerializedName("totalAmount")          public String totalAmount;
        @SerializedName("lineItems")            public List<LineItem> lineItems;
    }

    public static class LineItem {
        @SerializedName("description") public String description;
        @SerializedName("amount")      public String amount;
    }
}
