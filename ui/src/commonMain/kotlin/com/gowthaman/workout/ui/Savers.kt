package com.gowthaman.workout.ui

import androidx.compose.runtime.saveable.Saver
import com.gowthaman.workout.data.Equipment
import com.gowthaman.workout.data.FoodFocus
import com.gowthaman.workout.data.FoodScale
import com.gowthaman.workout.data.FoodTag
import com.gowthaman.workout.data.Kind
import com.gowthaman.workout.data.Purpose

/**
 * How the log form survives being thrown away and rebuilt.
 *
 * The activity is recreated on a rotation, a dark-mode toggle or a font-size change, and
 * `remember` does not survive that -- it is scoped to the composition, not to the screen.
 * `rememberSaveable` does, but only for values the platform knows how to write down.
 *
 * Everything in the form is a String or a Boolean except these six, so these six get
 * savers. All of them round-trip through text rather than through platform serialisation,
 * which keeps them working the same way on every platform and keeps the stored form
 * readable if it is ever inspected.
 *
 * Each one restores to null when the stored text no longer names anything -- an enum
 * constant can be renamed between app versions, and a saved form outliving the constant
 * it refers to should lose the field, not crash the screen.
 */

internal val KindSaver: Saver<Kind, String> = Saver(
    save = { it.name },
    restore = { name -> Kind.entries.firstOrNull { it.name == name } },
)

internal val PurposeSaver: Saver<Purpose, String> = Saver(
    save = { it.name },
    restore = { name -> Purpose.entries.firstOrNull { it.name == name } },
)

internal val FoodScaleSaver: Saver<FoodScale, String> = Saver(
    save = { it.name },
    restore = { name -> FoodScale.entries.firstOrNull { it.name == name } },
)

/**
 * Reuses the same pipe-joined form the CSV uses, so there is one definition of what a set
 * of tags looks like as text rather than two that can drift.
 */
internal val FoodTagsSaver: Saver<Set<FoodTag>, String> = Saver(
    save = { FoodTag.render(it) },
    restore = { FoodTag.parse(it) },
)

internal val FoodFocusSaver: Saver<FoodFocus, String> = Saver(
    save = { it.name },
    restore = { name -> FoodFocus.entries.firstOrNull { it.name == name } },
)

internal val EquipmentSaver: Saver<Equipment, String> = Saver(
    save = { it.name },
    restore = { name -> Equipment.entries.firstOrNull { it.name == name } },
)
