package com.example.data.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Fully offline, Google-Play-Services-free on-device OCR engine backed by
 * Tesseract4Android and a bundled English traineddata model.
 */
object OcrEngine {
    private const val TESS_DIR_NAME = "tesseract"
    private const val TESS_DATA_DIR = "tessdata"
    private const val LANGUAGE = "eng"
    private const val TRAINED_DATA_FILE = "$LANGUAGE.traineddata"

    private val mutex = Mutex()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var tessApi: TessBaseAPI? = null

    fun configure(context: Context) {
        appContext = context.applicationContext
    }

    suspend fun extractTextFromBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val api = getOrInitApi()
            val workingBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    ?: throw IllegalStateException("Could not prepare image bitmap for OCR.")
            }
            try {
                api.setImage(workingBitmap)
                (api.utF8Text ?: "").trim()
            } finally {
                if (workingBitmap !== bitmap) {
                    workingBitmap.recycle()
                }
                api.clear()
            }
        }
    }

    suspend fun extractTextFromFile(file: File): String = withContext(Dispatchers.IO) {
        val bitmap = decodeSampledBitmap(file, maxDimension = 2200)
            ?: throw IllegalStateException("Could not decode image for text recognition.")
        try {
            extractTextFromBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun getOrInitApi(): TessBaseAPI {
        tessApi?.let { return it }
        val context = appContext
            ?: throw IllegalStateException("OCR engine is not initialized.")
        val baseDir = File(context.filesDir, TESS_DIR_NAME)
        val tessDataDir = File(baseDir, TESS_DATA_DIR)
        if (!tessDataDir.exists()) {
            tessDataDir.mkdirs()
        }
        val modelFile = File(tessDataDir, TRAINED_DATA_FILE)
        val assetPath = "$TESS_DATA_DIR/$TRAINED_DATA_FILE"
        if (!modelFile.exists() || modelFile.length() == 0L) {
            context.assets.open(assetPath).use { input ->
                modelFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
        val api = TessBaseAPI()
        val initialized = api.init(baseDir.absolutePath, LANGUAGE)
        if (!initialized) {
            api.recycle()
            throw IllegalStateException("Could not initialize offline OCR model.")
        }
        api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        tessApi = api
        return api
    }

    fun decodeSampledBitmap(file: File, maxDimension: Int = 1800): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotation = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rotation == 0f) return decoded

        val matrix = Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated != decoded) decoded.recycle()
        return rotated
    }
}
