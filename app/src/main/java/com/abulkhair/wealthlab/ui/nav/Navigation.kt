package com.abulkhair.wealthlab.ui.nav

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.UiRoutes
import com.abulkhair.wealthlab.ui.screens.*

/** The five locked tabs (B1): Home, Ledger, Wealth, Reports, More. */
enum class Tab(val route: String, val labelKey: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("home", "nav_home", Icons.Filled.Home),
    LEDGER("ledger", "nav_ledger", Icons.Filled.ReceiptLong),
    WEALTH("wealth", "nav_wealth", Icons.Filled.AccountBalanceWallet),
    REPORTS("reports", "nav_reports", Icons.Filled.BarChart),
    MORE("more", "nav_more", Icons.Filled.MoreHoriz)
}

@Composable
fun WealthLabNavHost(vm: AppViewModel, state: AppViewModel.UiState, initialRoute: String?, onRouteConsumed: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(initialRoute) {
        if (initialRoute != null) {
            UiRoutes.resolve(initialRoute)?.let { nav.navigate(it) }
            onRouteConsumed()
        }
    }
    Scaffold(
        bottomBar = { BottomBar(nav) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.HOME.route,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            composable(Tab.HOME.route) { HomeScreen(vm, state, nav) }
            composable(Tab.LEDGER.route) { LedgerScreen(vm, state, nav) }
            composable(Tab.WEALTH.route) { WealthScreen(vm, state, nav) }
            composable(Tab.REPORTS.route) { ReportsScreen(vm, state, nav) }
            composable(Tab.MORE.route) { MoreScreen(vm, state, nav) }

            // full screens for real work (B7)
            composable("tx/new") { TransactionEditorScreen(vm, state, nav, null) }
            composable("tx/edit/{id}") { entry -> TransactionEditorScreen(vm, state, nav, entry.arguments?.getString("id")?.toLongOrNull()) }
            composable("quick") { QuickEntryScreen(vm, state, nav) }
            composable("assistant") { AssistantChatScreen(vm, state, nav) }
            composable("ask") { AskDataScreen(vm, state, nav) }
            composable("budgets") { BudgetsScreen(vm, state, nav) }
            composable("goals") { GoalsScreen(vm, state, nav) }
            composable("projects") { ProjectsScreen(vm, state, nav) }
            composable("debts") { DebtsScreen(vm, state, nav) }
            composable("assets") { AssetsScreen(vm, state, nav) }
            composable("gold") { GoldScreen(vm, state, nav) }
            composable("investments") { InvestmentsScreen(vm, state, nav) }
            composable("gameya") { GameyaScreen(vm, state, nav) }
            composable("recurring") { RecurringScreen(vm, state, nav) }
            composable("reminders") { RemindersScreen(vm, state, nav) }
            composable("categories") { CategoriesScreen(vm, state, nav) }
            composable("accounts") { AccountsScreen(vm, state, nav) }
            composable("spaces") { SpacesScreen(vm, state, nav) }
            composable("settings") { SettingsScreen(vm, state, nav) }
            composable("theme") { ThemePickerScreen(vm, state, nav) }
            composable("backup") { BackupScreen(vm, state, nav) }
            composable("importexport") { ImportExportScreen(vm, state, nav) }
            composable("filters") { FilterScreen(vm, state, nav) }
            composable("about") { AboutScreen(vm, state, nav) }
            composable("calendar") { CalendarReportScreen(vm, state, nav) }
            composable("tracker") { TrackerScreen(vm, state, nav) }
            composable("calculator") { CalculatorScreen(vm, state, nav) }
            composable("notes") { NotesScreen(vm, state, nav) }
            composable("tags") { TagsScreen(vm, state, nav) }
            composable("currencies") { CurrenciesScreen(vm, state, nav) }
            composable("drive") { DriveSyncScreen(vm, state, nav) }
            composable("exports") { ScheduledExportsScreen(vm, state, nav) }
            composable("details/{type}/{id}") { entry ->
                DetailsScreen(
                    vm, state, nav,
                    type = entry.arguments?.getString("type") ?: "",
                    id = entry.arguments?.getString("id")?.toLongOrNull() ?: 0L
                )
            }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController) {
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Tab.entries.forEach { tab ->
            val selected = current?.hierarchy?.any { it.route == tab.route } == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(com.abulkhair.wealthlab.ui.theme.s(tab.labelKey), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                alwaysShowLabel = true,
                modifier = Modifier.heightIn(min = 56.dp)
            )
        }
    }
}

/** Central route strings so widget/notification deep links resolve in one place (B6). */
object RouteTable {
    fun entity(type: String, id: Long) = "details/$type/$id"
    fun edit(id: Long) = "tx/edit/$id"
}
