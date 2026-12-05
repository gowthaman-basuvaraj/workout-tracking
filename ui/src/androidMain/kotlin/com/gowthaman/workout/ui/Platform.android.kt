package com.gowthaman.workout.ui

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.pm.PackageManager

/**
 * Android's answers to the six things a screen cannot do by itself.
 *
 * All the Activity-result plumbing lives here. Each of these is registered during
 * composition because that is the only time a launcher can be created -- which is why
 * the common declarations are `remember` functions and not an interface.
 */

@Composable
actual fun rememberToaster(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { message: String -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    }
}

@Composable
actual fun rememberSharer(): (String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { text: String ->
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, "Share summary"))
        }
    }
}

@Composable
actual fun rememberFolderPicker(onPicked: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            // The grant has to be taken here, while the pick is still fresh. Without it
            // the URI works until the process dies and then silently stops, which looks
            // exactly like lost data.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            onPicked(uri.toString())
        }
    }
    return { launcher.launch(null) }
}

@Composable
actual fun rememberNotificationPermission(
    onResult: (granted: Boolean) -> Unit,
): NotificationPermission {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> onResult(granted) }

    return remember(context, launcher) {
        object : NotificationPermission {
            // Android 13 added the runtime permission; before that, posting is allowed.
            override val needed: Boolean
                get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED

            override fun ask() = launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
actual fun rememberExactReminders(): ExactReminders {
    val context = LocalContext.current
    var granted by remember(context) { mutableStateOf(exactAllowed(context)) }

    // The switch is in the system settings app, so the answer changes while this screen is
    // stopped. Re-reading it on the way back is what stops Settings explaining, forever,
    // a problem the person has just fixed.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = exactAllowed(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val allowed = granted
    return remember(context, allowed) {
        object : ExactReminders {
            override val granted: Boolean = allowed

            // Nothing to ask for below Android 12: an exact alarm needed no permission.
            override val askable: Boolean =
                !allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

            override fun ask() {
                val request = Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.fromParts("package", context.packageName, null),
                )
                // Not every build has that screen. The app's own settings page always
                // exists and has the switch on it, so it is the fallback rather than a
                // dead button.
                runCatching { context.startActivity(request) }.recoverCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                    )
                }
            }
        }
    }
}

/** True when the system will honour the time a reminder was set for. */
private fun exactAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService<AlarmManager>()?.canScheduleExactAlarms() == true

@Composable
actual fun rememberAuthenticator(): Authenticator {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    return remember(context, activity) {
        object : Authenticator {
            override val unavailableReason: String?
                get() = Biometrics.unavailableReason(context)
                    ?: if (activity == null) "Could not show the unlock prompt." else null

            override fun authenticate(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
                val host = activity
                if (host == null) {
                    onFailure("Could not show the unlock prompt.")
                    return
                }
                Biometrics.prompt(
                    activity = host,
                    onSuccess = onSuccess,
                    // The framework can fail without saying why; the shared screen always
                    // wants something to show.
                    onFailure = { reason -> onFailure(reason ?: "Could not verify it was you.") },
                )
            }
        }
    }
}

/** Compose hands out a context; the biometric prompt wants the activity behind it. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
