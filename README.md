# AI News Broadcast Studio — Full local-news bulletin editor

Separate Android project. It does not modify AI Studio Pro.

## Implemented in this source
- Hindi headline, full script and scrolling ticker fields
- Sentence-based scene planning with estimated scene durations
- Per-scene photo import from device
- Hindi Android Text-to-Speech preview and narration synthesis
- Broadcast-style scene cards (BREAKING NEWS, India Update headline and ticker)
- MP4 export using AndroidX Media3 Transformer: image sequence + Hindi narration audio
- Saves finished MP4 into Movies/India Update
- GitHub Actions workflow for debug APK build

## Build
Use Android Studio with JDK 17 and Android SDK 35, or push to GitHub and run Actions.
Media3 Transformer documentation: https://developer.android.com/media/media3/transformer

## Important limitations
- This is a local editor and MP4 export path, not an unlimited free AI image/video service.
- Images are selected by the user per scene; AI image generation and automatic semantic image selection are not included.
- Hindi voice depends on the Hindi TTS voice installed on the Android device.
- The export currently uses 16:9 1280x720 still-image scenes at 30 fps with a baked-in broadcast graphic frame and Hindi device-TTS narration. It does not create a live presenter avatar, AI-generated images, animated camera motion, or real video footage.
- The source ZIP is integrity-checked, but the APK has not been built in this environment. Run the included GitHub Actions build to verify against your repository runner.
