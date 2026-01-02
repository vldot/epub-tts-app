package com.epubtts.audio

import android.content.Context
import android.util.Log
import java.io.File
import java.security.MessageDigest

/**
 * Manages audio file caching to avoid regenerating TTS audio
 */
class AudioCache(private val context: Context) {

    private val cacheDir: File by lazy {
        File(context.cacheDir, "tts_audio").apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    companion object {
        private const val TAG = "AudioCache"
        private const val MAX_CACHE_SIZE_MB = 500L
        private const val CACHE_FILE_EXTENSION = ".wav"
    }

    /**
     * Get cache file path for a text segment
     */
    fun getCacheFilePath(text: String, bookId: String, chapterIndex: Int, sentenceIndex: Int): String {
        val hash = generateHash(text)
        val fileName = "${bookId}_${chapterIndex}_${sentenceIndex}_$hash$CACHE_FILE_EXTENSION"
        return File(cacheDir, fileName).absolutePath
    }

    /**
     * Check if audio is cached for given text
     */
    fun isCached(text: String, bookId: String, chapterIndex: Int, sentenceIndex: Int): Boolean {
        val filePath = getCacheFilePath(text, bookId, chapterIndex, sentenceIndex)
        val file = File(filePath)
        return file.exists() && file.length() > 0
    }

    /**
     * Get cached audio file
     */
    fun getCachedFile(text: String, bookId: String, chapterIndex: Int, sentenceIndex: Int): File? {
        if (!isCached(text, bookId, chapterIndex, sentenceIndex)) {
            return null
        }
        return File(getCacheFilePath(text, bookId, chapterIndex, sentenceIndex))
    }

    /**
     * Clear cache for a specific book
     */
    fun clearBookCache(bookId: String) {
        try {
            cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("${bookId}_")) {
                    file.delete()
                    Log.d(TAG, "Deleted cache file: ${file.name}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing book cache", e)
        }
    }

    /**
     * Clear all cached audio
     */
    fun clearAllCache() {
        try {
            cacheDir.listFiles()?.forEach { it.delete() }
            Log.d(TAG, "Cleared all cache")
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing all cache", e)
        }
    }

    /**
     * Get total cache size in MB
     */
    fun getCacheSizeMB(): Long {
        var size = 0L
        try {
            cacheDir.listFiles()?.forEach { file ->
                size += file.length()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating cache size", e)
        }
        return size / (1024 * 1024)
    }

    /**
     * Cleanup old cache files if size exceeds limit
     */
    fun cleanupIfNeeded() {
        try {
            if (getCacheSizeMB() > MAX_CACHE_SIZE_MB) {
                Log.d(TAG, "Cache size exceeds limit, cleaning up...")

                // Get all cache files sorted by last modified
                val files = cacheDir.listFiles()?.sortedBy { it.lastModified() } ?: return

                var currentSize = files.sumOf { it.length() }
                val targetSize = (MAX_CACHE_SIZE_MB * 0.8 * 1024 * 1024).toLong()

                // Delete oldest files until we're under 80% of max size
                for (file in files) {
                    if (currentSize <= targetSize) break

                    currentSize -= file.length()
                    file.delete()
                    Log.d(TAG, "Deleted old cache file: ${file.name}")
                }

                Log.d(TAG, "Cache cleanup complete. New size: ${getCacheSizeMB()}MB")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during cache cleanup", e)
        }
    }

    /**
     * Generate hash for text content
     */
    private fun generateHash(text: String): String {
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(text.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }
}
