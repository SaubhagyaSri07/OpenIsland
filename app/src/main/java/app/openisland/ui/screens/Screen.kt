package app.openisland.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.graphics.vector.ImageVector
import app.openisland.settings.Gesture

sealed class Screen(val title: String) {
    // Tab roots
    data object Home : Screen("OpenIsland")
    data object Appearance : Screen("Look")
    data object Activities : Screen("Activities")
    data object More : Screen("More")

    // Detail screens
    data object Search : Screen("Search settings")
    data object Permissions : Screen("Permissions")
    data object Notifications : Screen("Notifications")
    data object Integrations : Screen("What the island shows")
    data object Gestures : Screen("Gestures")
    data object Behaviour : Screen("When to show")
    data object Tools : Screen("Timer & stopwatch")
    data object About : Screen("Backup & about")
    data object Calibration : Screen("Fine-tune position")
    data object Shortcuts : Screen("Shortcuts")
    data object Diagnostics : Screen("Diagnostics & support")
    data object WidgetPicker : Screen("Choose a widget")
    data class AppPicker(val target: AppPickTarget, val gesture: Gesture? = null) : Screen(target.title)
}

/** The four places at the bottom of the app. */
enum class Tab(val label: String, val icon: ImageVector, val root: Screen) {
    ISLAND("Island", Icons.Rounded.Home, Screen.Home),
    LOOK("Look", Icons.Rounded.Palette, Screen.Appearance),
    ACTIVITIES("Activities", Icons.Rounded.Bolt, Screen.Activities),
    MORE("More", Icons.Rounded.MoreHoriz, Screen.More),
}
