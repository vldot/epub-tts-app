package com.epubtts.tts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Interface for TTS engine implementations
 */
interface TtsEngine {
    suspend fun initialize(modelPath: String): Result<Unit>
    suspend fun synthesize(text: String, outputPath: String): Result<File>
    fun release()
    fun isInitialized(): Boolean
}

/**
 * Configuration for TTS synthesis
 */
data class TtsConfig(
    val modelPath: String,
    val sampleRate: Int = 22050,
    val speed: Float = 1.0f,
    val lengthScale: Float = 1.0f,
    val noiseScale: Float = 0.667f
)

/**
 * Result of TTS synthesis
 */
sealed class TtsSynthesisResult {
    data class Success(val audioFile: File, val duration: Float) : TtsSynthesisResult()
    data class Error(val message: String, val exception: Throwable? = null) : TtsSynthesisResult()
}
