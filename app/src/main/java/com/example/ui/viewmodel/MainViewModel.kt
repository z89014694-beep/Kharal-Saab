package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.database.ConversionJob
import com.example.data.repository.DownloadState
import com.example.data.repository.VideoRepository
import com.example.data.network.ConvertRequestData
import com.example.data.network.ConversionResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.internal.format

enum class ProcessingMode {
    DEMO_MODE,   // 100% Client-side sandbox with a real test download
    SERVER_MODE   // Speak directly to client's Render or HF fastapi backend host
}

enum class ConversionStatus {
    IDLE,
    RUNNING,      // Performing processing
    COMPLETED,    // Finished and registered in Gallery
    FAILED
}

data class ConversionUiState(
    val status: ConversionStatus = ConversionStatus.IDLE,
    val progress: Int = 0,
    val message: String = "",
    val activeTitle: String = "",
    val activeThumbnail: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "MainViewModel"

    // Instantiate Room DB on-demand safely
    private val db = androidx.room.Room.databaseBuilder(
        application.applicationContext,
        AppDatabase::class.java,
        "ai_shorts_converter_db"
    ).build()

    private val repository = VideoRepository(application.applicationContext, db.conversionDao())

    // UI Configuration Inputs
    val inputUrl = MutableStateFlow("")
    val speedFactor = MutableStateFlow(1.02f)
    val mirrorVideo = MutableStateFlow(true)
    val selectedFilter = MutableStateFlow("Vibrant Pop") // "None", "Vibrant Pop", "Cinematic Warm", "Cosmic Contrast"
    val targetAspectRatio = MutableStateFlow("9:16") // "9:16", "1:1"
    
    // Server Configuration
    val processingMode = MutableStateFlow(ProcessingMode.DEMO_MODE)
    val serverUrl = MutableStateFlow("https://ai-shorts-api.onrender.com")

    // Active Processing UI State
    private val _uiState = MutableStateFlow(ConversionUiState())
    val uiState: StateFlow<ConversionUiState> = _uiState.asStateFlow()

    // History Flow
    private val _history = MutableStateFlow<List<ConversionJob>>(emptyList())
    val history: StateFlow<List<ConversionJob>> = _history.asStateFlow()

    private var activeProcessingJob: Job? = null

    init {
        // Collect DB History Flow automatically
        viewModelScope.launch {
            repository.conversionHistory.collect { list ->
                _history.value = list
            }
        }
    }

    fun setProcessingMode(mode: ProcessingMode) {
        processingMode.value = mode
    }

    fun clearInput() {
        inputUrl.value = ""
    }

    fun resetState() {
        activeProcessingJob?.cancel()
        _uiState.value = ConversionUiState()
    }

    fun startConversion() {
        val url = inputUrl.value.trim()
        if (url.isEmpty()) {
            _uiState.value = ConversionUiState(
                status = ConversionStatus.FAILED,
                message = "Please enter or paste a valid video URL first!"
            )
            return
        }

        activeProcessingJob?.cancel()
        activeProcessingJob = viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = ConversionUiState(
                status = ConversionStatus.RUNNING,
                progress = 0,
                message = "Initializing AI pipeline...",
                activeTitle = "Shorts Conversion"
            )

            if (processingMode.value == ProcessingMode.DEMO_MODE) {
                runDemoWorkflow(url)
            } else {
                runServerWorkflow(url)
            }
        }
    }

    private suspend fun runDemoWorkflow(url: String) {
        repository.runDemoSimulation(
            videoUrl = url,
            speedFactor = speedFactor.value,
            mirror = mirrorVideo.value,
            filterName = selectedFilter.value
        ) { progress, message ->
            _uiState.update { currentState ->
                currentState.copy(
                    progress = progress,
                    message = message
                )
            }
        }.collect { state ->
            when (state) {
                is DownloadState.Success -> {
                    val savedJob = ConversionJob(
                        videoUrl = url,
                        title = "Demo: Copyright-Free Shorts",
                        duration = "0:30 (MOCK)",
                        thumbnailUrl = "https://images.unsplash.com/photo-1611162617213-7d7a39e9b1d7?q=80&w=300",
                        localVideoPath = state.localPath,
                        speedFactor = speedFactor.value,
                        mirror = mirrorVideo.value,
                        filterName = selectedFilter.value
                    )
                    repository.insertJob(savedJob)
                    _uiState.update { it.copy(status = ConversionStatus.COMPLETED, progress = 100, message = "Saved directly to Photos/Gallery!") }
                }
                is DownloadState.Failed -> {
                    _uiState.update { it.copy(status = ConversionStatus.FAILED, message = state.error) }
                }
                else -> {}
            }
        }
    }

    private suspend fun runServerWorkflow(url: String) {
        try {
            val api = repository.getApiService(serverUrl.value)
            
            // Step 1: Submit Server Conversion Task
            _uiState.update { it.copy(message = "Submitting conversion task to server...", progress = 5) }
            val request = ConvertRequestData(
                video_url = url,
                speed_factor = speedFactor.value,
                mirror = mirrorVideo.value,
                color_grade = selectedFilter.value != "None"
            )

            val submitResponse = api.convertVideo(request)
            if (!submitResponse.isSuccessful) {
                val errorMsg = submitResponse.errorBody()?.string() ?: "Unknown API response error"
                _uiState.update { it.copy(status = ConversionStatus.FAILED, message = "API request failed: $errorMsg") }
                return
            }

            val jobInfo = submitResponse.body()
            if (jobInfo == null) {
                _uiState.update { it.copy(status = ConversionStatus.FAILED, message = "Server returned an empty task descriptor.") }
                return
            }

            val jobId = jobInfo.id
            _uiState.update { 
                it.copy(
                    activeTitle = jobInfo.title ?: "Shorts_${jobId.take(6)}",
                    activeThumbnail = jobInfo.thumbnail ?: "",
                    progress = 10,
                    message = "Task queued on server. Waiting to download..."
                ) 
            }

            // Step 2: Poll status endpoint for progress updates
            var attempts = 0
            var completedDetails: ConversionResponse? = null
            
            while (attempts < 150) { // Max 150 increments, i.e., 5 minutes safety timeout
                delay(2000)
                attempts++

                val statusResponse = api.getStatus(jobId)
                if (statusResponse.isSuccessful) {
                    val currentJob = statusResponse.body()
                    if (currentJob != null) {
                        _uiState.update { 
                            it.copy(
                                activeTitle = currentJob.title ?: it.activeTitle,
                                activeThumbnail = currentJob.thumbnail ?: it.activeThumbnail,
                                progress = maxOf(10, minOf(90, currentJob.progress)), // Limit server progress view to 90% until download is completed
                                message = "Server Status: ${currentJob.status.uppercase()} (${currentJob.progress}%)"
                            ) 
                        }

                        if (currentJob.status == "completed") {
                            completedDetails = currentJob
                            break
                        } else if (currentJob.status == "failed") {
                            _uiState.update { it.copy(status = ConversionStatus.FAILED, message = "Render Failure: ${currentJob.error ?: "Processing Error"}") }
                            return
                        }
                    }
                } else {
                    Log.w(TAG, "Poller missed code ${statusResponse.code()} - Retrying...")
                }
            }

            if (completedDetails == null) {
                _uiState.update { it.copy(status = ConversionStatus.FAILED, message = "Server timed out processing the video.") }
                return
            }

            // Step 3: Server complete, download final stream over HTTP chunked streaming
            _uiState.update { it.copy(message = "Processing complete! Downloading vertical file payload...", progress = 92) }
            
            val absoluteDownloadUrl = if (completedDetails.download_url?.startsWith("http") == true) {
                completedDetails.download_url
            } else {
                "${serverUrl.value.trimEnd('/')}${completedDetails.download_url}"
            }

            repository.downloadProcessedVideo(
                downloadUrlString = absoluteDownloadUrl,
                jobId = jobId,
                title = completedDetails.title ?: "Shorts_${jobId.take(6)}"
            ) { progressVal ->
                _uiState.update { it.copy(progress = progressVal, message = "Streaming into Gallery: $progressVal%") }
            }.collect { downloadState ->
                when (downloadState) {
                    is DownloadState.Success -> {
                        // Register into History DB
                        val dbRecord = ConversionJob(
                            videoUrl = url,
                            title = completedDetails.title ?: "Shorts File",
                            duration = completedDetails.duration?.let { formatDuration(it) } ?: "N/A",
                            thumbnailUrl = completedDetails.thumbnail ?: "",
                            localVideoPath = downloadState.localPath,
                            speedFactor = speedFactor.value,
                            mirror = mirrorVideo.value,
                            filterName = selectedFilter.value
                        )
                        repository.insertJob(dbRecord)

                        // Trigger Async Server Cleanup to conserve Render/HF storage in background
                        try { api.cleanupJob(jobId) } catch (e: Exception) { Log.w(TAG, "Cleanup fail") }

                        _uiState.update { 
                            it.copy(
                                status = ConversionStatus.COMPLETED,
                                progress = 100,
                                message = "Successfully saved video to Android standard Movies folder!"
                            ) 
                        }
                    }
                    is DownloadState.Failed -> {
                        _uiState.update { it.copy(status = ConversionStatus.FAILED, message = "Download error: ${downloadState.error}") }
                    }
                    else -> {}
                }
            }

        } catch (e: Exception) {
            Log.e(TAG, "Server pipeline conversion failure", e)
            _uiState.update { it.copy(status = ConversionStatus.FAILED, message = "Network Error: ${e.localizedMessage ?: "Check server URL connectivity"}") }
        }
    }

    fun deleteConversion(job: ConversionJob) {
        viewModelScope.launch {
            repository.deleteJob(job)
        }
    }

    fun clearAllConversions() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    private fun formatDuration(sec: Int): String {
        val minutes = sec / 60
        val seconds = sec % 60
        return "%d:%02d".format(minutes, seconds)
    }

    override fun onCleared() {
        super.onCleared()
        // Safely dispose DB
        db.close()
    }
}
