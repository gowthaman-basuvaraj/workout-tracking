package com.gowthaman.workout.data

/**
 * What the load was on, which is the thing that decides how it goes up.
 *
 * A fixed set rather than free text, for the same reason [Purpose] is one: this gets
 * answered once per set and counted afterwards, and "db" / "DB" / "dumbell" would fragment
 * every total that mentions it.
 *
 * The reason this exists at all is [defaultIncrement]. A gym's dumbbells go up in one
 * fixed step and its cable stack in another, and a single "smallest weight step" setting
 * had to be wrong for one of them -- usually by proposing a jump the rack cannot make. The
 * step belongs to the hardware, so it lives here.
 *
 * The numbers below are the common case rather than a claim about anybody's gym: plates in
 * 1.25s make 2.5 the smallest symmetric step on a bar, cable stacks are usually 5, and
 * selectorised machines sit between the two. Every one of them is editable in Settings,
 * which is the point -- these are only what you get before you have said otherwise.
 */
enum class Equipment(val label: String, val defaultIncrement: Double) {
    BARBELL("Barbell", 2.5),
    DUMBBELL("Dumbbell", 2.5),
    CABLE("Cable", 5.0),
    MACHINE("Machine", 3.75),
    SMITH("Smith", 2.5),
    KETTLEBELL("Kettlebell", 4.0),
    BAND("Band", 1.0),

    /**
     * Pull-ups, dips, push-ups: the body is the load.
     *
     * Paired with `StrengthSet.bodyweight`, which is older and still the thing the volume
     * and e1RM maths read. Picking this turns that switch on and picking anything else
     * turns it off, so the two can never disagree about what a set was -- and the weight
     * field goes on meaning added load, which is what a weight belt holds.
     */
    BODYWEIGHT("Bodyweight", 2.5),

    /** Sandbags, sleds, a rock. Not a failure to categorise -- a gym has odd corners. */
    OTHER("Other", 2.5);

    companion object {

        /**
         * What an unanswered set is.
         *
         * [OTHER] rather than [BARBELL], because a row that was never asked the question
         * should not claim an answer. Every set logged before this column existed reads as
         * this one -- except the bodyweight ones, which already said what they were.
         */
        val DEFAULT = OTHER

        fun fromName(name: String?): Equipment =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: DEFAULT

        /**
         * Where this equipment's step is kept, in settings.csv and in device settings.
         *
         * Derived rather than listed so a new equipment cannot be added without its key,
         * and so the file reads as prose: `increment_dumbbell,2.5`.
         */
        fun incrementKey(equipment: Equipment): String =
            "increment_${equipment.name.lowercase()}"
    }
}
