package com.bettermyskoda.core.network

import com.bettermyskoda.core.network.dto.ChargingCurrentRequest
import com.bettermyskoda.core.network.dto.ChargingLimitRequest
import com.bettermyskoda.core.network.dto.ChargingProfileDto
import com.bettermyskoda.core.network.dto.ChargeModeRequest
import com.bettermyskoda.core.network.dto.StartAirConditioningRequest
import com.bettermyskoda.core.network.dto.StartAuxiliaryHeatingRequest
import com.bettermyskoda.core.network.dto.VehicleResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * MySkoda Public API v1. All endpoints are authenticated with the `X-API-Key` header
 * (added by [ApiKeyInterceptor]). Returns [Response] so callers can read the
 * `X-API-Key-Expires-At` and `RateLimit-*` headers. Command endpoints answer 202 with
 * an empty body, hence `Response<Void>`.
 */
interface SkodaApi {

    @GET("api/v1/vehicles/{vin}")
    suspend fun getVehicle(
        @Path("vin") vin: String,
        @Query("include") include: String? = null,
    ): Response<VehicleResponseDto>

    @POST("api/v1/vehicles/{vin}/charging/start")
    suspend fun startCharging(@Path("vin") vin: String): Response<Void>

    @POST("api/v1/vehicles/{vin}/charging/stop")
    suspend fun stopCharging(@Path("vin") vin: String): Response<Void>

    @PUT("api/v1/vehicles/{vin}/charging/current")
    suspend fun setChargingCurrent(
        @Path("vin") vin: String,
        @Body body: ChargingCurrentRequest,
    ): Response<Void>

    @PUT("api/v1/vehicles/{vin}/charging/limit")
    suspend fun setChargingLimit(
        @Path("vin") vin: String,
        @Body body: ChargingLimitRequest,
    ): Response<Void>

    @PUT("api/v1/vehicles/{vin}/charging/mode")
    suspend fun setChargeMode(
        @Path("vin") vin: String,
        @Body body: ChargeModeRequest,
    ): Response<Void>

    @PUT("api/v1/vehicles/{vin}/charging-profiles/{id}")
    suspend fun updateChargingProfile(
        @Path("vin") vin: String,
        @Path("id") id: Long,
        @Body body: ChargingProfileDto,
    ): Response<Void>

    @POST("api/v1/vehicles/{vin}/air-conditioning/start")
    suspend fun startAirConditioning(
        @Path("vin") vin: String,
        @Body body: StartAirConditioningRequest,
    ): Response<Void>

    @POST("api/v1/vehicles/{vin}/air-conditioning/stop")
    suspend fun stopAirConditioning(@Path("vin") vin: String): Response<Void>

    @POST("api/v1/vehicles/{vin}/auxiliary-heating/start")
    suspend fun startAuxiliaryHeating(
        @Path("vin") vin: String,
        @Body body: StartAuxiliaryHeatingRequest,
    ): Response<Void>

    @POST("api/v1/vehicles/{vin}/auxiliary-heating/stop")
    suspend fun stopAuxiliaryHeating(@Path("vin") vin: String): Response<Void>

    @POST("api/v1/vehicles/{vin}/active-ventilation/start")
    suspend fun startActiveVentilation(@Path("vin") vin: String): Response<Void>

    @POST("api/v1/vehicles/{vin}/active-ventilation/stop")
    suspend fun stopActiveVentilation(@Path("vin") vin: String): Response<Void>
}
