package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.data.database.ConversionDao
import com.example.data.database.ConversionJob
import com.example.data.network.ApiService
import com.example.data.network.ConvertRequestData
import com.example.data.network.ConversionResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

class VideoRepository(
    private val context: Context,
    private val conversionDao: ConversionDao
) {
    private val TAG = "VideoRepository"

    // Expose all conversion history
    val conversionHistory: Flow<List<ConversionJob>> = conversionDao.getAllJobs()

    // Helper to generate dynamic Retrofit instances based on user's custom server URL
    fun getApiService(baseUrl: String): ApiService {
        val sanitizedUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.MINUTES) // High timeout for video conversions
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(sanitizedUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }

    // Local data changes
    suspend fun insertJob(job: ConversionJob): Long = withContext(Dispatchers.IO) {
        conversionDao.insertJob(job)
    }

    suspend fun deleteJob(job: ConversionJob) = withContext(Dispatchers.IO) {
        // Attempt to delete physical file if path exists
        job.localVideoPath?.let { path ->
            try {
                val file = File(path)
                if (file.exists()) file.delete()
            } catch (e: Exception) {
                Log.e(TAG, "Failed deleting local file: ${e.message}")
            }
        }
        conversionDao.deleteJob(job)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        conversionDao.clearAll()
    }

    /**
     * Downloads a file from the server API endpoint and saves it as a temporary file,
     * reporting exact progress, then stores it in the Android public Movies gallery.
     */
    fun downloadProcessedVideo(
        downloadUrlString: String,
        jobId: String,
        title: String,
        onProgressUpdate: (Int) -> Unit
    ) = flow {
        emit(DownloadState.Started)
        
        try {
            val url = if (downloadUrlString.startsWith("http")) {
                downloadUrlString
            } else {
                // Prepend or format relative downloads if needed
                downloadUrlString
            }

            Log.i(TAG, "Downloading processed video from: $url")
            val client = OkHttpClient.Builder()
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.MINUTES)
                .build()

            val request = Request.Builder().url(url).build()
            val response = withContext(Dispatchers.IO) { client.newCall(request).execute() }

            if (!response.isSuccessful) {
                emit(DownloadState.Failed("Server returned error key ${response.code}"))
                return@flow
            }

            val body = response.body
            if (body == null) {
                emit(DownloadState.Failed("Empty response video stream body from server"))
                return@flow
            }

            val cacheFile = File(context.cacheDir, "temp_shorts_${jobId}.mp4")
            if (cacheFile.exists()) cacheFile.delete()

            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            val buffer = ByteArray(8192)

            body.byteStream().use { inputStream ->
                FileOutputStream(cacheFile).use { outputStream ->
                    while (true) {
                        val read = inputStream.read(buffer)
                        if (read == -1) break
                        
                        outputStream.write(buffer, 0, read)
                        downloadedBytes += read
                        
                        if (totalBytes > 0) {
                            val progress = ((downloadedBytes * 100) / totalBytes).toInt()
                            onProgressUpdate(progress)
                        }
                    }
                }
            }

            Log.i(TAG, "Completed writing to cache. Proceeding to system MediaStore registration.")
            
            // Insert cacheFile into native Android Gallery/Album
            val galleryUri = saveVideoToGallery(context, cacheFile, title)
            if (galleryUri != null) {
                emit(DownloadState.Success(galleryUri, cacheFile.absolutePath))
            } else {
                emit(DownloadState.Failed("Save to Photos Album failed - Gallery registration error"))
            }

        } catch (e: Exception) {
            Log.e(TAG, "Error during media streaming download", e)
            emit(DownloadState.Failed(e.localizedMessage ?: "Unknown network streaming failure"))
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Saves file directly into device MediaStore Movies/AI_Shorts album
     */
    private suspend fun saveVideoToGallery(context: Context, videoFile: File, title: String): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val safeTitle = title.replace("[^a-zA-Z0-9]".toRegex(), "_")
        val timestamp = System.currentTimeMillis()
        val displayName = "AI_Shorts_${safeTitle}_$timestamp.mp4"

        val contentValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AI_Shorts")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, contentValues)
        if (itemUri != null) {
            try {
                resolver.openOutputStream(itemUri).use { outStream ->
                    if (outStream == null) throw Exception("Could not open media resolve target stream")
                    FileInputStream(videoFile).use { inStream ->
                        inStream.copyTo(outStream)
                    }
                }
                
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(itemUri, contentValues, null, null)
                }
                Log.i("VideoRepository", "Successfully registered video in system photo gallery! Uri: $itemUri")
                itemUri
            } catch (e: Exception) {
                Log.e("VideoRepository", "Exception writing to Mediaroll: ${e.message}")
                resolver.delete(itemUri, null, null)
                null
            }
        } else {
            null
        }
    }


    /**
     * SIMULATED REELS CONVERTER DEMO CORE pipeline.
     * This registers progress across all phases (Analyzing -> Downloading -> Cropping 9:16 -> Mirroring -> Rendering -> Complete)
     * and downloads a beautiful, real sample MP4 file onto the user's phone.
     */
    fun runDemoSimulation(
        videoUrl: String,
        speedFactor: Float,
        mirror: Boolean,
        filterName: String,
        onProgressUpdate: (Int, String) -> Unit
    ) = flow {
        emit(DownloadState.Started)

        try {
            // Phase 1: Analyzing Link
            onProgressUpdate(5, "Analyzing pasted link parameters...")
            delay(1200)

            // Phase 2: Simulating Client Connection & Download
            onProgressUpdate(20, "Downloading RAW video payload from target link (Client Engine)...")
            delay(1500)

            // Phase 3: AI Aspect Ratio Crop 9:16
            onProgressUpdate(45, "Performing vertical center-crop projection (9:16 AR Transformation)...")
            delay(1500)

            // Phase 4: Algorithmic Mirroring & Custom Pitch speed shift
            onProgressUpdate(65, "Applying horizontal flipping & $speedFactor x audio-pitch shifting...")
            delay(1200)

            // Phase 5: Cinematic Color Grading Filter
            onProgressUpdate(80, "Executing '$filterName' filter lookup... Applying anti-copyright rendering engine")
            delay(1500)

            // Phase 6: Save to Native Gallery
            onProgressUpdate(90, "Finalizing copyright-free compilation and saving to DCIM/Gallery...")
            
            // To make Demo mode fully testable, let's download a real public sample mp4 clip
            val sampleVideoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
            
            val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).build()
            val request = Request.Builder().url(sampleVideoUrl).build()
            val response = withContext(Dispatchers.IO) { client.newCall(request).execute() }

            if (!response.isSuccessful) {
                throw Exception("Could not pull demonstration video from web server cluster")
            }

            val body = response.body ?: throw Exception("Empty public media block retrieved")
            val cacheFile = File(context.cacheDir, "demo_shorts_processed.mp4")
            if (cacheFile.exists()) cacheFile.delete()

            body.byteStream().use { inputStream ->
                FileOutputStream(cacheFile).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }

            val mediaTitle = "AI_Shorts_Demo_" + System.currentTimeMillis()
            val galleryUri = saveVideoToGallery(context, cacheFile, mediaTitle)

            if (galleryUri != null) {
                onProgressUpdate(100, "Success! Video saved directly to Gallery!")
                emit(DownloadState.Success(galleryUri, cacheFile.absolutePath))
            } else {
                emit(DownloadState.Failed("Simulated Media Roll registration failed"))
            }

        } catch (e: Exception) {
            Log.e(TAG, "Demo mode triggered failure", e)
            emit(DownloadState.Failed("Pipeline: ${e.message}"))
        }
    }.flowOn(Dispatchers.IO)
}

sealed class DownloadState {
    object Started : DownloadState()
    data class Success(val uri: Uri, val localPath: String) : DownloadState()
    data class Failed(val error: String) : DownloadState()
}
