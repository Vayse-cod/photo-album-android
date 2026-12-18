package com.evil.photoalbum.recognition

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import com.evil.photoalbum.util.SimilarityAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Офлайн-эмбеддинги изображений: MobileNetV3-Large (TFLite, 224×224 RGB → 1280 признаков).
 * Модель лежит в assets/embedder/mobilenet_v3_large.tflite (Apache 2.0), сеть не используется.
 * Потокобезопасно: декодирование идёт параллельно, запуск интерпретатора — под одним локом.
 */
class ImageEmbedder(context: Context) {
    private val appContext = context.applicationContext
    private val engineLock = Any()
    private var interpreter: Interpreter? = null

    suspend fun embed(uri: Uri): FloatArray? = withContext(Dispatchers.Default) {
        val input = try {
            buildInput(uri)
        } catch (t: Throwable) {
            Log.w(TAG, "decode failed for $uri: ${t.javaClass.simpleName}: ${t.message}")
            null
        } ?: return@withContext null
        try {
            synchronized(engineLock) {
                val engine = getInterpreterLocked()
                val dim = engine.getOutputTensor(0).shape().lastOrNull()
                    ?: return@withContext null
                if (dim <= 0) return@withContext null
                val output = Array(1) { FloatArray(dim) }
                engine.run(input, output)
                SimilarityAnalyzer.l2Normalize(output[0])
            }
        } catch (t: Throwable) {
            Log.w(TAG, "embed failed for $uri: ${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    /** Вызывается под engineLock. */
    private fun getInterpreterLocked(): Interpreter {
        interpreter?.let { return it }
        val modelFile = ensureModelFile()
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        val created = Interpreter(modelFile, Interpreter.Options().setNumThreads(threads))
        interpreter = created
        return created
    }

    private fun ensureModelFile(): File {
        val dir = File(appContext.filesDir, "embedder").apply { mkdirs() }
        val dest = File(dir, MODEL_FILE_NAME)
        val versionFile = File(dir, MODEL_VERSION_FILE)
        val upToDate = dest.exists() && dest.length() > MIN_MODEL_BYTES &&
            runCatching { versionFile.readText() }.getOrNull() == MODEL_VERSION
        if (upToDate) return dest
        val tmp = File(dir, "$MODEL_FILE_NAME.tmp")
        appContext.assets.open(MODEL_ASSET).use { input ->
            tmp.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
        }
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        versionFile.writeText(MODEL_VERSION)
        Log.i(TAG, "model copied: ${dest.length()} bytes")
        return dest
    }

    private fun buildInput(uri: Uri): ByteBuffer {
        val source = ImageDecoder.createSource(appContext.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = MAX_DECODE_SIDE.toFloat() / max(w, h).coerceAtLeast(1)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (w * scale).roundToInt().coerceAtLeast(1),
                    (h * scale).roundToInt().coerceAtLeast(1)
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            val w = decoded.width
            val h = decoded.height
            val side = minOf(w, h)
            if (side <= 0) throw IllegalStateException("empty bitmap ${w}x$h")
            val x = (w - side) / 2
            val y = (h - side) / 2
            cropped = Bitmap.createBitmap(decoded, x, y, side, side)
            scaled = if (side == INPUT_SIZE) cropped else Bitmap.createScaledBitmap(cropped, INPUT_SIZE, INPUT_SIZE, true)
            val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
            scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
            val buffer = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3 * 4).order(ByteOrder.nativeOrder())
            val floats = buffer.asFloatBuffer()
            for (p in pixels) {
                floats.put(((p shr 16) and 0xFF) / 255f)
                floats.put(((p shr 8) and 0xFF) / 255f)
                floats.put((p and 0xFF) / 255f)
            }
            floats.rewind()
            return buffer
        } finally {
            val s = scaled
            val c = cropped
            if (s != null && s !== c && s !== decoded) s.recycle()
            if (c != null && c !== decoded) c.recycle()
            decoded.recycle()
        }
    }

    companion object {
        private const val TAG = "ImageEmbedder"
        private const val MODEL_ASSET = "embedder/mobilenet_v3_large.tflite"
        private const val MODEL_FILE_NAME = "mobilenet_v3_large.tflite"
        private const val MODEL_VERSION_FILE = "model.version"
        private const val MODEL_VERSION = "mobilenet_v3_large_224_v1"
        private const val MIN_MODEL_BYTES = 5_000_000L
        private const val INPUT_SIZE = 224
        private const val MAX_DECODE_SIDE = 448
    }
}
