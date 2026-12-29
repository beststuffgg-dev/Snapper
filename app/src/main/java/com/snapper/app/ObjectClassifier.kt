package com.snapper.app

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume

/**
 * Scores how confidently a photo shows one of the Snapper object classes, using the bundled
 * MobileNet v1 ImageNet model and ML Kit's on-device labeler; the higher result wins.
 * Model, labels and labeler are loaded once and reused.
 */
internal object ObjectClassifier {
    private const val SIDE = 224

    private class Model(val interpreter: Interpreter, val labels: List<String>)

    private var model: Model? = null
    private val labeler by lazy { ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS) }

    /** ImageNet labels that count as each class. Classes not listed rely on ML Kit alone. */
    private val imageNetTerms: Map<String, List<String>> = mapOf(
        "cup" to listOf("cup", "mug"),
        "bicycle" to listOf("bicycle", "bike"),
        "flower" to listOf("daisy"),
        "car" to listOf("convertible", "jeep", "limousine", "cab", "sports car", "beach wagon"),
        "chair" to listOf("chair", "throne"),
        "book" to listOf("bookcase", "bookshop", "book jacket"),
        "shoe" to listOf("clog", "loafer", "sandal", "running shoe"),
        "sunglasses" to listOf("sunglass", "sunglasses"),
        "umbrella" to listOf("umbrella"),
        "apple" to listOf("granny smith"),
        "backpack" to listOf("backpack", "knapsack"),
        "watch" to listOf("watch", "stopwatch"),
        "lamp" to listOf("lamp", "lampshade"),
        "potted plant" to listOf("pot"),
        "window" to listOf("window screen", "window shade"),
        "door" to listOf("sliding door"),
        "mobile phone" to listOf("cellular", "telephone"),
        "laptop" to listOf("laptop", "notebook"),
        "keyboard" to listOf("keyboard"),
        "pen" to listOf("ballpoint", "fountain pen"),
        "pencil" to listOf("pencil"),
        "guitar" to listOf("guitar", "banjo"),
        "ball" to listOf("ball", "basketball", "baseball"),
        "traffic light" to listOf("traffic light"),
        "sofa" to listOf("couch"),
        "bed" to listOf("crib", "cradle", "four-poster"),
        "plate" to listOf("plate"),
        "hat" to listOf("sombrero", "bonnet", "cowboy hat"),
        "glasses" to listOf("sunglass", "sunglasses"),
        "toy" to listOf("teddy"),
        "boot" to listOf("boot"),
        "scooter" to listOf("moped", "motor scooter"),
        "bus" to listOf("school bus", "minibus", "trolleybus")
    )

    /** Extra ML Kit label names accepted besides the class name itself. */
    private val mlKitAliases = mapOf(
        "sunglasses" to listOf("glasses"),
        "sofa" to listOf("couch"),
        "potted plant" to listOf("plant"),
        "mobile phone" to listOf("phone")
    )

    /** Whole-word match for one-word terms, so "car" does not match "carpet". */
    fun matches(terms: List<String>, label: String): Boolean {
        val lower = label.lowercase()
        val words = lower.split(Regex("[^a-z]+"))
        return terms.any { if (' ' in it || '-' in it) it in lower else it in words }
    }

    suspend fun score(context: Context, bitmap: Bitmap, label: String): Int =
        maxOf(
            runCatching { imageNetScore(context, bitmap, label) }.getOrDefault(0),
            runCatching { mlKitScore(bitmap, label) }.getOrDefault(0)
        )

    private fun load(context: Context): Model = model ?: run {
        val bytes = context.assets.open("snapper_objects.tflite").use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
        buffer.rewind()
        val labels = context.assets.open("imagenet_labels.txt").bufferedReader()
            .useLines { lines -> lines.map { it.trim() }.filter { it.isNotEmpty() }.toList() }
        Model(Interpreter(buffer), labels).also { model = it }
    }

    /** Interpreter is not thread-safe, hence synchronized. Input and output are uint8. */
    @Synchronized
    private fun imageNetScore(context: Context, bitmap: Bitmap, label: String): Int {
        val terms = imageNetTerms[label] ?: return 0
        val model = load(context)
        val pixels = IntArray(SIDE * SIDE)
        Bitmap.createScaledBitmap(bitmap, SIDE, SIDE, true).getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE)
        val input = ByteBuffer.allocateDirect(SIDE * SIDE * 3).order(ByteOrder.nativeOrder())
        for (pixel in pixels) {
            input.put((pixel shr 16).toByte()).put((pixel shr 8).toByte()).put(pixel.toByte())
        }
        input.rewind()
        val output = ByteBuffer.allocateDirect(model.labels.size).order(ByteOrder.nativeOrder())
        model.interpreter.run(input, output)
        var probability = 0f
        model.labels.forEachIndexed { index, name ->
            val quantized = output.get(index).toInt() and 0xFF
            if (quantized != 0 && matches(terms, name)) probability += quantized / 256f
        }
        return (probability * 100).toInt().coerceIn(0, 100)
    }

    private suspend fun mlKitScore(bitmap: Bitmap, label: String): Int =
        suspendCancellableCoroutine { continuation ->
            val terms = listOf(label) + mlKitAliases[label].orEmpty()
            labeler.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { results ->
                    val best = results.filter { matches(terms, it.text) }.maxOfOrNull { it.confidence } ?: 0f
                    continuation.resume((best * 100).toInt().coerceIn(0, 100))
                }
                .addOnFailureListener { continuation.resume(0) }
        }
}
