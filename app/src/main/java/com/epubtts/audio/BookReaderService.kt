package com.epubtts.audio

import android.content.Context
import android.util.Log
import com.epubtts.epub.EpubParser
import com.epubtts.models.Book
import com.epubtts.models.Chapter
import com.epubtts.models.PlaybackState
import com.epubtts.models.Sentence
import com.epubtts.tts.SherpaOnnxTtsEngine
import com.epubtts.tts.TtsEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Main service that coordinates book reading, TTS generation, and audio playback
 */
class BookReaderService(private val context: Context) {

    private val ttsEngine: TtsEngine = SherpaOnnxTtsEngine(context)
    private val audioPlayer: AudioPlayer = AudioPlayer(context)
    private val audioCache: AudioCache = AudioCache(context)
    private val epubParser: EpubParser = EpubParser(context)

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _readerState = MutableStateFlow(ReaderState())
    val readerState: StateFlow<ReaderState> = _readerState.asStateFlow()

    private var currentBook: Book? = null
    private var processedChapters: MutableMap<Int, List<Sentence>> = mutableMapOf()

    companion object {
        private const val TAG = "BookReaderService"
    }

    /**
     * Initialize TTS engine with model
     */
    suspend fun initializeTts(modelPath: String): Result<Unit> {
        return withContext(Dispatchers.IO) {
            val result = ttsEngine.initialize(modelPath)
            if (result.isSuccess) {
                _readerState.value = _readerState.value.copy(isTtsReady = true)
            }
            result
        }
    }

    /**
     * Load and process a chapter for reading
     */
    suspend fun loadChapter(book: Book, chapterIndex: Int): Result<Chapter> {
        return withContext(Dispatchers.IO) {
            try {
                currentBook = book

                if (chapterIndex !in book.chapters.indices) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Invalid chapter index")
                    )
                }

                val chapter = book.chapters[chapterIndex]

                // Check if chapter is already processed
                if (!processedChapters.containsKey(chapterIndex)) {
                    // Extract sentences from chapter
                    val sentences = processChapter(chapter, book.identifier, chapterIndex)
                    processedChapters[chapterIndex] = sentences

                    val updatedChapter = chapter.copy(sentences = sentences)
                    Result.success(updatedChapter)
                } else {
                    val updatedChapter = chapter.copy(
                        sentences = processedChapters[chapterIndex] ?: emptyList()
                    )
                    Result.success(updatedChapter)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading chapter", e)
                Result.failure(e)
            }
        }
    }

    /**
     * Process chapter into sentences
     */
    private fun processChapter(chapter: Chapter, bookId: String, chapterIndex: Int): List<Sentence> {
        val sentenceTexts = epubParser.extractSentences(chapter.content)

        return sentenceTexts.mapIndexed { index, text ->
            val isDialogue = epubParser.isDialogue(text)
            val cachePath = audioCache.getCacheFilePath(text, bookId, chapterIndex, index)

            Sentence(
                text = text,
                index = index,
                isDialogue = isDialogue,
                audioCachePath = cachePath
            )
        }
    }

    /**
     * Generate audio for a chapter (or use cached)
     */
    suspend fun generateChapterAudio(
        book: Book,
        chapterIndex: Int,
        forceRegenerate: Boolean = false
    ): Result<List<File>> {
        return withContext(Dispatchers.IO) {
            try {
                if (!ttsEngine.isInitialized()) {
                    return@withContext Result.failure(
                        IllegalStateException("TTS engine not initialized")
                    )
                }

                val chapter = book.chapters[chapterIndex]
                val sentences = processedChapters[chapterIndex]
                    ?: processChapter(chapter, book.identifier, chapterIndex)

                _readerState.value = _readerState.value.copy(
                    isGenerating = true,
                    generationProgress = 0f
                )

                val audioFiles = mutableListOf<File>()
                val totalSentences = sentences.size

                sentences.forEachIndexed { index, sentence ->
                    // Check cache first
                    val cachedFile = if (!forceRegenerate) {
                        audioCache.getCachedFile(
                            sentence.text,
                            book.identifier,
                            chapterIndex,
                            index
                        )
                    } else null

                    val audioFile = if (cachedFile != null && cachedFile.exists()) {
                        Log.d(TAG, "Using cached audio for sentence $index")
                        cachedFile
                    } else {
                        // Generate new audio
                        Log.d(TAG, "Generating audio for sentence $index")
                        val result = ttsEngine.synthesize(
                            text = sentence.text,
                            outputPath = sentence.audioCachePath ?: ""
                        )

                        if (result.isSuccess) {
                            result.getOrThrow()
                        } else {
                            Log.e(TAG, "Failed to generate audio: ${result.exceptionOrNull()}")
                            null
                        }
                    }

                    if (audioFile != null) {
                        audioFiles.add(audioFile)
                    }

                    // Update progress
                    val progress = (index + 1).toFloat() / totalSentences
                    _readerState.value = _readerState.value.copy(
                        generationProgress = progress
                    )
                }

                _readerState.value = _readerState.value.copy(
                    isGenerating = false,
                    generationProgress = 1f
                )

                // Cleanup cache if needed
                audioCache.cleanupIfNeeded()

                Result.success(audioFiles)

            } catch (e: Exception) {
                Log.e(TAG, "Error generating chapter audio", e)
                _readerState.value = _readerState.value.copy(
                    isGenerating = false,
                    error = e.message
                )
                Result.failure(e)
            }
        }
    }

    /**
     * Start reading a chapter
     */
    suspend fun startReading(book: Book, chapterIndex: Int = 0) {
        serviceScope.launch {
            try {
                _readerState.value = _readerState.value.copy(
                    currentBook = book,
                    currentChapterIndex = chapterIndex,
                    isLoading = true
                )

                // Load chapter
                val chapterResult = loadChapter(book, chapterIndex)
                if (chapterResult.isFailure) {
                    _readerState.value = _readerState.value.copy(
                        isLoading = false,
                        error = "Failed to load chapter"
                    )
                    return@launch
                }

                // Generate audio
                val audioResult = generateChapterAudio(book, chapterIndex)
                if (audioResult.isFailure) {
                    _readerState.value = _readerState.value.copy(
                        isLoading = false,
                        error = "Failed to generate audio"
                    )
                    return@launch
                }

                val audioFiles = audioResult.getOrNull() ?: emptyList()

                // Start playback
                audioPlayer.loadPlaylist(audioFiles)

                _readerState.value = _readerState.value.copy(
                    isLoading = false,
                    isReading = true
                )

            } catch (e: Exception) {
                Log.e(TAG, "Error starting reading", e)
                _readerState.value = _readerState.value.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }

    /**
     * Pause reading
     */
    fun pause() {
        audioPlayer.pause()
        _readerState.value = _readerState.value.copy(isReading = false)
    }

    /**
     * Resume reading
     */
    fun resume() {
        audioPlayer.play()
        _readerState.value = _readerState.value.copy(isReading = true)
    }

    /**
     * Stop reading
     */
    fun stop() {
        audioPlayer.stop()
        _readerState.value = _readerState.value.copy(
            isReading = false,
            currentChapterIndex = 0
        )
    }

    /**
     * Set playback speed
     */
    fun setSpeed(speed: Float) {
        audioPlayer.setSpeed(speed)
    }

    /**
     * Clear cache for current book
     */
    fun clearCurrentBookCache() {
        currentBook?.let { book ->
            audioCache.clearBookCache(book.identifier)
            processedChapters.clear()
        }
    }

    /**
     * Get cache size
     */
    fun getCacheSizeMB(): Long = audioCache.getCacheSizeMB()

    /**
     * Release resources
     */
    fun release() {
        serviceScope.cancel()
        audioPlayer.release()
        ttsEngine.release()
    }
}

/**
 * Represents the state of the book reader
 */
data class ReaderState(
    val currentBook: Book? = null,
    val currentChapterIndex: Int = 0,
    val isLoading: Boolean = false,
    val isReading: Boolean = false,
    val isTtsReady: Boolean = false,
    val isGenerating: Boolean = false,
    val generationProgress: Float = 0f,
    val error: String? = null
)
