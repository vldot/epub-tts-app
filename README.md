# EPUB TTS Reader for Android

A modern Android app for reading EPUB books aloud using high-quality text-to-speech powered by sherpa-onnx.

## Features

- **EPUB Support**: Import and parse EPUB files with chapter extraction
- **High-Quality TTS**: sherpa-onnx integration for natural speech synthesis
- **Smart Caching**: Auto-cache generated audio (500MB limit, LRU eviction)
- **Playback Controls**: Variable speed (0.5x - 2.0x), chapter navigation
- **Background Processing**: Async TTS generation via Kotlin coroutines
- **Material Design 3 UI**: Clean, intuitive interface

## Quick Start

### Prerequisites
- Android Studio Hedgehog (2023.1.1+)
- Android SDK 24+ (Android 7.0+)
- JDK 17

### Setup

1. **Clone and open** the project in Android Studio
2. **Download sherpa-onnx AAR**: Get the latest from https://github.com/k2-fsa/sherpa-onnx/releases
3. **Add library**: Copy AAR to `app/libs/` and uncomment in `app/build.gradle.kts`:
   ```kotlin
   implementation(files("libs/sherpa-onnx-android.aar"))
   ```
4. **Download TTS Model**: Get a VITS-compatible model (e.g., [Kokoro](https://github.com/thewh1teagle/kokoro-onnx)) and place in `app/src/main/assets/models/`
5. **Build**: Run `./gradlew assembleDebug` or build from Android Studio

## Usage

1. Tap "Select EPUB Book" or open an EPUB file from your file manager
2. Browse chapters and tap to start reading
3. Control playback with Play/Pause, Previous/Next, and speed slider
4. Audio is auto-cached for faster future playback

## Project Structure

```
com.epubtts/
├── epub/      # EPUB parsing
├── tts/       # TTS engine
├── audio/     # Playback & caching
├── models/    # Data classes
└── ui/        # UI components
```

## Key Classes

- **EpubParser**: EPUB file parsing and content extraction
- **SherpaOnnxTtsEngine**: TTS synthesis wrapper
- **AudioPlayer**: ExoPlayer-based playback
- **AudioCache**: Audio file caching management
- **BookReaderService**: Coordinates TTS and playback

## Dependencies

- AndroidX (Core KTX, AppCompat, Material)
- epublib-core 3.1 + jsoup 1.17.1
- Media3 ExoPlayer 1.2.0
- Kotlinx Coroutines
- Sherpa-ONNX (manual setup)

## Permissions

- `READ_EXTERNAL_STORAGE` (Android ≤12)
- `READ_MEDIA_AUDIO` (Android 13+)
- `INTERNET` (optional, for model downloads)

## Troubleshooting

| Issue | Solution |
|-------|----------|
| TTS not working | Verify sherpa-onnx AAR in `app/libs/`, check model path |
| Audio not playing | Check cache permissions, verify audio generation in logs |
| EPUB won't load | Ensure `.epub` extension, file not corrupted, storage permissions granted |

## Future Enhancements

- Multiple voice support
- Bookmarks & progress saving
- Sleep timer, dark mode
- Background playback service
- Export generated audio

## License & Credits

- [epublib](https://github.com/psiegman/epublib) - EPUB parsing
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) - TTS engine
- [ExoPlayer](https://exoplayer.dev/) - Audio playback
