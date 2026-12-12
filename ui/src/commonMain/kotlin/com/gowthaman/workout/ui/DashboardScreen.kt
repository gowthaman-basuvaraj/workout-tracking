package com.gowthaman.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gowthaman.workout.AppModel
import com.gowthaman.workout.data.FoodScale
import com.gowthaman.workout.data.Kind
import com.gowthaman.workout.data.Settings
import com.gowthaman.workout.data.Period
import com.gowthaman.workout.data.SleepQuality
import com.gowthaman.workout.data.agoLabel
import com.gowthaman.workout.data.fmt
import com.gowthaman.workout.data.formatDurationLong
import com.gowthaman.workout.data.formatSleep
import com.gowthaman.workout.data.monthLabel
import com.gowthaman.workout.data.shortLabel
import com.gowthaman.workout.data.tinyLabel
import com.gowthaman.workout.data.today
import com.gowthaman.workout.data.weekdayLabel
import com.gowthaman.workout.logic.Bucket
import com.gowthaman.workout.logic.BucketUnit
import com.gowthaman.workout.logic.Dashboard
import com.gowthaman.workout.logic.Stats
import com.gowthaman.workout.logic.Summary
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * What you have done lately, one kind at a time.
 *
 * This was a single column of every card the app can draw: volume, overload, records,
 * cardio, most logged, sleep, stress, food, top foods, totals. Each one was fine and the
 * page was not -- everything below the fold was reached by scrolling past the things
 * above it, so the sections nobody scrolled to might as well not have existed.
 *
 * The split is by kind, using the same five-segment control the log screen uses to choose
 * what is being logged. It is a vocabulary the app already has, and the question is the
 * same shape in both places.
 *
 * What does not move is the summary above it. The streak, the days trained, the sets and
 * the volume are about the whole log rather than one kind of it, and they are what
 * somebody opens this page to see -- putting them inside a segment would mean choosing a
 * tab to find out whether you trained this week.
 */
@Composable
fun DashboardScreen(
    vm: AppModel,
    onOpenExercise: (String) -> Unit,
) {
    val data by vm.dashboard.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val unit = settings.weightUnit
    val period = data.period
    val share = rememberSharer()

    // Saveable: a rotation should not send you back to Strength from the food panel you
    // were reading. Fixed declaration order rather than the log screen's most-used-first,
    // because a reporting page whose tabs move about is one you have to read twice.
    var kind by rememberSaveable(stateSaver = KindSaver) { mutableStateOf(Kind.STRENGTH) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Dashboard",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 2.dp),
                )
                if (data.hasData) {
                    SmallIconButton(Icons.Filled.Share, "Share this summary") {
                        share(Summary.text(data, settings))
                    }
                }
            }
        }

        item {
            PeriodSelector(selected = period, onSelect = vm::setDashboardPeriod)
        }

        if (!data.hasData) {
            item {
                EmptyState(
                    title = "Nothing to show yet",
                    body = "Log a few sessions and this page fills up: training volume, " +
                        "streaks, recent records, and which lifts are due for an overload.",
                )
            }
            return@LazyColumn
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    value = data.currentStreakDays.toString(),
                    label = if (data.currentStreakDays == 1) "day streak" else "days streak",
                    sub = if (data.currentStreakDays == 0) "train today to start one" else "keep going",
                    modifier = Modifier.weight(1f),
                    accent = if (data.currentStreakDays > 0) MaterialTheme.colorScheme.tertiary else null,
                )
                StatTile(
                    value = data.daysLoggedThisPeriod.toString(),
                    label = "days logged",
                    sub = "of the ${period.windowLabel}",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item { KindStrip(data = data) }

        item {
            KindSelector(order = Kind.entries, selected = kind, onSelect = { kind = it })
        }

        when (kind) {
            Kind.STRENGTH -> strengthPanel(data, settings, unit, period, onOpenExercise)
            Kind.CARDIO -> cardioPanel(data, settings, period)
            Kind.FOOD -> foodPanel(data, period)
            Kind.SLEEP -> sleepPanel(data, period)
            Kind.STRESS -> stressPanel(data, period)
        }

        item {
            KindFooter(data = data, kind = kind)
        }
    }
}

/**
 * Nothing of this kind in the window.
 *
 * Per panel rather than per page: "no sleep logged" and "nothing logged at all" are
 * different facts, and the second one is answered above this.
 */
private fun LazyListScope.emptyPanel(kind: Kind, period: Period) {
    item {
        EmptyState(
            title = "No ${kind.label.lowercase()} in the ${period.windowLabel}",
            body = "Log some and this fills up. The other four are unaffected — each " +
                "reports on its own kind.",
        )
    }
}

/**
 * One number from each section, above the selector that chooses between them.
 *
 * The two tiles above this used to be sets and tonnage, which is one section's news in
 * the place where the whole page introduces itself -- you could be reading the sleep
 * panel under a headline about how much you had lifted. Five numbers in their own units
 * is the honest version of the same row, and it doubles as a reason to tap a segment:
 * the one with something in it is visible before you go looking.
 */
@Composable
private fun KindStrip(data: Dashboard) {
    Row(Modifier.fillMaxWidth()) {
        Kind.entries.forEach { kind ->
            val count = data.periodByKind[kind] ?: 0
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (count > 0) count.toString() else "—",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (count > 0) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    kind.countLabel(count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * What each kind counts, in its own units.
 *
 * Takes the number because "1 events" is the kind of thing people notice -- the same
 * reason [com.gowthaman.workout.data.Purpose.count] exists for meals.
 */
/** "1 exercise" rather than "1 exercises", which is the kind of thing people notice. */
private fun plural(n: Int, one: String, many: String): String =
    "$n ${if (n == 1) one else many}"

private fun Kind.countLabel(n: Int): String = when (this) {
    Kind.STRENGTH -> if (n == 1) "set" else "sets"
    Kind.CARDIO -> if (n == 1) "session" else "sessions"
    Kind.FOOD -> if (n == 1) "item" else "items"
    Kind.SLEEP -> if (n == 1) "night" else "nights"
    Kind.STRESS -> if (n == 1) "event" else "events"
}

private fun LazyListScope.strengthPanel(
    data: Dashboard,
    settings: Settings,
    unit: String,
    period: Period,
    onOpenExercise: (String) -> Unit,
) {
    if (data.setsThisPeriod == 0 && data.overloadDue.isEmpty()) {
        emptyPanel(Kind.STRENGTH, period)
        return
    }

    // Tonnage lives here rather than in the header, where it was being reported over
    // the top of four other sections that are not measured in kilograms.
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                value = data.setsThisPeriod.toString(),
                label = "sets",
                sub = perWeekLabel(data.setsThisPeriod, period),
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = if (data.volumeThisPeriod > 0) data.volumeThisPeriod.fmt(0) else "—",
                label = "volume ($unit)",
                sub = data.volumeTrendPct?.let { pct ->
                    (if (pct >= 0) "+$pct%" else "$pct%") + " vs previous ${period.days}d"
                },
                modifier = Modifier.weight(1f),
            )
        }
    }

        if (data.buckets.any { it.volume > 0 }) {
            item {
                SectionCard(title = "volume ($unit)") {
                    BarChart(
                        bars = data.buckets.mapIndexed { i, bucket ->
                            Bar(
                                label = bucket.axisLabel(),
                                value = bucket.volume.toFloat(),
                                highlight = i == data.buckets.lastIndex,
                            )
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        chartCaption(period),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (data.overloadDue.isNotEmpty()) {
            item {
                SectionCard(title = "overload due (${settings.overloadLabel.lowercase()})") {
                    data.overloadDue.forEach { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenExercise(item.exercise) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.exercise,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    "no step up in ${item.daysSinceProgress} days  ·  " +
                                        "last done ${item.lastDone.agoLabel()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            NumberText(
                                item.suggestion,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                }
            }
        }

        if (data.recentPrs.isNotEmpty()) {
            item {
                SectionCard(title = "records in the ${period.windowLabel}") {
                    data.recentPrs.forEach { pr ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenExercise(pr.exercise) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    pr.exercise,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    pr.date.shortLabel() + "  ·  " + pr.date.agoLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                NumberText(pr.label, color = MaterialTheme.colorScheme.primary)
                                pr.e1rm?.let {
                                    Text(
                                        "est. 1RM ${it.fmt(1)} $unit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (data.topExercises.isNotEmpty()) {
            item {
                SectionCard(title = "most logged · ${period.windowLabel}") {
                    val max = data.topExercises.maxOf { it.second }
                    data.topExercises.forEach { (name, count) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenExercise(name) }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            // A proportional bar reads faster than the bare number.
                            Box(
                                Modifier
                                    .width(64.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(count / max.toFloat())
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            NumberText("$count")
                        }
                    }
                }
            }
        }
}

private fun LazyListScope.cardioPanel(data: Dashboard, settings: Settings, period: Period) {
    if (data.cardioSessions <= 0) {
        emptyPanel(Kind.CARDIO, period)
        return
    }

        if (data.cardioSessions > 0) {
            item {
                SectionCard(title = "cardio · ${period.windowLabel}") {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(
                                data.cardioSessions.toString(),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                "sessions",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                formatDurationLong(data.cardioSec),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                "time",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (data.cardioDistance > 0) data.cardioDistance.fmt(1) else "—",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                settings.distanceUnit,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
}

private fun LazyListScope.foodPanel(data: Dashboard, period: Period) {
    if (!data.hasFood) {
        emptyPanel(Kind.FOOD, period)
        return
    }
    item { FoodCard(data = data) }
    item { TopFoodsCard(data = data) }
}

private fun LazyListScope.sleepPanel(data: Dashboard, period: Period) {
    if (!data.hasSleep) {
        emptyPanel(Kind.SLEEP, period)
        return
    }
    item { SleepCard(data = data) }
}

private fun LazyListScope.stressPanel(data: Dashboard, period: Period) {
    if (!data.hasStress) {
        emptyPanel(Kind.STRESS, period)
        return
    }
    item { StressCard(data = data) }
}

@Composable
private fun PeriodSelector(selected: Period, onSelect: (Period) -> Unit) {
    // Wraps rather than scrolls: a period hidden off the right edge is a period you
    // never discover.
    ChipFlow {
        Period.entries.forEach { period ->
            FilterChip(
                selected = period == selected,
                onClick = { onSelect(period) },
                label = { Text(period.label, maxLines = 1) },
            )
        }
    }
}

/** Axis text for one bar, which depends on how wide that bar is. */
private fun Bucket.axisLabel(): String = when (unit) {
    BucketUnit.DAY -> start.weekdayLabel()
    BucketUnit.WEEK -> start.tinyLabel()
    BucketUnit.MONTH -> start.monthLabel()
}

private fun chartCaption(period: Period): String {
    val (unit, count) = Stats.chartShape(period)
    val span = when (unit) {
        BucketUnit.DAY -> "Last $count days, one bar per day."
        BucketUnit.WEEK -> "Last $count weeks, Monday-start."
        BucketUnit.MONTH -> "Last $count calendar months."
    }
    return "$span Bodyweight sets only count once you set your bodyweight in Settings."
}

/** Context for a raw set count: the same number means very different things over a year. */
private fun perWeekLabel(sets: Int, period: Period): String? {
    if (sets == 0 || period == Period.WEEK) return null
    val perWeek = sets * 7.0 / period.days
    return "~${perWeek.fmt(1)} per week"
}

/**
 * Sleep as it was, not as a score.
 *
 * Coverage is stated next to the average on purpose: an average over 11 logged nights in
 * a 30-day window is a different claim from an average over 29, and hiding that would be
 * the most misleading number on the page.
 */
@Composable
private fun SleepCard(data: Dashboard) {
    SectionCard(title = "sleep · ${data.period.windowLabel}") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                formatSleep(data.sleepAvgMin),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "average over ${data.nightsLogged} night${if (data.nightsLogged == 1) "" else "s"} logged",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        if (data.sleepBuckets.any { it.volume > 0 }) {
            Spacer(Modifier.height(12.dp))
            BarChart(
                bars = data.sleepBuckets.mapIndexed { i, bucket ->
                    Bar(
                        label = bucket.axisLabel(),
                        value = (bucket.volume / 60.0).toFloat(),
                        highlight = i == data.sleepBuckets.lastIndex,
                    )
                }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Average hours per night in each bar; empty where nothing was logged.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))
        QualityMixBar(mix = data.sleepQualityMix, total = data.nightsLogged)

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    data.shortNights.toString(),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    "nights under 6h",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "${data.nightsLogged} / ${data.period.days}",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    "nights logged",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun QualityMixBar(mix: List<Pair<SleepQuality, Int>>, total: Int) {
    if (total <= 0) return
    val shown = mix.filter { it.second > 0 }
    if (shown.isEmpty()) return

    val percents = shown.mapIndexed { i, (_, count) ->
        if (i < shown.lastIndex) (count * 100.0 / total).roundToInt() else -1
    }.toMutableList()
    percents[percents.lastIndex] = 100 - percents.dropLast(1).sum()

    Row(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
    ) {
        shown.forEach { (quality, count) ->
            Box(
                Modifier
                    .weight(count.toFloat())
                    .fillMaxHeight()
                    .background(qualityAccent(quality))
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        shown.forEachIndexed { i, (quality, _) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(8.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(qualityAccent(quality))
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    "${quality.label} ${percents[i]}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Busters first, deliberately.
 *
 * "14 deadline events" tells you work is stressful, which you knew. What you reached for,
 * and whether you reached for anything, is the part you actually control — so it leads,
 * and there is no enhancer-to-buster ratio anywhere: you log stressors when you are least
 * able to log, so that number would claim a precision the data has not got.
 */
@Composable
private fun StressCard(data: Dashboard) {
    SectionCard(title = "stress · ${data.period.windowLabel}") {
        Text(
            "BUSTERS YOU REACHED FOR",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        if (data.busters.isEmpty()) {
            Text(
                "Nothing logged on that side yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            data.busters.forEach { TallyRow(it) }
            Spacer(Modifier.height(6.dp))
            Text(
                "on ${data.daysWithBuster} of the last ${data.period.days} days",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (data.enhancers.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
                "WHAT CAME UP",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            data.enhancers.forEach { TallyRow(it) }
        }
    }
}

@Composable
private fun TallyRow(tally: com.gowthaman.workout.logic.StressTally) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            tally.name,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (tally.major > 0) {
            Text(
                "${tally.major} major",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
        }
        NumberText(tally.count.toString())
    }
}

/**
 * Counts, plainly stated. No targets and no warnings — "103 coffees" is the whole message,
 * and the reader supplies the reaction.
 */
@Composable
private fun FoodCard(data: Dashboard) {
    val period = data.period
    SectionCard(title = "food · ${period.windowLabel}") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                data.foodCount.toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "things logged",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        if (data.foodByPurpose.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                data.foodByPurpose.joinToString("  ·  ") { (purpose, count) ->
                    "$count ${purpose.count(count)}"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Spacer(Modifier.height(14.dp))
        ScaleMixBar(mix = data.foodScaleMix, total = data.foodCount)

        val focusMix = data.foodFocusMix.filter { it.second > 0 }
        if (focusMix.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                focusMix.sortedByDescending { it.second }
                    .joinToString("  ·  ") { (focus, count) -> "${focus.label} $count" },
                style = MaterialTheme.typography.bodyMedium,
            )
            // Unlike the tags below, every item has exactly one of these, so this line
            // does add up to the total and does not need a coverage note.
            Text(
                "what they were for",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (data.foodTagMix.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                data.foodTagMix.joinToString("  ·  ") { (tag, count) -> "${tag.label} $count" },
                style = MaterialTheme.typography.bodyMedium,
            )
            // Not a bar: tags overlap and are optional, so a proportional split would be
            // a lie. The coverage says what the counts are out of.
            Text(
                "tagged ${data.foodTaggedCount} of ${data.foodCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    data.cleanDayStreak.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (data.cleanDayStreak > 0) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "consecutive clean days",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            data.lateNightSharePct?.let { pct ->
                Column(Modifier.weight(1f)) {
                    Text("$pct%", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "logged after 21:00",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The healthy / everyday / indulgent split as one proportional bar. */
@Composable
private fun ScaleMixBar(mix: List<Pair<FoodScale, Int>>, total: Int) {
    if (total <= 0) return
    val shown = mix.filter { it.second > 0 }
    if (shown.isEmpty()) return

    // Round every slice but the last, then give the last the remainder, so the labels
    // always add up to 100% instead of to 99.
    val percents = shown.mapIndexed { i, (_, count) ->
        if (i < shown.lastIndex) (count * 100.0 / total).roundToInt() else -1
    }.toMutableList()
    percents[percents.lastIndex] = 100 - percents.dropLast(1).sum()

    Row(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
    ) {
        shown.forEach { (scale, count) ->
            Box(
                Modifier
                    .weight(count.toFloat())
                    .fillMaxHeight()
                    .background(scaleAccent(scale))
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        shown.forEachIndexed { i, (scale, _) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(8.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(scaleAccent(scale))
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    "${scale.label} ${percents[i]}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TopFoodsCard(data: Dashboard) {
    if (data.topFoods.isEmpty()) return
    SectionCard(title = "most logged food · ${data.period.windowLabel}") {
        val max = data.topFoods.maxOf { it.second }
        data.topFoods.forEach { (name, count) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .width(64.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(count / max.toFloat())
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Spacer(Modifier.width(10.dp))
                NumberText("$count")
            }
        }
    }
}

/**
 * What this kind has ever amounted to, under the panel that shows it.
 *
 * It used to be the strength totals -- training days, sets, exercises -- sitting under
 * whichever panel was open, so the sleep panel ended on a sentence about sets. The
 * question is the same for all five and the answer is in each one's own units: how much
 * of it, over how many days, since when.
 *
 * A kind with nothing logged gets no footer rather than a row of zeroes. The panel above
 * has already said there is nothing here, and saying it twice is not more honest.
 */
@Composable
private fun KindFooter(data: Dashboard, kind: Kind) {
    val totals = data.allTimeByKind[kind] ?: return
    if (!totals.hasAny) return

    Column(Modifier.padding(top = 8.dp)) {
        HorizontalDivider()
        Spacer(Modifier.height(10.dp))
        Text(
            "ALL TIME",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            buildList {
                add("${totals.count} ${kind.countLabel(totals.count)}")
                when (kind) {
                    Kind.STRENGTH -> {
                        add(plural(totals.names, "exercise", "exercises"))
                        add(plural(totals.days, "training day", "training days"))
                    }
                    Kind.CARDIO -> {
                        add(plural(totals.names, "activity", "activities"))
                        if (totals.minutes > 0) add(formatDurationLong(totals.minutes * 60))
                    }
                    Kind.FOOD -> {
                        add(plural(totals.names, "different thing", "different things"))
                        add("on " + plural(totals.days, "day", "days"))
                    }
                    Kind.SLEEP -> if (totals.minutes > 0) {
                        add("${formatSleep(totals.minutes / totals.count)} a night")
                    }
                    Kind.STRESS -> add("on " + plural(totals.days, "day", "days"))
                }
                totals.firstDay?.let { add("since ${it.shortLabel()}") }
            }.joinToString("  ·  "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Only for training, and only once there is enough history for an average to
        // mean anything. A rate per week off three days is noise with a decimal point.
        val weeksTracked = totals.firstDay?.let { Stats.weekStart(it).daysUntil(today()) / 7 + 1 } ?: 0
        if (kind == Kind.STRENGTH && weeksTracked > 1) {
            Text(
                "Averaging ${(totals.days / weeksTracked.toDouble()).fmt(1)} " +
                    "sessions per week over $weeksTracked weeks.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
