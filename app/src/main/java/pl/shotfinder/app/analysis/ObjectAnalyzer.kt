package pl.shotfinder.app.analysis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector as Labeler

/** Ramka we współrzędnych 0..1. */
data class DetectedBox(val id: Int?, val rect: RectF, val label: String?)

/** ML Kit śledzi obiekty (maks. co 100 ms), model EfficientDet-Lite0 je nazywa (co 500 ms). */
class ObjectAnalyzer(
    private val context: Context,
    private val onResult: (List<DetectedBox>, Int, Boolean) -> Unit
) : ImageAnalysis.Analyzer, AutoCloseable {
    private val tracker = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder().setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects().build()
    )
    private val labelerLazy = lazy {
        runCatching {
            Labeler.createFromOptions(
                context,
                Labeler.ObjectDetectorOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("efficientdet_lite0.tflite").build())
                    .setScoreThreshold(0.45f).setMaxResults(6).build()
            )
        }.onFailure { Log.w("ShotFinder", "Model niedostępny", it) }.getOrNull()
    }
    private var lastTrack = 0L
    private var lastLabel = 0L
    private var labeled = emptyList<DetectedBox>()
    private val names = HashMap<Int, String>()

    override fun analyze(image: ImageProxy) {
        try {
            val now = SystemClock.elapsedRealtime()
            if (now - lastTrack < 100) return
            lastTrack = now
            val rotation = image.imageInfo.rotationDegrees
            val crop = image.cropRect
            val bitmap = Bitmap.createBitmap(
                image.toBitmap(), crop.left, crop.top, crop.width(), crop.height(),
                Matrix().apply { postRotate(rotation.toFloat()) }, true
            )
            val w = bitmap.width.toFloat()
            val h = bitmap.height.toFloat()
            val labeler = labelerLazy.value
            val fresh = now - lastLabel >= 500
            if (fresh && labeler != null) {
                lastLabel = now
                labeled = labeler.detect(BitmapImageBuilder(bitmap).build()).detections().map {
                    val b = it.boundingBox()
                    val name = it.categories().first().categoryName()
                    DetectedBox(null, RectF(b.left / w, b.top / h, b.right / w, b.bottom / h), POLISH[name] ?: name)
                }
            }
            if (names.size > 100) names.clear()
            val tracked = Tasks.await(tracker.process(InputImage.fromBitmap(bitmap, 0))).map { found ->
                val b = found.boundingBox
                val rect = RectF(b.left / w, b.top / h, b.right / w, b.bottom / h)
                val id = found.trackingId
                if (id != null && fresh) {
                    labeled.maxByOrNull { iou(it.rect, rect) }
                        ?.takeIf { iou(it.rect, rect) > 0.3f }?.label?.let { names[id] = it }
                }
                DetectedBox(id, rect, id?.let { names[it] })
            }
            val extra = labeled.filter { l -> tracked.none { iou(it.rect, l.rect) > 0.3f } }
            onResult(tracked + extra, rotation, labeler != null)
        } catch (e: Exception) {
            Log.w("ShotFinder", "Błąd analizy", e)
        } finally {
            image.close()
        }
    }

    private fun iou(a: RectF, b: RectF): Float {
        val w = (minOf(a.right, b.right) - maxOf(a.left, b.left)).coerceAtLeast(0f)
        val h = (minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)).coerceAtLeast(0f)
        val common = w * h
        return common / (a.width() * a.height() + b.width() * b.height() - common)
    }

    override fun close() {
        tracker.close()
        if (labelerLazy.isInitialized()) labelerLazy.value?.close()
    }

    private companion object {
        val POLISH = mapOf(
            "person" to "człowiek", "bicycle" to "rower", "car" to "samochód", "motorcycle" to "motocykl",
            "airplane" to "samolot", "bus" to "autobus", "train" to "pociąg", "truck" to "ciężarówka",
            "boat" to "łódź", "traffic light" to "sygnalizator", "bench" to "ławka", "bird" to "ptak",
            "cat" to "kot", "dog" to "pies", "horse" to "koń", "backpack" to "plecak", "umbrella" to "parasol",
            "bottle" to "butelka", "cup" to "kubek", "chair" to "krzesło", "couch" to "kanapa",
            "potted plant" to "roślina", "bed" to "łóżko", "dining table" to "stół", "tv" to "ekran",
            "cell phone" to "telefon", "book" to "książka", "clock" to "zegar", "vase" to "wazon",
            "keyboard" to "klawiatura", "mouse" to "mysz", "remote" to "pilot"
        )
    }
}
