@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

open class NavDestination {
    val route: String? get() = null
    val id: Int get() = 0
    val hierarchy: Sequence<NavDestination> get() = emptySequence()
    /** real Compose: `import androidx.navigation.NavDestination.Companion.hierarchy` */
    companion object {
        val NavDestination.hierarchy: Sequence<NavDestination> get() = emptySequence()
    }
}
open class NavGraph : NavDestination() {
    fun findStartDestination(): NavDestination = NavDestination()
    companion object {
        val NavGraph.findStartDestination: NavDestination get() = NavDestination()
    }
}
class NavBackStackEntry { val arguments: Bundle? get() = null; val destination: NavDestination get() = NavDestination() }
class Bundle { fun getString(key: String): String? = null; fun getLong(key: String): Long = 0L; fun getInt(key: String, default: Int = 0): Int = default }
class NavHostController {
    val graph: NavGraph get() = NavGraph()
    val currentBackStackEntry: NavBackStackEntry? get() = null
    fun navigate(route: String) {}
    fun navigate(route: String, builder: NavOptionsBuilder.() -> Unit) {}
    fun popBackStack(): Boolean = true
    fun popBackStack(route: String, inclusive: Boolean, saveState: Boolean = false): Boolean = true
}
class NavOptionsBuilder { var launchSingleTop: Boolean = false; var restoreState: Boolean = false; var saveState: Boolean = false; fun popUpTo(id: Int, builder: PopUpToBuilder.() -> Unit = {}) {}; fun popUpTo(route: String, builder: PopUpToBuilder.() -> Unit = {}) {} }
class PopUpToBuilder { var saveState: Boolean = false; var inclusive: Boolean = false }
class NavGraphBuilder { fun composable(route: String, arguments: List<Any> = emptyList(), content: (NavBackStackEntry) -> Unit) {} }

