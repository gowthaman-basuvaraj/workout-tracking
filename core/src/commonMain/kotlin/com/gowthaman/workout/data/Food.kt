package com.gowthaman.workout.data

import kotlinx.datetime.LocalDate

/**
 * Why something was eaten, rather than what it contained.
 *
 * A fixed set on purpose: the whole point of this log is counting ("30 snacks this month"),
 * and free text would fragment into snack / Snack / snacks and ruin every total.
 */
enum class Purpose(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SNACK("Snack"),
    DRINK("Drink");

    /** English is not regular here: "lunchs" is the kind of thing people notice. */
    val plural: String
        get() = when (this) {
            BREAKFAST -> "breakfasts"
            LUNCH -> "lunches"
            DINNER -> "dinners"
            SNACK -> "snacks"
            DRINK -> "drinks"
        }

    fun count(n: Int): String = if (n == 1) label.lowercase() else plural

    companion object {
        val DEFAULT = SNACK

        fun fromName(name: String?): Purpose =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: DEFAULT
    }
}

/**
 * How indulgent something was, on a deliberately coarse three-point scale.
 *
 * Three points keeps the decision to a glance — this gets answered once per coffee, a
 * hundred times a month — and keeps the dashboard's mix readable. [level] is what lands in
 * the CSV so the scale stays orderable on a laptop.
 */
enum class FoodScale(val level: Int, val label: String) {
    HEALTHY(1, "Healthy"),
    EVERYDAY(2, "Everyday"),
    INDULGENT(3, "Indulgent");

    companion object {
        val DEFAULT = EVERYDAY

        fun fromLevel(level: Int): FoodScale =
            entries.firstOrNull { it.level == level } ?: DEFAULT

        /** Accepts the stored number, and the name as a courtesy to hand-edited files. */
        fun parse(raw: String): FoodScale {
            val asNumber = raw.trim().toIntOrNull()
            if (asNumber != null) return fromLevel(asNumber)
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: DEFAULT
        }
    }
}

/**
 * What was in it, as a handful of coarse tags rather than ingredients.
 *
 * Optional, and several at once: a dosa with curd is PLANTS and DAIRY. Four tags is
 * deliberately too few to describe a plate -- they are here so the dashboard can count how
 * often you reach for each, not so the log can describe a meal. Anything finer would be
 * nutrition tracking coming back in through the side door.
 */
enum class FoodTag(val label: String) {
    PLANTS("Plants"),
    EGG("Egg"),
    DAIRY("Dairy"),
    MEAT("Meat");

    companion object {
        /** Joined with a pipe, so the field never needs CSV quoting. */
        const val SEPARATOR = '|'

        fun fromName(name: String?): FoodTag? =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }

        /** Tolerant of hand-edited files: commas and spaces separate just as well. */
        fun parse(raw: String): Set<FoodTag> =
            raw.split(SEPARATOR, ',', ' ', ';').mapNotNull { fromName(it) }.toSet()

        /** Always declaration order, so one set always writes the same string. */
        fun render(tags: Set<FoodTag>): String =
            entries.filter { it in tags }.joinToString(SEPARATOR.toString()) { it.name }

        /** For the UI, where the labels read better than the stored names. */
        fun labels(tags: Set<FoodTag>): String =
            entries.filter { it in tags }.joinToString(" / ") { it.label }
    }
}

/**
 * What the item was mostly for, in macro terms, as one answer rather than a breakdown.
 *
 * Deliberately a single choice out of five, and deliberately coarse. Dal is protein and
 * fibre and carbohydrate, and saying so in percentages is nutrition tracking -- which this
 * app has promised, in the folder README and on the dashboard, not to become. One label
 * answers the only question a log can honestly answer: what was this for. [BALANCED] is
 * the answer for a plate rather than an item, and it is the default, because most meals
 * are not about one thing.
 *
 * Sits next to [FoodTag] rather than replacing it. Tags are what was in it -- plants,
 * egg, dairy, meat -- and this is what it was for; a paneer roll is DAIRY and PLANTS and
 * eaten for PROTEIN.
 */
enum class FoodFocus(val label: String) {
    PROTEIN("Protein"),
    CARBS("Carbs"),
    FATS("Fats"),
    FIBRE("Fibre"),
    BALANCED("Balanced"),

    /**
     * The honest answer for a burger and chips.
     *
     * The odd one out, and deliberately: the other five say what a thing was made of,
     * and this one says it was not eaten for any of them. Asking someone to decide
     * whether fast food is protein or fats is asking a question with no useful answer,
     * and the thing they actually want to count is how often they had it.
     *
     * It is the person's own word for their own food, which is a different thing from
     * the app having an opinion -- nothing here grades it, nothing warns about it, and
     * it is counted the same way the other five are. [FoodScale] still says how
     * indulgent it was, and the two are independent: a fast-food salad can be junk and
     * healthy at once, and a birthday cake is indulgent without being this.
     */
    JUNK("Junk");

    companion object {
        val DEFAULT = BALANCED

        /** Tolerant of the other spelling, which is the one half the internet uses. */
        fun fromName(name: String?): FoodFocus {
            val raw = name?.trim().orEmpty()
            if (raw.equals("fiber", ignoreCase = true)) return FIBRE
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
        }
    }
}

/** One thing eaten or drunk, on one day. */
data class FoodEntry(
    val id: String,
    val date: LocalDate,
    val item: String,
    val purpose: Purpose,
    val scale: FoodScale,
    /** Optional and possibly empty: not every item is worth describing. */
    val tags: Set<FoodTag> = emptySet(),
    /** What it was mostly for. [FoodFocus.BALANCED] when it was not for any one thing. */
    val focus: FoodFocus = FoodFocus.DEFAULT,
    /** Occurrences, not portions — "two coffees", never "180 grams". */
    val qty: Int = 1,
    val notes: String = "",
    val loggedAt: Long = 0L,
)

/**
 * An entry in the auto-populated food catalog.
 *
 * [purpose], [scale], [tags] and [focus] are the remembered defaults for this item, which
 * is what makes logging the same coffee for the hundredth time a single tap.
 */
data class FoodDef(
    val name: String,
    val purpose: Purpose = Purpose.DEFAULT,
    val scale: FoodScale = FoodScale.DEFAULT,
    val tags: Set<FoodTag> = emptySet(),
    val focus: FoodFocus = FoodFocus.DEFAULT,
    val createdAt: Long = 0L,
    val lastUsed: LocalDate? = null,
    val useCount: Int = 0,
)

fun FoodEntry.summary(): String = buildString {
    if (qty > 1) append("$qty x ")
    append(item)
}
