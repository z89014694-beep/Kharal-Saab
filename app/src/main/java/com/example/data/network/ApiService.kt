package com.example.data.network

import retrofit2.Response
import retrofit2.http.*

// Request model for conversion
data class ConvertRequest(
    val video_url: String,
    val speed_factor: Float,
    val mirror: Boolean,
    val color_grade: Boolean
) {
    // Helper to bypass Kotlin JVM String vs Python 'str' naming conflict if any
    // Wait! Let's declare standard parameters
}

// Rename fields to camelCase internally for Kotlin, match with JSON naming
data class ConversionResponse(
    val id: String,
    val status: String, // "queued" | "downloading" | "processing" | "completed" | "failed"
    val progress: Int,
    val title: String?,
    val duration: Int?,
    val thumbnail: String?,
    val download_url: String?,
    val error: String?
)

interface ApiService {
    @POST("convert")
    suspend fun convertVideo(@Body request: ConvertRequestData): Response<ConversionResponse>

    @GET("status/{job_id}")
    suspend fun getStatus(@Path("job_id") jobId: String): Response<ConversionResponse>

    @DELETE("cleanup/{job_id}")
    suspend fun cleanupJob(@Path("job_id") jobId: String): Response<Map<String, Any>>
}

// Structured request data
data class ConvertRequestData(
    val video_url: String,
    val speed_factor: Float,
    val mirror: Boolean,
    val color_grade: Boolean
)
