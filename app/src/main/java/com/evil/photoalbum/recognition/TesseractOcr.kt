package com.evil.photoalbum.recognition

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import com.evil.photoalbum.util.OcrLine
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Офлайн-OCR на Tesseract (rus+eng). Модели лежат в assets/tessdata и при первом
 * запуске копируются в filesDir/tessdata. Работает полностью на устройстве.
 */
class TesseractOcr(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private var tess: TessBaseAPI? = null

    suspend fun recognize(uri: Uri): List<OcrLine> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val api = ensureInitialized() ?: return@runCatching emptyList()
                val bitmap = loadScaledBitmap(uri) ?: return@runCatching emptyList()
                try {
                    api.setImage(bitmap)
                    val lines = ArrayList<OcrLine>()
                    val iterator = api.getResultIterator()
                    if (iterator != null) {
                        val level = TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
                        do {
                            val text = iterator.getUTF8Text(level)?.trim().orEmpty()
                            if (text.isNotEmpty()) {
                                val rect = iterator.getBoundingRect(level)
                                val height = rect?.height() ?: 0
                                val confidence = iterator.confidence(level)
                                if (confidence >= MIN_LINE_CONFIDENCE && height > 0) {
                                    lines.add(OcrLine(text = text, heightPx = height, confidence = confidence))
                                }
                            }
                        } while (iterator.next(level))
                        iterator.delete()
                    }
                    if (lines.isEmpty()) {
                        val plain = api.getUTF8Text()?.trim().orEmpty()
                        if (plain.isNotEmpty()) {
                            plain.split('\n')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .forEach { lines.add(OcrLine(text = it, heightPx = 24, confidence = 100f)) }
                        }
                    }
                    lines
                } finally {
                    runCatching { api.clear() }
                    bitmap.recycle()
                }
            }.onFailure { Log.w(TAG, "OCR error: ${it.message}") }.getOrDefault(emptyList())
        }
    }

    private fun ensureInitialized(): TessBaseAPI? {
        tess?.let { return it }
        val tessDataDir = File(appContext.filesDir, "tessdata").apply { mkdirs() }
        copyAssetIfNeeded("rus.traineddata", File(tessDataDir, "rus.traineddata"))
        copyAssetIfNeeded("eng.traineddata", File(tessDataDir, "eng.traineddata"))
        val api = TessBaseAPI()
        val ok = api.init(appContext.filesDir.absolutePath, "rus+eng")
        if (!ok) {
            Log.w(TAG, "Tesseract init failed")
            api.recycle()
            return null
        }
        api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        tess = api
        return api
    }

    private fun copyAssetIfNeeded(name: String, target: File) {
        if (target.exists() && target.length() > MIN_MODEL_BYTES) return
        appContext.assets.open("tessdata/$name").use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun loadScaledBitmap(uri: Uri): Bitmap? = runCatching {
        val source = ImageDecoder.createSource(appContext.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val width = info.size.width
            val height = info.size.height
            val maxDim = max(width, height)
            if (maxDim > MAX_IMAGE_DIMENSION) {
                val scale = MAX_IMAGE_DIMENSION.toFloat() / maxDim
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
            }
        }
        if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            val converted = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            bitmap.recycle()
            converted
        }
    }.onFailure { Log.w(TAG, "Не удалось загрузить изображение: ${it.message}") }.getOrNull()

    companion object {
        private const val TAG = "TesseractOcr"
        private const val MAX_IMAGE_DIMENSION = 1600
        private const val MIN_LINE_CONFIDENCE = 35f
        private const val MIN_MODEL_BYTES = 1_000_000L
    }
}
