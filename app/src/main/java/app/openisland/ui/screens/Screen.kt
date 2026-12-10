package app.openisland.ui.screens

import app.openisland.settings.Gesture

sealed class Screen(val title: String) {
    data object Home : Screen("OpenIsland")
    data object Permissions : Screen("Permissions")
    data object Appearance : Screen("Appearance")
    data object Notifications : Screen("Notifications")
    data object Integrations : Screen("Live activities")
    data object Gestures : Screen("Gestures")
    data object Behaviour : Screen("Behaviour")
    data object Tools : Screen("Timer & stopwatch")
    data object About : Screen("Backup & about")
    data object Calibration : Screen("Position calibration")
    data object Shortcuts : Screen("Shortcuts")
    data object Diagnostics : Screen("Diagnostics & support")
    data object WidgetPicker : Screen("Choose a widget")
    data class AppPicker(val target: AppPickTarget, val gesture: Gesture? = null) : Screen(target.title)
}
