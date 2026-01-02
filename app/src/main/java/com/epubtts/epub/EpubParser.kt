package com.epubtts.epub

import android.content.Context
import android.net.Uri
import com.epubtts.models.Book
import com.epubtts.models.Chapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.siegmann.epublib.domain.Resource
import nl.siegmann.epublib.epub.EpubReader
import org.jsoup.Jsoup
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Parser for EPUB files - extracts metadata and content
 */
class EpubParser(private val context: Context) {

    /**
     * Parse an EPUB file from a URI
     */
    suspend fun parseEpub(uri: Uri): Result<Book> = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception("Cannot open file"))

            val book = parseEpubFromStream(inputStream, uri.toString())
            inputStream.close()

            Result.success(book)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Parse EPUB from an input stream
     */
    private fun parseEpubFromStream(inputStream: InputStream, filePath: String): Book {
        val reader = EpubReader()
        val epubBook = reader.readEpub(inputStream)

        // Extract metadata
        val title = epubBook.metadata.firstTitle ?: "Unknown Title"
        val author = epubBook.metadata.authors.firstOrNull()?.toString() ?: "Unknown Author"
        val identifier = epubBook.metadata.identifiers.firstOrNull()?.value ?: ""

        // Extract cover image if available
        val coverImagePath = extractCoverImage(epubBook.coverImage)

        // Extract chapters from spine
        val chapters = mutableListOf<Chapter>()
        val spine = epubBook.spine

        spine.spineReferences.forEachIndexed { index, spineRef ->
            val resource = spineRef.resource
            if (resource != null) {
                val chapterTitle = extractChapterTitle(resource, index)
                val chapterContent = extractTextFromResource(resource)

                if (chapterContent.isNotBlank()) {
                    chapters.add(
                        Chapter(
                            title = chapterTitle,
                            content = chapterContent,
                            index = index
                        )
                    )
                }
            }
        }

        return Book(
            title = title,
            author = author,
            coverImagePath = coverImagePath,
            chapters = chapters,
            filePath = filePath,
            identifier = identifier
        )
    }

    /**
     * Extract cover image and save to internal storage
     */
    private fun extractCoverImage(coverImage: Resource?): String? {
        if (coverImage == null) return null

        try {
            val imagesDir = File(context.filesDir, "covers")
            if (!imagesDir.exists()) {
                imagesDir.mkdirs()
            }

            val imageFile = File(imagesDir, "cover_${System.currentTimeMillis()}.jpg")
            FileOutputStream(imageFile).use { output ->
                output.write(coverImage.data)
            }

            return imageFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    /**
     * Extract chapter title from resource
     */
    private fun extractChapterTitle(resource: Resource, index: Int): String {
        return try {
            val doc = Jsoup.parse(String(resource.data, Charsets.UTF_8))
            // Try to find h1, h2, or title tags
            val title = doc.select("h1, h2, h3, title").firstOrNull()?.text()
            title?.takeIf { it.isNotBlank() } ?: "Chapter ${index + 1}"
        } catch (e: Exception) {
            "Chapter ${index + 1}"
        }
    }

    /**
     * Extract plain text from HTML resource
     */
    private fun extractTextFromResource(resource: Resource): String {
        return try {
            val html = String(resource.data, Charsets.UTF_8)
            val doc = Jsoup.parse(html)

            // Remove script and style elements
            doc.select("script, style, nav, header, footer").remove()

            // Get text and clean it up
            val text = doc.body().text()

            // Normalize whitespace
            text.replace(Regex("\\s+"), " ")
                .trim()
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * Extract sentences from chapter content for TTS processing
     */
    fun extractSentences(chapterContent: String): List<String> {
        // Simple sentence splitting - can be enhanced with better NLP
        val sentences = mutableListOf<String>()

        // Split on sentence boundaries
        val sentenceRegex = Regex("""([.!?]+)\s+""")
        val parts = chapterContent.split(sentenceRegex)

        var currentSentence = StringBuilder()
        for (part in parts) {
            currentSentence.append(part)

            if (part.matches(Regex("""[.!?]+"""))) {
                val sentence = currentSentence.toString().trim()
                if (sentence.isNotBlank() && sentence.length > 3) {
                    sentences.add(sentence)
                }
                currentSentence = StringBuilder()
            } else if (currentSentence.length > 500) {
                // Split long paragraphs at commas or semicolons
                val sentence = currentSentence.toString().trim()
                if (sentence.isNotBlank()) {
                    sentences.add(sentence)
                }
                currentSentence = StringBuilder()
            }
        }

        // Add any remaining text
        val finalSentence = currentSentence.toString().trim()
        if (finalSentence.isNotBlank()) {
            sentences.add(finalSentence)
        }

        return sentences
    }

    /**
     * Detect if a sentence is likely dialogue
     */
    fun isDialogue(sentence: String): Boolean {
        val trimmed = sentence.trim()
        return (trimmed.startsWith("\"") && trimmed.contains("\"", startIndex = 1)) ||
                (trimmed.startsWith("'") && trimmed.contains("'", startIndex = 1)) ||
                trimmed.contains("said") ||
                trimmed.contains("asked") ||
                trimmed.contains("replied")
    }
}
