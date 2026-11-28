@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.navigation.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph
@Composable fun NavHost(navController: NavHostController, startDestination: String, modifier: Modifier = Modifier, route: String? = null, builder: NavGraphBuilder.() -> Unit) {}
@Composable fun rememberNavController(vararg navigators: Any?): NavHostController = NavHostController()
@Composable fun NavHostController.currentBackStackEntryAsState(): State<NavBackStackEntry?> = throw UnsupportedOperationException()
val NavGraph.findStartDestination: NavDestination get() = NavDestination()
@Composable fun NavGraphBuilder.composable(route: String, arguments: List<Any> = emptyList(), deepLinks: List<Any> = emptyList(), content: (NavBackStackEntry) -> Unit) {}
