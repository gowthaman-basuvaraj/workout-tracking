package com.gowthaman.workout

import com.gowthaman.workout.data.CardioEntry
import com.gowthaman.workout.data.FoodEntry
import com.gowthaman.workout.data.FoodScale
import com.gowthaman.workout.data.Kind
import com.gowthaman.workout.data.Purpose
import com.gowthaman.workout.data.Settings
import com.gowthaman.workout.data.SleepNight
import com.gowthaman.workout.data.SleepQuality
import com.gowthaman.workout.data.StrengthSet
import com.gowthaman.workout.data.StressDirection
import com.gowthaman.workout.data.StressEvent
import com.gowthaman.workout.data.StressWeight
import com.gowthaman.workout.data.Units
import com.gowthaman.workout.logic.KindTotals
import com.gowthaman.workout.logic.Stats
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The numbers the dashboard shows above and below its panels.
 *
 * Both used to be strength's: sets and tonnage in the header, strength's all-time totals
 * in the footer, whichever panel was open. These are the per-kind replacements, and the
 * thing worth testing about them is that each kind is counted in its own units -- food by
 * quantity rather than by row, cardio by session, sleep by night.
 */
class DashboardKindTest {

    private val today: LocalDate = LocalDate(2026, 12, 12)
    private val settings = Settings()

    private fun day(back: Int): LocalDate = today.minus(back, DateTimeUnit.DAY)

    private fun build(
        strength: List<StrengthSet> = emptyList(),
        cardio: List<CardioEntry> = emptyList(),
        food: List<FoodEntry> = emptyList(),
        sleep: List<SleepNight> = emptyList(),
        stress: List<StressEvent> = emptyList(),
    ) = Stats.build(strength, cardio, settings, today, food, sleep, stress)

    private fun set(back: Int, exercise: String = "Bench", id: String = "s$back-$exercise") =
        StrengthSet(id, day(back), exercise, 1, 8, 40.0, Units.KG, false)

    @Test
    fun `each kind is counted in its own units`() {
        val data = build(
            strength = listOf(set(1), set(1, id = "s1b"), set(2, "Squat")),
            cardio = listOf(CardioEntry("c1", day(1), "Run", 1800, 5.0, Units.KM)),
            // Two rows, but one of them is three coffees: food counts what was had, not
            // how many times the form was filled in.
            food = listOf(
                FoodEntry("f1", day(1), "Coffee", Purpose.DRINK, FoodScale.EVERYDAY, qty = 3),
                FoodEntry("f2", day(2), "Idli", Purpose.BREAKFAST, FoodScale.HEALTHY, qty = 1),
            ),
            sleep = listOf(SleepNight("n1", day(1), 450, SleepQuality.OK)),
            stress = listOf(
                StressEvent("x1", day(1), "Deadline", StressDirection.ENHANCER, StressWeight.NOTABLE),
            ),
        )

        assertEquals(3, data.periodByKind[Kind.STRENGTH])
        assertEquals(1, data.periodByKind[Kind.CARDIO])
        assertEquals(4, data.periodByKind[Kind.FOOD])
        assertEquals(1, data.periodByKind[Kind.SLEEP])
        assertEquals(1, data.periodByKind[Kind.STRESS])
    }

    @Test
    fun `days logged counts any kind, days trained only training`() {
        // A dinner and a night's sleep are days this log knows about. They are not days
        // anybody trained, and the two tiles must not agree that they were.
        val data = build(
            strength = listOf(set(1)),
            food = listOf(
                FoodEntry("f1", day(3), "Dinner", Purpose.DINNER, FoodScale.EVERYDAY),
            ),
            sleep = listOf(SleepNight("n1", day(5), 420, SleepQuality.POOR)),
        )

        assertEquals(1, data.trainingDaysThisPeriod)
        assertEquals(3, data.daysLoggedThisPeriod)
    }

    @Test
    fun `all-time totals count distinct names and days`() {
        val data = build(
            strength = listOf(set(1), set(2), set(40, "Squat"), set(80, "Deadlift")),
        )

        val totals = data.allTimeByKind.getValue(Kind.STRENGTH)
        assertEquals(4, totals.count)
        assertEquals(3, totals.names)
        assertEquals(4, totals.days)
        assertEquals(day(80), totals.firstDay)
    }

    @Test
    fun `all-time reaches outside the window, unlike the header`() {
        // The footer says "all time" and has to mean it: a set logged a year ago is not
        // in the month the header is reporting on, but it is still in the total.
        val data = build(strength = listOf(set(1), set(300)))

        assertEquals(1, data.periodByKind[Kind.STRENGTH])
        assertEquals(2, data.allTimeByKind.getValue(Kind.STRENGTH).count)
        assertEquals(day(300), data.allTimeByKind.getValue(Kind.STRENGTH).firstDay)
    }

    @Test
    fun `duration is carried for the kinds that have one`() {
        val data = build(
            cardio = listOf(
                CardioEntry("c1", day(1), "Run", 1800, 5.0, Units.KM),
                CardioEntry("c2", day(2), "Row", 600, 0.0, Units.KM),
            ),
            sleep = listOf(
                SleepNight("n1", day(1), 450, SleepQuality.OK),
                SleepNight("n2", day(2), 390, SleepQuality.POOR),
            ),
        )

        assertEquals(40, data.allTimeByKind.getValue(Kind.CARDIO).minutes)
        assertEquals(840, data.allTimeByKind.getValue(Kind.SLEEP).minutes)
        // Sleep has nothing to name, so the footer never asks it for a count of names.
        assertEquals(0, data.allTimeByKind.getValue(Kind.SLEEP).names)
    }

    @Test
    fun `a kind with nothing logged has nothing to show`() {
        // The footer draws nothing at all for these rather than a row of zeroes.
        val data = build(strength = listOf(set(1)))

        listOf(Kind.CARDIO, Kind.FOOD, Kind.SLEEP, Kind.STRESS).forEach { kind ->
            val totals = data.allTimeByKind.getValue(kind)
            assertEquals("$kind should be empty", 0, totals.count)
            assertEquals(false, totals.hasAny)
            assertNull(totals.firstDay)
        }
    }

    @Test
    fun `an empty log reports no kinds at all`() {
        val data = build()
        assertEquals(emptyMap<Kind, Int>(), data.periodByKind)
        assertEquals(emptyMap<Kind, KindTotals>(), data.allTimeByKind)
    }
}
