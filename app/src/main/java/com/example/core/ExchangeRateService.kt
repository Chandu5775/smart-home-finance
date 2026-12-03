package com.example.core

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ExchangeRateApiResponse(
    @Json(name = "result") val result: String = "",
    @Json(name = "base_code") val baseCode: String = "",
    @Json(name = "time_last_update_unix") val timeLastUpdateUnix: Long = 0L,
    @Json(name = "rates") val rates: Map<String, Double> = emptyMap()
)

interface ExchangeRateApi {
    @GET("v6/latest/{base}")
    suspend fun getLatestRates(@Path("base") baseCurrency: String): ExchangeRateApiResponse
}

data class ExchangeRateFetchResult(
    val baseCurrency: String,
    val ratesScaled: Map<String, Long>,
    val timestampMillis: Long,
    val provider: String,
    val isLive: Boolean,
    val errorMessage: String? = null
)

class ExchangeRateClient {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val api: ExchangeRateApi = Retrofit.Builder()
        .baseUrl("https://open.er-api.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(ExchangeRateApi::class.java)

    suspend fun fetchRates(baseCurrency: String): ExchangeRateFetchResult = withContext(Dispatchers.IO) {
        try {
            val response = api.getLatestRates(baseCurrency.uppercase())
            if (response.result.equals("success", ignoreCase = true) && response.rates.isNotEmpty()) {
                val scaled = buildMap {
                    response.rates.forEach { (cur, rate) ->
                        if (rate.isFinite() && rate > 0.0) {
                            put(
                                cur,
                                BigDecimal.valueOf(rate)
                                    .multiply(BigDecimal(1_000_000L))
                                    .setScale(0, RoundingMode.HALF_UP)
                                    .toLong()
                                    .coerceAtLeast(1L)
                            )
                        }
                    }
                }
                val ts = if (response.timeLastUpdateUnix > 0L) {
                    response.timeLastUpdateUnix * 1000L
                } else {
                    System.currentTimeMillis()
                }
                ExchangeRateFetchResult(
                    baseCurrency = response.baseCode.ifBlank { baseCurrency },
                    ratesScaled = scaled,
                    timestampMillis = ts,
                    provider = "ExchangeRate-API (open.er-api.com)",
                    isLive = true
                )
            } else {
                ExchangeRateFetchResult(
                    baseCurrency = baseCurrency,
                    ratesScaled = emptyMap(),
                    timestampMillis = 0L,
                    provider = "Unavailable",
                    isLive = false,
                    errorMessage = "Exchange rate provider returned an empty response."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ExchangeRateFetchResult(
                baseCurrency = baseCurrency,
                ratesScaled = emptyMap(),
                timestampMillis = 0L,
                provider = "Offline / Unavailable",
                isLive = false,
                errorMessage = e.localizedMessage ?: "Unable to reach exchange-rate provider."
            )
        }
    }
}
