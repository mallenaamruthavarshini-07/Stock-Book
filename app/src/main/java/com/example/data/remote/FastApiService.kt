package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class HealthResponse(val status: String, val db: String? = null, val version: String? = null)

@JsonClass(generateAdapter = true)
data class AuthPinRequest(
    val full_name: String,
    val pin: String,
    val business_name: String = "",
    val device_id: String = "android-device"
)

@JsonClass(generateAdapter = true)
data class AuthChangePinRequest(
    val current_pin: String,
    val new_pin: String
)

@JsonClass(generateAdapter = true)
data class AuthRefreshRequest(val refresh_token: String, val device_id: String)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String,
    val full_name: String,
    val business_name: String
)

@JsonClass(generateAdapter = true)
data class AuthTokenResponse(
    val access_token: String,
    val refresh_token: String,
    val token_type: String = "bearer",
    val user: AuthUserDto
)

@JsonClass(generateAdapter = true)
data class SyncOpDto(
    val client_op_id: String,
    val entity_type: String,
    val entity_id: String,
    val operation: String,
    val base_version: Int,
    val payload_json: String
)

@JsonClass(generateAdapter = true)
data class SyncPushRequest(val device_id: String, val operations: List<SyncOpDto>)

@JsonClass(generateAdapter = true)
data class SyncOpResultDto(
    val client_op_id: String,
    val status: String, // APPLIED, DUPLICATE_IGNORED, CONFLICT, VALIDATION_ERROR
    val server_version: Int? = null,
    val server_payload_json: String? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class SyncPushResponse(val results: List<SyncOpResultDto>)

@JsonClass(generateAdapter = true)
data class SyncDeltaRecordDto(
    val entity_type: String,
    val entity_id: String,
    val version: Int,
    val deleted_at: Long? = null,
    val payload_json: String
)

@JsonClass(generateAdapter = true)
data class SyncPullResponse(
    val next_cursor: String,
    val has_more: Boolean,
    val records: List<SyncDeltaRecordDto>
)

@JsonClass(generateAdapter = true)
data class RemoteReportSummaryDto(
    val user_id: String,
    val total_products: Int,
    val total_sub_products: Int,
    val old_stock_added: Double,
    val new_stock_added: Double,
    val total_old_plus_new: Double,
    val total_sold: Double,
    val remaining_stock: Double,
    val active_sales_count: Int
)

@JsonClass(generateAdapter = true)
data class ResolveConflictRequest(val resolution: String, val merged_payload_json: String? = null)

interface FastApiService {
    @GET("api/v1/health")
    suspend fun health(): Response<HealthResponse>

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: AuthPinRequest): Response<AuthTokenResponse>

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: AuthPinRequest): Response<AuthTokenResponse>

    @POST("api/v1/auth/continue")
    suspend fun continueWithPin(@Body body: AuthPinRequest): Response<AuthTokenResponse>

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body body: AuthRefreshRequest): Response<AuthTokenResponse>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body body: AuthRefreshRequest): Response<Unit>

    @POST("api/v1/auth/change-pin")
    suspend fun changePin(@Body body: AuthChangePinRequest): Response<Unit>

    @retrofit2.http.DELETE("api/v1/auth/account")
    suspend fun deleteAccount(): Response<Unit>

    @GET("api/v1/me")
    suspend fun me(): Response<AuthUserDto>

    @GET("api/v1/reports/summary")
    suspend fun reportsSummary(): Response<RemoteReportSummaryDto>

    @POST("api/v1/sync/push")
    suspend fun syncPush(@Body body: SyncPushRequest): Response<SyncPushResponse>

    @GET("api/v1/sync/pull")
    suspend fun syncPull(
        @Query("cursor") cursor: String,
        @Query("limit") limit: Int = 200
    ): Response<SyncPullResponse>

    @POST("api/v1/sync/conflicts/{id}/resolve")
    suspend fun resolveConflict(
        @Path("id") conflictId: String,
        @Body body: ResolveConflictRequest
    ): Response<Unit>
}
