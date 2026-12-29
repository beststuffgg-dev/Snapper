package com.snapper.app

import java.time.LocalDate

/** Today's challenge: either match a color or find an object. */
internal sealed interface DailyTask {
    val title: String
    val subtitle: String

    data class ColorHunt(
        override val title: String, override val subtitle: String, val argb: Int, val colorName: String
    ) : DailyTask

    /** [thing] is the label as you'd say it: "a cup", "sunglasses". */
    data class ObjectHunt(
        override val title: String, override val subtitle: String, val label: String, val thing: String
    ) : DailyTask
}

/** The 40 object classes, matching assets/snapper_labels.txt. */
internal val SNAPPER_OBJECT_LABELS = listOf(
    "cup", "bicycle", "tree", "flower", "car", "chair", "book", "shoe", "sunglasses", "umbrella",
    "house", "dog", "cat", "apple", "backpack", "watch", "lamp", "potted plant", "window", "door",
    "headphones", "mobile phone", "laptop", "keyboard", "pen", "pencil", "guitar", "ball", "traffic light", "sofa",
    "bed", "plate", "fork", "hat", "glasses", "suitcase", "toy", "boot", "scooter", "bus"
)

/** A color you can actually go out and find, with a hint at where. */
internal class RealColor(val name: String, rgb: Int, val examples: String) {
    val argb = rgb or (0xFF shl 24)
}

internal val REAL_COLORS = listOf(
    RealColor("tomato red", 0xD23B2E, "a ripe tomato or a mailbox"),
    RealColor("sky blue", 0x8CBDE6, "a clear sky or a painted door"),
    RealColor("grass green", 0x5B8C3A, "a lawn or a leafy bush"),
    RealColor("banana yellow", 0xF1D24A, "a banana or a lemon"),
    RealColor("brick red", 0x9C4B3B, "a brick wall or a clay pot"),
    RealColor("denim blue", 0x4B6C94, "jeans or a denim jacket"),
    RealColor("wood brown", 0x8B5E3C, "a table, a fence or a tree trunk"),
    RealColor("carrot orange", 0xE5782B, "carrots, an orange or a traffic cone"),
    RealColor("stone gray", 0x8F8D87, "a sidewalk, a rock or a concrete wall"),
    RealColor("blush pink", 0xE6A8A2, "a flower or a soft blanket"),
    RealColor("navy blue", 0x23355C, "a sweater or a suit"),
    RealColor("sand beige", 0xD2BB93, "sand, cardboard or a cookie"),
    RealColor("olive green", 0x75743A, "olives or a canvas bag"),
    RealColor("coffee brown", 0x5C3B2A, "coffee, chocolate or leather"),
    RealColor("lavender", 0xA493C4, "lavender flowers or a towel"),
    RealColor("mustard yellow", 0xC89A2F, "mustard or autumn leaves"),
    RealColor("cream", 0xEDE4CC, "a candle, a wall or a mug"),
    RealColor("plum purple", 0x6F3B63, "plums or a red cabbage"),
    RealColor("pine green", 0x2F5A43, "pine needles or a glass bottle"),
    RealColor("snow white", 0xF1F1EC, "paper, a plate or a white shirt"),
    RealColor("charcoal", 0x383B3F, "a tire, a keyboard or a dark coat")
)

private val PLURAL_LABELS = setOf("sunglasses", "headphones", "glasses")

/** Stable local calendar-day key used for history stamps and the widget. */
internal fun todayKey(): String = LocalDate.now().toString()

/** Deterministic per local day: even days are object hunts, odd days are color hunts. */
internal fun taskForToday(day: Long = LocalDate.now().toEpochDay()): DailyTask {
    if (day % 2L != 0L) {
        val color = REAL_COLORS[((day / 2L) % REAL_COLORS.size).toInt()]
        return DailyTask.ColorHunt(
            "Capture ${color.name}", "Fill the frame with it. Try ${color.examples}.", color.argb, color.name
        )
    }
    val label = SNAPPER_OBJECT_LABELS[((day / 2L) % SNAPPER_OBJECT_LABELS.size).toInt()]
    val plural = label in PLURAL_LABELS
    val article = if (label.first() in "aeiou") "an " else "a "
    val phrase = if (plural) label else article + label
    val pronoun = if (plural) "them" else "it"
    return DailyTask.ObjectHunt(
        "Find $phrase", "Photograph $phrase and frame $pronoun as the clear subject.", label, phrase
    )
}
