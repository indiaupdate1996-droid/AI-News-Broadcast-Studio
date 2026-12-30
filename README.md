# AI News Broadcast Studio — Full local-news bulletin editor

Separate Android project. It does not modify AI Studio Pro.

## Implemented in this source
- Hindi headline, full script and scrolling ticker fields
- News-only script cleanup: excludes BLOG TITLE, SEO DESCRIPTION, hashtags and note/metadata blocks
- Groups related sentences into visual scenes instead of creating one scene per sentence
- Automatically translates each Hindi scene into an English image prompt using the free on-device ML Kit translation model (first use downloads the language model)
- Copyable English image prompts for external image-generation services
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
- Images are still selected by the user per scene; the English prompts are generated automatically, but this build does not call a paid or hosted image-generation API.
- Hindi voice depends on the Hindi TTS voice installed on the Android device.
- Hindi→English translation is free on-device after the ML Kit language model is downloaded; the first download requires an internet connection.
- The export currently uses 16:9 1280x720 still-image scenes at 30 fps with a baked-in broadcast graphic frame and Hindi device-TTS narration. It does not create a live presenter avatar, AI-generated images, animated camera motion, or real video footage.
- The source ZIP is integrity-checked, but the APK has not been built in this environment. Run the included GitHub Actions build to verify against your repository runner.


## Version 1.1.0 improvements
- Scene planner now groups related sentences into visual blocks (about 22–30 Hindi words per scene) rather than making one scene per sentence.
- Removes metadata blocks beginning with `नोट:`, `BLOG TITLE:`, `SEO DESCRIPTION:`, `SEO TAGS:`, `TAGS:` and `HASHTAGS:` from the scene script.
- Adds free ML Kit on-device Hindi-to-English translation to create an English visual prompt for every scene. The first use downloads the translation model; internet is required for that download.
- Adds a copy button for each English image prompt.
- Uses the Android document picker and attempts to persist read permission for selected photos.
- Bumps Android version to 1.1.0 (versionCode 2).

## Still not included
- Automatic image generation: the app prepares/copies English prompts, but the user still chooses or creates the image.
- AI video generation from text: MP4 export currently combines still images and device TTS narration with broadcast graphics. It is not a generative video model.


## Version 1.2.0 — broadcast template and Full HD export
- Reworked each exported scene into a Hindi TV-news broadcast layout: date/channel strip, BREAKING NEWS ribbon, headline band, split-screen story text and photo area, and lower ticker.
- Export canvas changed from 1280×720 to 1920×1080 (16:9 Full HD), 30 FPS.
- This is a graphic-template and still-image bulletin export. It does not yet generate AI photos, animate camera movement, or create a live presenter.
- The uploaded reference video is the target style: persistent channel/date strips, red/blue breaking-news graphics, story image plus Hindi headline, and scrolling-news visual language. The exported ticker is currently a static line per scene, not a continuously animated crawl.
- APK build still needs to be verified by GitHub Actions on the repository.
