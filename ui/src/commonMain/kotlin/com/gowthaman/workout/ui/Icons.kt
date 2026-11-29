package com.gowthaman.workout.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.gowthaman.workout.data.Kind

/**
 * The question mark in a circle: the help affordance people already look for.
 *
 * Drawn in Kotlin rather than loaded as a resource. It used to be an Android vector
 * drawable, which does not exist on another platform, and the alternative -- bringing in
 * the Compose resources plugin and its generated accessors -- is a lot of machinery for
 * one path. Material's icon set has no outlined question mark in the core artifact
 * either, and an "i" for information is a different affordance.
 */
val HelpIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Help",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            // The dot.
            moveTo(11f, 18f); horizontalLineToRelative(2f); verticalLineToRelative(-2f)
            horizontalLineToRelative(-2f); close()
            // The ring.
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(12f, 20f)
            curveToRelative(-4.41f, 0f, -8f, -3.59f, -8f, -8f)
            reflectiveCurveToRelative(3.59f, -8f, 8f, -8f)
            reflectiveCurveToRelative(8f, 3.59f, 8f, 8f)
            reflectiveCurveToRelative(-3.59f, 8f, -8f, 8f)
            close()
            // The hook.
            moveTo(12f, 6f)
            curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f)
            horizontalLineToRelative(2f)
            curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
            reflectiveCurveToRelative(2f, 0.9f, 2f, 2f)
            curveToRelative(0f, 2f, -3f, 1.75f, -3f, 5f)
            horizontalLineToRelative(2f)
            curveToRelative(0f, -2.25f, 3f, -2.5f, 3f, -5f)
            curveToRelative(0f, -2.21f, -1.79f, -4f, -4f, -4f)
            close()
        }
    }.build()
}

/**
 * One glyph per kind, for the log screen's bottom bar.
 *
 * Drawn here rather than taken from Material's extended set, which is the same
 * icons everyone has plus about two thousand more and costs 15 MB of dex that R8
 * only strips from release builds. The core set, which this project does use, has
 * no dumbbell, no plate of food and no moon.
 *
 * All five are filled rather than stroked so they carry the same visual weight in a
 * row, and all five sit in the same 24dp box. They are anchors more than symbols --
 * the bar always shows the label underneath, so none of them has to be guessed at.
 */
val Kind.glyph: ImageVector
    get() = when (this) {
        Kind.STRENGTH -> DumbbellIcon
        Kind.CARDIO -> HeartIcon
        Kind.FOOD -> BowlIcon
        Kind.SLEEP -> MoonIcon
        Kind.STRESS -> BoltIcon
    }

private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply { path(fill = SolidColor(Color.Black)) { block() } }.build()

/** A bar with plates on it: the one piece of equipment every gym has. */
private val DumbbellIcon: ImageVector by lazy {
    icon("Dumbbell") {
        // Deliberately heavy. The first version was built from thin bars and read as a
        // dash next to the solid heart and moon beside it.
        moveTo(1f, 9.5f); horizontalLineTo(4f); verticalLineTo(14.5f); horizontalLineTo(1f); close()
        moveTo(4.5f, 6.5f); horizontalLineTo(8f); verticalLineTo(17.5f); horizontalLineTo(4.5f); close()
        moveTo(8f, 10.5f); horizontalLineTo(16f); verticalLineTo(13.5f); horizontalLineTo(8f); close()
        moveTo(16f, 6.5f); horizontalLineTo(19.5f); verticalLineTo(17.5f); horizontalLineTo(16f); close()
        moveTo(20f, 9.5f); horizontalLineTo(23f); verticalLineTo(14.5f); horizontalLineTo(20f); close()
    }
}

/** A heart, for cardio. The label says "Cardio", so it cannot be read as a favourite. */
private val HeartIcon: ImageVector by lazy {
    icon("Heart") {
        moveTo(12f, 21f)
        curveTo(12f, 21f, 3f, 14.5f, 3f, 8.8f)
        curveTo(3f, 5.6f, 5.4f, 3.5f, 8.2f, 3.5f)
        curveTo(9.9f, 3.5f, 11.2f, 4.4f, 12f, 5.6f)
        curveTo(12.8f, 4.4f, 14.1f, 3.5f, 15.8f, 3.5f)
        curveTo(18.6f, 3.5f, 21f, 5.6f, 21f, 8.8f)
        curveTo(21f, 14.5f, 12f, 21f, 12f, 21f)
        close()
    }
}

/** A bowl. Food here is "a thing you ate", not a macro, so the plainest shape wins. */
private val BowlIcon: ImageVector by lazy {
    icon("Bowl") {
        moveTo(2.5f, 10.5f); horizontalLineTo(21.5f); verticalLineTo(12f)
        curveTo(21.5f, 16.7f, 17.5f, 20.5f, 12f, 20.5f)
        curveTo(6.5f, 20.5f, 2.5f, 16.7f, 2.5f, 12f)
        close()
        // Steam, so an empty bowl does not read as a plain semicircle.
        moveTo(8f, 4f); curveTo(9.5f, 5.5f, 9.5f, 7f, 8f, 8.5f)
        lineTo(6.9f, 7.6f); curveTo(7.9f, 6.6f, 7.9f, 5.9f, 6.9f, 4.9f); close()
        moveTo(13f, 4f); curveTo(14.5f, 5.5f, 14.5f, 7f, 13f, 8.5f)
        lineTo(11.9f, 7.6f); curveTo(12.9f, 6.6f, 12.9f, 5.9f, 11.9f, 4.9f); close()
    }
}

/** A crescent: one circle with a second taken out of it. */
private val MoonIcon: ImageVector by lazy {
    icon("Moon") {
        moveTo(12.5f, 3f)
        arcToRelative(9f, 9f, 0f, true, false, 8.5f, 11.9f)
        arcToRelative(7.2f, 7.2f, 0f, true, true, -8.5f, -11.9f)
        close()
    }
}

/** A bolt. Stress is a jolt, and it is the one kind that is not a body part. */
private val BoltIcon: ImageVector by lazy {
    icon("Bolt") {
        moveTo(13.5f, 2f); lineTo(4f, 14f); horizontalLineTo(10f); lineTo(9f, 22f)
        lineTo(19f, 10f); horizontalLineTo(13f); close()
    }
}
