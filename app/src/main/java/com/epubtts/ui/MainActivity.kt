package com.epubtts.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.epubtts.R
import com.epubtts.audio.BookReaderService
import com.epubtts.databinding.ActivityMainBinding
import com.epubtts.epub.EpubParser
import com.epubtts.models.Book
import kotlinx.coroutines.launch
import java.io.File

/**
 * Main activity for the EPUB TTS Reader app
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var readerService: BookReaderService
    private lateinit var epubParser: EpubParser
    private lateinit var chapterAdapter: ChapterAdapter

    private var currentBook: Book? = null

    companion object {
        private const val TAG = "MainActivity"
        private const val PREF_NAME = "EpubTtsPrefs"
        private const val KEY_MODEL_PATH = "model_path"
    }

    // File picker launcher
    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { loadEpubFile(it) }
    }

    // Permission launcher
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            openFilePicker()
        } else {
            Toast.makeText(
                this,
                R.string.error_permission_denied,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        initializeServices()
        setupUI()
        setupChapterList()
        checkAndInitializeTts()

        // Handle intent if app was opened with an EPUB file
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent?.let { handleIntent(it) }
    }

    private fun handleIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                loadEpubFile(uri)
            }
        }
    }

    private fun initializeServices() {
        readerService = BookReaderService(this)
        epubParser = EpubParser(this)
    }

    private fun setupUI() {
        // Select book button
        binding.btnSelectBook.setOnClickListener {
            checkPermissionAndOpenFile()
        }

        // Playback controls
        binding.btnPlayPause.setOnClickListener {
            togglePlayPause()
        }

        binding.btnNext.setOnClickListener {
            // Navigate to next chapter
            currentBook?.let { book ->
                val nextIndex = (getCurrentChapterIndex() + 1)
                    .coerceAtMost(book.chapters.size - 1)
                playChapter(nextIndex)
            }
        }

        binding.btnPrevious.setOnClickListener {
            // Navigate to previous chapter
            val prevIndex = (getCurrentChapterIndex() - 1).coerceAtLeast(0)
            playChapter(prevIndex)
        }

        // Speed control
        binding.sliderSpeed.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                readerService.setSpeed(value)
                binding.tvSpeed.text = String.format("%.1fx", value)
            }
        }

        // Progress slider (TODO: Implement seeking)
        binding.sliderProgress.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                // Implement seeking if needed
            }
        }
    }

    private fun setupChapterList() {
        chapterAdapter = ChapterAdapter { chapter, index ->
            playChapter(index)
        }

        binding.rvChapters.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = chapterAdapter
        }
    }

    private fun checkAndInitializeTts() {
        lifecycleScope.launch {
            // Check for TTS model in assets or internal storage
            val modelPath = findTtsModel()

            if (modelPath != null) {
                showStatus("Initializing TTS engine...")
                val result = readerService.initializeTts(modelPath)

                if (result.isSuccess) {
                    Log.d(TAG, "TTS initialized successfully")
                    hideStatus()
                } else {
                    showError("Failed to initialize TTS: ${result.exceptionOrNull()?.message}")
                }
            } else {
                // No model found - show instructions
                showError(getString(R.string.error_no_model))
            }
        }
    }

    private fun findTtsModel(): String? {
        // Look for model in assets/models directory
        // This is a simplified version - in production you'd have a proper model manager
        val modelsDir = File(filesDir, "models")

        return if (modelsDir.exists()) {
            val modelFiles = modelsDir.listFiles { file ->
                file.extension == "onnx" || file.name.endsWith(".onnx")
            }
            modelFiles?.firstOrNull()?.absolutePath
        } else {
            // Check in assets (you'd need to copy from assets to files first)
            null
        }
    }

    private fun checkPermissionAndOpenFile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ doesn't need READ_EXTERNAL_STORAGE for ACTION_GET_CONTENT
            openFilePicker()
        } else {
            when {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED -> {
                    openFilePicker()
                }
                shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE) -> {
                    Toast.makeText(
                        this,
                        R.string.permission_rationale,
                        Toast.LENGTH_LONG
                    ).show()
                    permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
                else -> {
                    permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            }
        }
    }

    private fun openFilePicker() {
        filePickerLauncher.launch("application/epub+zip")
    }

    private fun loadEpubFile(uri: Uri) {
        lifecycleScope.launch {
            showStatus("Loading EPUB file...")

            val result = epubParser.parseEpub(uri)

            if (result.isSuccess) {
                val book = result.getOrNull()
                if (book != null) {
                    currentBook = book
                    displayBook(book)
                    hideStatus()
                } else {
                    showError(getString(R.string.error_loading_book))
                }
            } else {
                showError("Error: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    private fun displayBook(book: Book) {
        // Update book info
        binding.tvBookTitle.text = book.title
        binding.tvBookAuthor.text = getString(R.string.by_author, book.author)
        binding.tvBookAuthor.visibility = View.VISIBLE
        binding.tvChapterCount.text = getString(R.string.chapter_count, book.chapters.size)
        binding.tvChapterCount.visibility = View.VISIBLE

        // Show chapters
        chapterAdapter.submitList(book.chapters)
        binding.cardChapters.visibility = View.VISIBLE

        Toast.makeText(
            this,
            "Loaded: ${book.title}",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun playChapter(chapterIndex: Int) {
        val book = currentBook ?: return

        if (chapterIndex !in book.chapters.indices) {
            Log.e(TAG, "Invalid chapter index: $chapterIndex")
            return
        }

        lifecycleScope.launch {
            showStatus("Preparing chapter ${chapterIndex + 1}...")

            try {
                // Start reading the chapter
                readerService.startReading(book, chapterIndex)

                // Show playback controls
                binding.cardPlayback.visibility = View.VISIBLE
                binding.btnPlayPause.text = getString(R.string.pause)

                hideStatus()

            } catch (e: Exception) {
                Log.e(TAG, "Error playing chapter", e)
                showError("Error: ${e.message}")
            }
        }
    }

    private fun togglePlayPause() {
        // This is simplified - you'd want to track state from the service
        if (binding.btnPlayPause.text == getString(R.string.play)) {
            readerService.resume()
            binding.btnPlayPause.text = getString(R.string.pause)
        } else {
            readerService.pause()
            binding.btnPlayPause.text = getString(R.string.play)
        }
    }

    private fun getCurrentChapterIndex(): Int {
        // Get from reader service state
        return readerService.readerState.value.currentChapterIndex
    }

    private fun showStatus(message: String) {
        binding.cardStatus.visibility = View.VISIBLE
        binding.tvStatus.text = message
        binding.progressBar.isIndeterminate = true
    }

    private fun hideStatus() {
        binding.cardStatus.visibility = View.GONE
    }

    private fun showError(message: String) {
        binding.cardStatus.visibility = View.VISIBLE
        binding.tvStatus.text = message
        binding.progressBar.visibility = View.GONE
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        readerService.release()
    }
}
