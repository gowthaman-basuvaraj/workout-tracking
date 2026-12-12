package com.gowthaman.workout.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.savedstate.read
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gowthaman.workout.AppModel
import com.gowthaman.workout.data.Kind
import com.gowthaman.workout.data.Repo
import kotlinx.datetime.LocalDate

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    DAY("day", "Day", Icons.Filled.DateRange),
    EXERCISES("exercises", "Library", Icons.AutoMirrored.Filled.List),
    DASHBOARD("dashboard", "Dashboard", Icons.Filled.Home),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

object Routes {
    const val LOG = "log"
    const val GUIDE = "guide"

    fun log(date: LocalDate, kind: Kind, exercise: String? = null): String =
        "$LOG?date=$date&kind=${kind.name}&exercise=${UrlCode.encode(exercise.orEmpty())}"

    fun exercise(name: String): String = "exercise/${UrlCode.encode(name)}"
}

@Composable
fun Root(vm: AppModel) {
    val status by vm.status.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()

    // Before everything, including the folder picker: whatever is on the other side of
    // this is the thing the lock exists to keep off a borrowed phone.
    if (locked) {
        LockGate(
            onUnlocked = vm::unlock,
            onUnlockable = vm::abandonLock,
        )
        return
    }

    if (status == Repo.Status.NO_FOLDER) {
        FolderGate(onPicked = vm::useFolder)
        return
    }

    // Only ever the very first load. A refresh leaves the data that is already on screen
    // alone, because replacing a day you are looking at with a spinner would be worse
    // than a slightly stale number for a moment.
    if (status == Repo.Status.LOADING) {
        LoadingGate()
        return
    }

    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val error by vm.error.collectAsStateWithLifecycle()

    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.dismissError()
    }

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            // The log screen is a focused, full-screen task; the tab bar would only get in the way.
            if (currentRoute == null || !currentRoute.startsWith(Routes.LOG)) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        // Also while a page under the tab is open: "settings/training"
                        // is still Settings, and a tab bar that unlights itself when you
                        // open something is a tab bar saying you have left.
                        val selected = backStack?.destination?.hierarchy?.any {
                            it.route == tab.route || it.route?.startsWith("${tab.route}/") == true
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.DAY.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            composable(Tab.DAY.route) {
                DayScreen(
                    vm = vm,
                    onLog = { kind, exercise ->
                        nav.navigate(Routes.log(vm.selectedDate.value, kind, exercise))
                    },
                    onOpenExercise = { nav.navigate(Routes.exercise(it)) },
                    onOpenGuide = { nav.navigate(Routes.GUIDE) },
                )
            }

            composable(Tab.EXERCISES.route) {
                ExercisesScreen(
                    vm = vm,
                    onOpenExercise = { nav.navigate(Routes.exercise(it)) },
                )
            }

            composable(Tab.DASHBOARD.route) {
                DashboardScreen(
                    vm = vm,
                    onOpenExercise = { nav.navigate(Routes.exercise(it)) },
                )
            }

            composable(Tab.SETTINGS.route) {
                SettingsScreen(vm = vm, onOpen = { page -> nav.navigate(page.route) })
            }

            // One composable per page rather than one route with an argument: the tab bar
            // highlights by route hierarchy, and a settings page has to still look like
            // Settings while it is open.
            SettingsPage.entries.forEach { page ->
                composable(page.route) {
                    SettingsDetailScreen(
                        vm = vm,
                        page = page,
                        onBack = { nav.popBackStack() },
                        onOpenGuide = { nav.navigate(Routes.GUIDE) },
                    )
                }
            }

            composable(Routes.GUIDE) {
                GuideScreen(onBack = { nav.popBackStack() })
            }

            composable("exercise/{name}") { entry ->
                val name = UrlCode.decode(entry.arg("name").orEmpty())
                ExerciseDetailScreen(
                    vm = vm,
                    exercise = name,
                    onBack = { nav.popBackStack() },
                    onOpenDay = { date ->
                        vm.selectDate(date)
                        nav.navigate(Tab.DAY.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onLogNow = { kind ->
                        nav.navigate(Routes.log(vm.selectedDate.value, kind, name))
                    },
                )
            }

            composable("${Routes.LOG}?date={date}&kind={kind}&exercise={exercise}") { entry ->
                val date = runCatching { LocalDate.parse(entry.arg("date").orEmpty()) }
                    .getOrDefault(vm.selectedDate.value)
                val kind = runCatching { Kind.valueOf(entry.arg("kind") ?: Kind.STRENGTH.name) }
                    .getOrDefault(Kind.STRENGTH)
                val exercise = UrlCode.decode(entry.arg("exercise").orEmpty())
                LogScreen(
                    vm = vm,
                    date = date,
                    initialKind = kind,
                    initialExercise = exercise,
                    onDone = { nav.popBackStack() },
                )
            }
        }
    }
}

/** First-run screen: nothing can be logged until there is somewhere to log it to. */
/**
 * Shown while the folder is being read for the first time.
 *
 * Deliberately says which folder work is happening in: a synced folder on a slow
 * provider can take a few seconds, and "reading your folder" explains that, where a bare
 * spinner leaves someone wondering whether the app has lost everything.
 */
@Composable
private fun LoadingGate() {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            ) {
                Text("Uncomplicated", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Reading your folder",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                CircularProgressIndicator(
                    modifier = Modifier.padding(top = 24.dp).size(28.dp),
                    strokeWidth = 3.dp,
                )
            }
        }
    }
}

/**
 * The screen behind the fingerprint.
 *
 * It prompts by itself when it appears, because an extra tap before the prompt is a tap
 * for nothing. The button is for afterwards: cancelling the system prompt has to leave
 * something to press, or the app is a dead end until it is force-stopped.
 */
@Composable
private fun LockGate(onUnlocked: () -> Unit, onUnlockable: () -> Unit) {
    val authenticator = rememberAuthenticator()
    var message by remember { mutableStateOf<String?>(null) }

    // The lock borrows the device's own unlock, so removing the screen lock leaves it
    // with nothing to ask for -- and anyone who did that would be shut out of their own
    // log for good, by a lock that was protecting nothing in the first place. It gives
    // way instead, and switches itself off so Settings tells the truth afterwards.
    val unavailable = authenticator.unavailableReason
    LaunchedEffect(unavailable) { if (unavailable != null) onUnlockable() }
    if (unavailable != null) return

    val ask: () -> Unit = {
        message = null
        authenticator.authenticate(
            onSuccess = onUnlocked,
            onFailure = { reason -> message = reason },
        )
    }

    LaunchedEffect(Unit) { ask() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            ) {
                Text("Uncomplicated", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Locked",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
                Button(onClick = ask, modifier = Modifier.padding(top = 24.dp)) { Text("Unlock") }
            }
        }
    }
}

@Composable
private fun FolderGate(onPicked: (String) -> Unit) {
    val pick = rememberFolderPicker(onPicked)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            ) {
                Text(
                    "Uncomplicated",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    "A log, not a scoreboard.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    "Choose where your data lives",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    "Everything is stored as plain CSV in a folder you pick — one file per month. " +
                        "Point Syncthing, Dropbox or Nextcloud at that folder and your log is on " +
                        "your laptop too, ready for pandas or a spreadsheet.\n\n" +
                        "Pick an empty folder you control, such as Documents/uncomplicated.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 16.dp),
                )
                Button(
                    onClick = pick,
                    modifier = Modifier.padding(top = 28.dp),
                ) {
                    Text("Choose data folder")
                }
            }
        }
    }
}

/**
 * One navigation argument, as text.
 *
 * Multiplatform navigation hands back a SavedState rather than an Android Bundle, so
 * there is no getString to call. This is the whole of the difference.
 */
private fun NavBackStackEntry.arg(key: String): String? =
    arguments?.read { if (contains(key)) getStringOrNull(key) else null }
