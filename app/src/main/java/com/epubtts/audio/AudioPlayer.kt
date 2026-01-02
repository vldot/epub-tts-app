package com.epubtts.audio

import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Manages audio playback using ExoPlayer
 */
class AudioPlayer(context: Context) {

    private val player: ExoPlayer = ExoPlayer.Builder(context).build()

    private val _playbackState = MutableStateFlow(PlayerState())
    val playbackState: StateFlow<PlayerState> = _playbackState.asStateFlow()

    private var currentPlaylist: List<File> = emptyList()
    private var currentIndex: Int = 0

    companion object {
        private const val TAG = "AudioPlayer"
    }

    init {
        setupPlayerListeners()
    }

    private fun setupPlayerListeners() {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                updatePlayerState()

                when (playbackState) {
                    Player.STATE_ENDED -> {
                        onTrackCompleted()
                    }
                    Player.STATE_READY -> {
                        Log.d(TAG, "Player ready")
                    }
                    Player.STATE_BUFFERING -> {
                        Log.d(TAG, "Buffering...")
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "Player error: ${error.message}", error)
                _playbackState.value = _playbackState.value.copy(
                    error = error.message
                )
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updatePlayerState()
            }
        })
    }

    /**
     * Load and play audio file
     */
    fun playAudio(file: File) {
        try {
            if (!file.exists()) {
                Log.e(TAG, "Audio file does not exist: ${file.absolutePath}")
                return
            }

            val mediaItem = MediaItem.fromUri(file.absolutePath)
            player.setMediaItem(mediaItem)
            player.prepare()
            player.play()

            updatePlayerState()
        } catch (e: Exception) {
            Log.e(TAG, "Error playing audio", e)
            _playbackState.value = _playbackState.value.copy(
                error = e.message
            )
        }
    }

    /**
     * Load playlist of audio files
     */
    fun loadPlaylist(files: List<File>, startIndex: Int = 0) {
        currentPlaylist = files
        currentIndex = startIndex.coerceIn(0, files.size - 1)

        if (files.isEmpty()) {
            Log.w(TAG, "Empty playlist")
            return
        }

        playAudio(files[currentIndex])
    }

    /**
     * Play next track in playlist
     */
    fun next() {
        if (currentPlaylist.isEmpty()) return

        currentIndex = (currentIndex + 1).coerceAtMost(currentPlaylist.size - 1)
        if (currentIndex < currentPlaylist.size) {
            playAudio(currentPlaylist[currentIndex])
        }
    }

    /**
     * Play previous track in playlist
     */
    fun previous() {
        if (currentPlaylist.isEmpty()) return

        currentIndex = (currentIndex - 1).coerceAtLeast(0)
        playAudio(currentPlaylist[currentIndex])
    }

    /**
     * Handle track completion
     */
    private fun onTrackCompleted() {
        if (currentIndex < currentPlaylist.size - 1) {
            next()
        } else {
            // Reached end of playlist
            _playbackState.value = _playbackState.value.copy(
                isPlaying = false,
                isCompleted = true
            )
        }
    }

    /**
     * Resume playback
     */
    fun play() {
        player.play()
        updatePlayerState()
    }

    /**
     * Pause playback
     */
    fun pause() {
        player.pause()
        updatePlayerState()
    }

    /**
     * Toggle play/pause
     */
    fun togglePlayPause() {
        if (player.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    /**
     * Seek to position in milliseconds
     */
    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        updatePlayerState()
    }

    /**
     * Set playback speed
     */
    fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        updatePlayerState()
    }

    /**
     * Stop playback and release resources
     */
    fun stop() {
        player.stop()
        player.clearMediaItems()
        updatePlayerState()
    }

    /**
     * Release player resources
     */
    fun release() {
        player.release()
    }

    /**
     * Get current position in milliseconds
     */
    fun getCurrentPosition(): Long = player.currentPosition

    /**
     * Get total duration in milliseconds
     */
    fun getDuration(): Long = player.duration

    /**
     * Check if playing
     */
    fun isPlaying(): Boolean = player.isPlaying

    /**
     * Update player state
     */
    private fun updatePlayerState() {
        _playbackState.value = PlayerState(
            isPlaying = player.isPlaying,
            currentPosition = player.currentPosition,
            duration = if (player.duration > 0) player.duration else 0L,
            playbackSpeed = player.playbackParameters.speed,
            currentTrackIndex = currentIndex,
            totalTracks = currentPlaylist.size,
            isCompleted = false,
            error = null
        )
    }
}

/**
 * Represents the current state of the audio player
 */
data class PlayerState(
    val isPlaying: Boolean = false,
    val currentPosition: Long = 0L,
    val duration: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val currentTrackIndex: Int = 0,
    val totalTracks: Int = 0,
    val isCompleted: Boolean = false,
    val error: String? = null
)
