package com.aarogyarekha.data.api;

import com.aarogyarekha.data.model.*;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.*;
import java.util.Map;

public interface ApiService {

    // ── AUTH ────────────────────────────────────────────────────────────────
    @POST("auth/signup")
    Call<AuthResponse> signup(@Body SignupRequest body);

    @POST("auth/login")
    Call<AuthResponse> login(@Body LoginRequest body);

    @GET("auth/me")
    Call<UserResponse> getMe(@Header("Authorization") String token);

    @PUT("auth/update")
    Call<UserResponse> updateProfile(@Header("Authorization") String token,
                                      @Body Map<String, String> body);

    @PUT("auth/change-password")
    Call<BaseResponse> changePassword(@Header("Authorization") String token,
                                       @Body Map<String, String> body);

    @POST("auth/forgot-password")
    Call<BaseResponse> forgotPassword(@Body Map<String, String> body);

    @POST("auth/verify-otp")
    Call<OtpVerifyResponse> verifyOtp(@Body Map<String, String> body);

    @POST("auth/reset-password")
    Call<BaseResponse> resetPassword(@Body Map<String, String> body);

    // ── PROFILES ────────────────────────────────────────────────────────────
    @GET("profiles")
    Call<ProfileListResponse> getProfiles(@Header("Authorization") String token);

    @POST("profiles")
    Call<ProfileResponse> createProfile(@Header("Authorization") String token,
                                         @Body ProfileRequest body);

    @PUT("profiles/{id}")
    Call<ProfileResponse> updateProfile(@Header("Authorization") String token,
                                         @Path("id") String id,
                                         @Body ProfileRequest body);

    @DELETE("profiles/{id}")
    Call<BaseResponse> deleteProfile(@Header("Authorization") String token,
                                      @Path("id") String id);

    // ── RECORDS ─────────────────────────────────────────────────────────────
    @GET("records")
    Call<RecordListResponse> getRecords(@Header("Authorization") String token,
                                         @Query("ownerUserId") String ownerUserId,
                                         @Query("profileId") String profileId,
                                         @Query("page") int page,
                                         @Query("limit") int limit,
                                         @Query("search") String search,
                                         @Query("recordType") String recordType);

    @GET("records/detail/{id}")
    Call<RecordResponse> getRecord(@Header("Authorization") String token,
                                    @Path("id") String id);

    @Multipart
    @POST("records/ocr-extract")
    Call<OcrExtractResponse> ocrExtract(@Header("Authorization") String token,
                                         @Part MultipartBody.Part file,
                                         @Part("recordType") RequestBody recordType);

    @Multipart
    @POST("records/upload")
    Call<RecordResponse> uploadRecord(@Header("Authorization") String token,
                                       @PartMap Map<String, RequestBody> fields,
                                       @Part MultipartBody.Part file);

    @PUT("records/{id}")
    Call<RecordResponse> updateRecord(@Header("Authorization") String token,
                                       @Path("id") String id,
                                       @Body Map<String, Object> body);

    @Streaming
    @GET("records/detail/{id}/file")
    Call<okhttp3.ResponseBody> downloadFile(@Header("Authorization") String token,
                                             @Path("id") String id);

    @DELETE("records/{id}")
    Call<BaseResponse> deleteRecord(@Header("Authorization") String token,
                                     @Path("id") String id);

    // ── ANALYTICS ───────────────────────────────────────────────────────────
    @GET("analytics")
    Call<AnalyticsResponse> getAnalytics(@Header("Authorization") String token,
                                          @Query("ownerUserId") String profileId);

    @GET("analytics/dashboard")
    Call<DashboardStatsResponse> getDashboardStats(@Header("Authorization") String token);

    // ── SUMMARY ─────────────────────────────────────────────────────────────
    @GET("summary")
    Call<SummaryResponse> getSummary(@Header("Authorization") String token,
                                      @Query("ownerUserId") String profileId);

    // ── ACCESS CONTROL ──────────────────────────────────────────────────────
    @GET("access/lookup-user")
    Call<AccessResponse> lookupUser(@Header("Authorization") String token,
                                     @Query("email") String email);

    @GET("access/granted")
    Call<AccessListResponse> getGrantedAccess(@Header("Authorization") String token);

    @GET("access/shared-with-me")
    Call<AccessListResponse> getSharedWithMe(@Header("Authorization") String token);

    @POST("access/share")
    Call<AccessResponse> shareAccess(@Header("Authorization") String token,
                                      @Body ShareAccessRequest body);

    @POST("access/accept/{id}")
    Call<BaseResponse> acceptInvitation(@Header("Authorization") String token,
                                          @Path("id") String accessId);

    @PUT("access/permissions/{id}")
    Call<AccessResponse> updateAccessPermissions(@Header("Authorization") String token,
                                                   @Path("id") String accessId,
                                                   @Body ShareAccessRequest body);

    @GET("access/shared-profile/{profileId}")
    Call<com.aarogyarekha.data.model.SharedProfileResponse> getSharedProfileRecords(
            @Header("Authorization") String token,
            @Path("profileId") String profileId);

    @DELETE("access/revoke/{id}")
    Call<BaseResponse> revokeAccess(@Header("Authorization") String token,
                                     @Path("id") String accessId);

    // ── DOCTOR-PATIENT RELATIONSHIPS ────────────────────────────────────────
    @GET("doctor-patient/lookup")
    Call<DoctorLookupResponse> lookupDoctor(@Header("Authorization") String token,
                                             @Query("email") String email);

    @POST("doctor-patient/add")
    Call<BaseResponse> addDoctor(@Header("Authorization") String token,
                                  @Body AddDoctorRequest body);

    @GET("doctor-patient/my-doctors")
    Call<DoctorListResponse> getMyDoctors(@Header("Authorization") String token);

    @DELETE("doctor-patient/remove/{doctorId}")
    Call<BaseResponse> removeDoctor(@Header("Authorization") String token,
                                     @Path("doctorId") String doctorId);
}
