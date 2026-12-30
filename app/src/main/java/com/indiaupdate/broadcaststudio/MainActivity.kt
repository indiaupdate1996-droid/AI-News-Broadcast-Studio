package com.indiaupdate.broadcaststudio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as GColor
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.max

data class Scene(
    val title: String,
    val narration: String,
    val imageUri: String? = null,
    val durationMs: Long = 6000L
)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale("hi", "IN")
                tts?.setSpeechRate(0.94f)
            }
        }
        setContent { BroadcastApp(this) }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) {
            Toast.makeText(this, "Hindi Text-to-Speech अभी तैयार नहीं है", Toast.LENGTH_SHORT).show()
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "preview-${System.currentTimeMillis()}")
    }

    fun synthesize(text: String, output: File, onDone: (Boolean) -> Unit) {
        val engine = tts
        if (!ttsReady || engine == null) {
            onDone(false)
            return
        }
        val utteranceId = "export-${System.currentTimeMillis()}"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(id: String?) {
                if (id == utteranceId) runOnUiThread { onDone(output.exists() && output.length() > 1000) }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId) runOnUiThread { onDone(false) }
            }
            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId) runOnUiThread { onDone(false) }
            }
        })
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        engine.synthesizeToFile(text, params, output, utteranceId)
    }

    @OptIn(UnstableApi::class)
    fun exportVideo(
        scenes: List<Scene>,
        headline: String,
        ticker: String,
        onStatus: (String) -> Unit
    ) {
        if (scenes.isEmpty()) {
            onStatus("पहले स्क्रिप्ट से सीन बनाएँ")
            return
        }
        val narration = scenes.joinToString("\n\n") { it.narration }.trim()
        if (narration.isBlank()) {
            onStatus("वॉइसओवर स्क्रिप्ट खाली है")
            return
        }
        onStatus("हिंदी वॉइस तैयार हो रही है…")
        val audioFile = File(cacheDir, "bulletin_voice_${System.currentTimeMillis()}.wav")
        synthesize(narration, audioFile) { audioOk ->
            if (!audioOk) {
                onStatus("डिवाइस की हिंदी TTS आवाज उपलब्ध नहीं हुई। TTS भाषा सेटिंग जाँचें।")
                return@synthesize
            }
            thread(name = "broadcast-render") {
                try {
                    runOnUiThread { onStatus("न्यूज़ ग्राफिक्स तैयार हो रहे हैं…") }
                    val renderDir = File(cacheDir, "broadcast_${System.currentTimeMillis()}").apply { mkdirs() }
                    val editedItems = scenes.mapIndexed { index, scene ->
                        val bitmapFile = File(renderDir, "scene_$index.jpg")
                        renderBroadcastFrame(
                            context = this,
                            scene = scene,
                            headline = headline,
                            ticker = ticker,
                            output = bitmapFile
                        )
                        val mediaItem = MediaItem.Builder()
                            .setUri(Uri.fromFile(bitmapFile))
                            .setImageDurationMs(scene.durationMs)
                            .build()
                        EditedMediaItem.Builder(mediaItem)
                            .setFrameRate(30)
                            .build()
                    }
                    val voiceItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audioFile))).build()
                    // Compatibility API supported by the project's pinned Media3 1.5.1.
                    val videoSequence = EditedMediaItemSequence.Builder(editedItems)
                        .experimentalSetForceVideoTrack(true)
                        .build()
                    val audioSequence = EditedMediaItemSequence.Builder(listOf(voiceItem))
                        .experimentalSetForceAudioTrack(true)
                        .build()
                    val composition = Composition.Builder(
                        listOf(videoSequence, audioSequence)
                    ).build()

                    val moviesDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                        ?: throw IllegalStateException("App Movies folder is unavailable")
                    if (!moviesDir.exists()) moviesDir.mkdirs()
                    val outFile = File(moviesDir, "IndiaUpdate_${System.currentTimeMillis()}.mp4")
                    val transformer = Transformer.Builder(this)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                runOnUiThread {
                                    val saved = copyToGallery(outFile)
                                    onStatus(if (saved != null) "वीडियो तैयार! Gallery में India Update फ़ोल्डर देखें।" else "वीडियो बनी: ${outFile.absolutePath}")
                                }
                            }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                runOnUiThread { onStatus("वीडियो Export में त्रुटि: ${exportException.message ?: "Unknown error"}") }
                            }
                        })
                        .build()
                    runOnUiThread {
                        onStatus("720p / 30 FPS न्यूज़ वीडियो Export हो रही है…")
                        try {
                            transformer.start(composition, outFile.absolutePath)
                        } catch (e: Exception) {
                            onStatus("Export शुरू नहीं हो सका: ${e.message}")
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread { onStatus("Export असफल: ${e.message}") }
                }
            }
        }
    }

    private fun copyToGallery(source: File): Uri? {
        if (!source.exists()) return null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, source.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/India Update")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            contentResolver.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            uri
        } catch (_: Exception) { null }
    }
}

private fun renderBroadcastFrame(
    context: Context,
    scene: Scene,
    headline: String,
    ticker: String,
    output: File
) {
    val width = 1280
    val height = 720
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(GColor.rgb(10, 18, 32))

    val photo = scene.imageUri?.let {
        runCatching {
            context.contentResolver.openInputStream(Uri.parse(it))?.use { stream -> BitmapFactory.decodeStream(stream) }
        }.getOrNull()
    }
    if (photo != null) {
        val scale = max(width.toFloat() / photo.width, height.toFloat() / photo.height)
        val sw = (width / scale).toInt()
        val sh = (height / scale).toInt()
        val src = Rect(
            ((photo.width - sw) / 2).coerceAtLeast(0),
            ((photo.height - sh) / 2).coerceAtLeast(0),
            ((photo.width + sw) / 2).coerceAtMost(photo.width),
            ((photo.height + sh) / 2).coerceAtMost(photo.height)
        )
        canvas.drawBitmap(photo, src, Rect(0, 0, width, height), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        photo.recycle()
    } else {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GColor.rgb(24, 43, 67) }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        p.color = GColor.rgb(44, 65, 93)
        canvas.drawCircle(1040f, 270f, 260f, p)
        p.color = GColor.WHITE
        p.textSize = 58f
        p.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        canvas.drawText("INDIA UPDATE", 70f, 280f, p)
        p.textSize = 30f
        canvas.drawText(scene.title.take(48), 70f, 340f, p)
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GColor.BLACK }
    paint.alpha = 105
    canvas.drawRect(0f, 0f, width.toFloat(), 110f, paint)

    paint.alpha = 255
    paint.color = GColor.rgb(210, 25, 35)
    canvas.drawRoundRect(RectF(34f, 26f, 330f, 86f), 10f, 10f, paint)
    paint.color = GColor.WHITE
    paint.textSize = 31f
    paint.typeface = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
    canvas.drawText("BREAKING NEWS", 54f, 67f, paint)
    paint.textSize = 27f
    canvas.drawText("INDIA UPDATE", 970f, 67f, paint)

    paint.color = GColor.rgb(8, 18, 35)
    canvas.drawRect(0f, 560f, width.toFloat(), height.toFloat(), paint)
    paint.color = GColor.rgb(225, 28, 39)
    canvas.drawRect(0f, 560f, 230f, 622f, paint)
    paint.color = GColor.WHITE
    paint.textSize = 28f
    canvas.drawText("बड़ी खबर", 35f, 602f, paint)
    paint.color = GColor.WHITE
    paint.textSize = 30f
    canvas.drawText(headline.take(62), 255f, 602f, paint)
    paint.color = GColor.rgb(255, 198, 0)
    canvas.drawRect(0f, 632f, width.toFloat(), height.toFloat(), paint)
    paint.color = GColor.rgb(15, 25, 42)
    paint.textSize = 23f
    canvas.drawText(ticker.take(110), 28f, 686f, paint)

    FileOutputStream(output).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    bitmap.recycle()
}

@Composable
private fun BroadcastApp(activity: MainActivity) {
    val navy = Color(0xFF0B1220)
    val panel = Color(0xFF172438)
    val red = Color(0xFFE1262F)
    var headline by remember { mutableStateOf("आज की बड़ी खबर") }
    var ticker by remember { mutableStateOf("देश और दुनिया की हर बड़ी खबर | देखते रहिए इंडिया अपडेट") }
    var script by remember { mutableStateOf("") }
    var scenes by remember { mutableStateOf(listOf<Scene>()) }
    var selectedScene by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("अपनी हिंदी न्यूज़ स्क्रिप्ट डालें और सीन बनाएँ।") }
    var exporting by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && selectedScene in scenes.indices) {
            scenes = scenes.toMutableList().also { it[selectedScene] = it[selectedScene].copy(imageUri = uri.toString()) }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF67B7FF),
        secondary = Color(0xFFFF5353),
        background = navy,
        surface = panel
    )) {
        Scaffold(containerColor = navy) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF070D17)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("AI NEWS BROADCAST", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
                        Text("STUDIO  |  INDIA UPDATE", color = Color(0xFF67B7FF), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                    Text("ON AIR", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(red, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 7.dp))
                }
                LazyColumn(
                    Modifier.weight(1f).padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Panel("बुलेटिन सेटअप", "मुख्य हेडलाइन और टिकर") {
                            OutlinedTextField(headline, { headline = it }, label = { Text("न्यूज़ हेडलाइन") }, modifier = Modifier.fillMaxWidth(), singleLine = false)
                            OutlinedTextField(ticker, { ticker = it }, label = { Text("नीचे चलने वाला टिकर") }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    item {
                        Panel("हिंदी न्यूज़ स्क्रिप्ट", "पूरी एंकर स्क्रिप्ट यहाँ पेस्ट करें") {
                            OutlinedTextField(
                                script, { script = it },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
                                minLines = 6,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                placeholder = { Text("नमस्कार! आप देख रहे हैं इंडिया अपडेट…") }
                            )
                            Button(
                                onClick = {
                                    val parts = script.split(Regex("(?<=[।!?])\\s+|\\n+"))
                                        .map { it.trim() }.filter { it.length > 8 }
                                    scenes = parts.mapIndexed { index, text ->
                                        val words = text.split(Regex("\\s+")).size
                                        val duration = ((words / 2.6) * 1000).toLong().coerceIn(4500L, 14000L)
                                        Scene("सीन ${index + 1}", text, durationMs = duration)
                                    }
                                    selectedScene = 0
                                    status = if (scenes.isEmpty()) "स्क्रिप्ट में पर्याप्त टेक्स्ट नहीं मिला।" else "${scenes.size} सीन तैयार हुए। हर सीन में फोटो जोड़ें।"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Icon(Icons.Default.Movie, null); Spacer(Modifier.width(8.dp)); Text("स्क्रिप्ट से सीन बनाएँ") }
                        }
                    }
                    item {
                        Panel("सीन और विजुअल", "हर सीन में अपनी संबंधित फोटो चुनें") {
                            if (scenes.isEmpty()) {
                                Text("अभी कोई सीन नहीं है। पहले स्क्रिप्ट से सीन बनाएँ।", color = Color.LightGray)
                            } else {
                                scenes.forEachIndexed { index, scene ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF22334B)),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(scene.title, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                if (scene.imageUri != null) Text("फोटो जोड़ी गई", color = Color(0xFF7FE0A0), fontSize = 11.sp)
                                            }
                                            Text(scene.narration, color = Color(0xFFD9E2EF), fontSize = 13.sp)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(onClick = {
                                                    selectedScene = index
                                                    imagePicker.launch("image/*")
                                                }) { Icon(Icons.Default.Image, null); Spacer(Modifier.width(4.dp)); Text(if (scene.imageUri == null) "फोटो चुनें" else "फोटो बदलें") }
                                                OutlinedButton(onClick = { activity.speak(scene.narration) }) {
                                                    Icon(Icons.Default.VolumeUp, null); Spacer(Modifier.width(4.dp)); Text("आवाज़ सुनें")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Panel("वीडियो Export", "Landscape 16:9 · 1280×720 · 30 FPS · MP4") {
                            Text("सभी सीन की फोटो जोड़ें तो वीडियो ज्यादा बेहतर बनेगी। बिना फोटो वाले सीन पर India Update का ग्राफिक कार्ड बनेगा।", color = Color.LightGray, fontSize = 12.sp)
                            Button(
                                enabled = scenes.isNotEmpty() && !exporting,
                                onClick = {
                                    exporting = true
                                    status = "वीडियो तैयार हो रही है…"
                                    activity.exportVideo(scenes, headline, ticker) { message ->
                                        status = message
                                        if (message.contains("तैयार") || message.contains("त्रुटि") || message.contains("असफल") || message.contains("उपलब्ध नहीं")) exporting = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Icon(Icons.Default.Movie, null); Spacer(Modifier.width(8.dp)); Text(if (exporting) "Export चल रहा है…" else "न्यूज़ वीडियो बनाएं") }
                            Text(status, color = Color(0xFF9FC8F2), fontSize = 12.sp)
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF070D17)).padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AI News Broadcast Studio", color = Color.LightGray, fontSize = 10.sp)
                    Text("पुराने AI Studio Pro से अलग ऐप", color = Color(0xFF67B7FF), fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun Panel(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF172438)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(subtitle, color = Color(0xFF9FB1C8), fontSize = 11.sp)
            content()
        }
    }
}
