package com.epubtts.models

import java.io.Serializable

/**
 * Represents an EPUB book with its metadata and chapters
 */
data class Book(
    val title: String,
    val author: String,
    val coverImagePath: String? = null,
    val chapters: List<Chapter>,
    val filePath: String,
    val identifier: String = ""
) : Serializable

/**
 * Represents a chapter/section in the book
 */
data class Chapter(
    val title: String,
    val content: String,
    val index: Int,
    val sentences: List<Sentence> = emptyList()
) : Serializable

/**
 * Represents a sentence within a chapter
 */
data class Sentence(
    val text: String,
    val index: Int,
    val isDialogue: Boolean = false,
    val audioCachePath: String? = null
) : Serializable

/**
 * Playback state for the current book
 */
data class PlaybackState(
    val chapterIndex: Int = 0,
    val sentenceIndex: Int = 0,
    val position: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1.0f
) : Serializable
