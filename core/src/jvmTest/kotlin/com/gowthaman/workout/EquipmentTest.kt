package com.gowthaman.workout

import com.gowthaman.workout.data.Csv
import com.gowthaman.workout.data.CsvFormat
import com.gowthaman.workout.data.Equipment
import com.gowthaman.workout.data.FoodEntry
import com.gowthaman.workout.data.FoodFocus
import com.gowthaman.workout.data.FoodScale
import com.gowthaman.workout.data.Purpose
import com.gowthaman.workout.data.Settings
import com.gowthaman.workout.data.StrengthSet
import com.gowthaman.workout.data.Units
import com.gowthaman.workout.data.toSessions
import com.gowthaman.workout.logic.Overload
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Equipment, the step that comes with it, and what happens to files that predate both.
 *
 * The migration cases are the ones worth having: every set anybody has already logged was
 * written without an equipment column, and every install already has a single weight
 * increment. Both have to keep meaning what they meant.
 */
class EquipmentTest {

    private val day = LocalDate(2026, 12, 12)

    @Test
    fun `a set remembers what it was done on`() {
        val set = StrengthSet(
            "x1", day, "Lat pulldown", 1, 10, 45.0, Units.KG, false,
            Equipment.CABLE, "", 17L,
        )
        val read = CsvFormat.parseStrength(CsvFormat.renderStrength(listOf(set))).single()
        assertEquals(Equipment.CABLE, read.equipment)
        assertEquals(set, read)
    }

    @Test
    fun `a row written before the column existed reads as unanswered`() {
        // The old header, exactly as files on disk still have it.
        val old = listOf(
            "id", "date", "exercise", "set_no", "reps",
            "weight", "unit", "bodyweight", "notes", "logged_at",
        )
        val text = Csv.row(old) + "\n" +
            Csv.row("a1", day.toString(), "Squat", "1", "5", "100", "kg", "false", "", "1") + "\n"

        assertEquals(Equipment.OTHER, CsvFormat.parseStrength(text).single().equipment)
    }

    @Test
    fun `an old bodyweight row already answered the question`() {
        // A set that said it carried bodyweight is not an unknown: it is the one kind of
        // old row that can be read as the equipment it was done on.
        val old = listOf(
            "id", "date", "exercise", "set_no", "reps",
            "weight", "unit", "bodyweight", "notes", "logged_at",
        )
        val text = Csv.row(old) + "\n" +
            Csv.row("a1", day.toString(), "Pull-up", "1", "8", "0", "kg", "true", "", "1") + "\n"

        assertEquals(Equipment.BODYWEIGHT, CsvFormat.parseStrength(text).single().equipment)
    }

    // ------------------------------------------------------------- the steps

    @Test
    fun `an equipment with no setting steps by its own default`() {
        val settings = Settings()
        assertEquals(5.0, settings.incrementFor(Equipment.CABLE), 0.001)
        assertEquals(3.75, settings.incrementFor(Equipment.MACHINE), 0.001)
        assertEquals(2.5, settings.incrementFor(Equipment.BARBELL), 0.001)
    }

    @Test
    fun `a set is stepped by what it was done on`() {
        // Same exercise, same history, two different implements: the proposal has to be a
        // weight each one can actually be set to.
        val settings = Settings(overloadPeriodDays = 7, repMin = 8, repMax = 12)

        fun proposalFor(equipment: Equipment): Double {
            val history = listOf(
                StrengthSet(
                    "a", day.minus(10, DateTimeUnit.DAY), "Press", 1, 12, 40.0, Units.KG,
                    false, equipment,
                ),
            ).toSessions()
            return Overload.forStrength(history, settings, day).target!!.weight
        }

        assertEquals(42.5, proposalFor(Equipment.DUMBBELL), 0.001)
        assertEquals(45.0, proposalFor(Equipment.CABLE), 0.001)
        assertEquals(43.75, proposalFor(Equipment.MACHINE), 0.001)
    }

    @Test
    fun `the old single increment is honoured when it was set`() {
        // An install that said 5 meant it, and said it when there was only one number to
        // say it about. It applies to everything until something is set per equipment.
        val text = Csv.row(CsvFormat.SETTINGS_HEADER) + "\n" +
            Csv.row("weight_increment", "5") + "\n"

        val read = CsvFormat.parseSettings(text)
        assertEquals(5.0, read.incrementFor(Equipment.BARBELL), 0.001)
        assertEquals(5.0, read.incrementFor(Equipment.MACHINE), 0.001)
    }

    @Test
    fun `an untouched old increment leaves the new defaults alone`() {
        // 2.5 was the old default, so a file carrying it is a file nobody ever changed --
        // and a cable stack should still step in 5.
        val text = Csv.row(CsvFormat.SETTINGS_HEADER) + "\n" +
            Csv.row("weight_increment", "2.50") + "\n"

        assertEquals(5.0, CsvFormat.parseSettings(text).incrementFor(Equipment.CABLE), 0.001)
    }

    @Test
    fun `a per-equipment step beats the old single one`() {
        val text = Csv.row(CsvFormat.SETTINGS_HEADER) + "\n" +
            Csv.row("weight_increment", "5") + "\n" +
            Csv.row(Equipment.incrementKey(Equipment.DUMBBELL), "2") + "\n"

        val read = CsvFormat.parseSettings(text)
        assertEquals(2.0, read.incrementFor(Equipment.DUMBBELL), 0.001)
        assertEquals(5.0, read.incrementFor(Equipment.BARBELL), 0.001)
    }

    @Test
    fun `the published file lists every equipment`() {
        // Written for people as much as for the CLI: a list with gaps reads as the ones
        // that matter rather than as every step the app will propose.
        val text = CsvFormat.renderSettings(Settings())
        Equipment.entries.forEach { equipment ->
            assertTrue(
                "settings.csv is missing ${equipment.name}",
                text.contains(Equipment.incrementKey(equipment)),
            )
        }
    }

    @Test
    fun `reading the published file back keeps only what was chosen`() {
        val settings = Settings(increments = mapOf(Equipment.CABLE to 7.5))
        val read = CsvFormat.parseSettings(CsvFormat.renderSettings(settings))
        assertEquals(mapOf(Equipment.CABLE to 7.5), read.increments)
    }

    // -------------------------------------------------------------- the food

    @Test
    fun `focus survives the round trip and tolerates the other spelling`() {
        assertEquals(FoodFocus.FIBRE, FoodFocus.fromName("fiber"))
        assertEquals(FoodFocus.FIBRE, FoodFocus.fromName("FIBRE"))
        assertEquals(FoodFocus.PROTEIN, FoodFocus.fromName("protein"))
    }

    @Test
    fun `junk is a focus like any other, and independent of the scale`() {
        assertEquals(FoodFocus.JUNK, FoodFocus.fromName("JUNK"))
        assertEquals(FoodFocus.JUNK, FoodFocus.fromName("junk"))

        // Junk says what it was; scale says how indulgent it was. A fast-food salad is
        // both junk and healthy, and the row has to be able to say so.
        val salad = FoodEntry(
            "f1", day, "Drive-through salad", Purpose.LUNCH, FoodScale.HEALTHY,
            focus = FoodFocus.JUNK,
        )
        val text = Csv.row(CsvFormat.FOOD_HEADER) + "\n" + CsvFormat.foodRow(salad) + "\n"
        val read = CsvFormat.parseFood(text).single()
        assertEquals(FoodFocus.JUNK, read.focus)
        assertEquals(FoodScale.HEALTHY, read.scale)
    }

    @Test
    fun `an item logged before focus existed is balanced rather than nothing`() {
        assertEquals(FoodFocus.BALANCED, FoodFocus.fromName(""))
        assertEquals(FoodFocus.BALANCED, FoodFocus.fromName(null))
    }
}
