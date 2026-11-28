package com.abulkhair.wealthlab.ui

/**
 * Deep-link routes shared by the widget, notifications and assistant answers (B6).
 * `wealthlab://details/debt/42` → `details/debt/42`, `wealthlab://add/expense` → the editor with the
 * expense type preselected, `wealthlab://quick` → Quick Entry.
 */
object UiRoutes {
    fun resolve(route: String): String? = when {
        route.isBlank() -> null
        route == "home" -> "home"
        route == "ledger" -> "ledger"
        route == "wealth" -> "wealth"
        route == "reports" -> "reports"
        route == "more" -> "more"
        route == "quick" || route == "add" -> "quick"
        route.startsWith("add/") -> "tx/new"
        route.startsWith("tx/") -> route
        route.startsWith("details/") -> route
        route == "budgets" || route == "goals" || route == "debts" || route == "assets" || route == "gold" ||
            route == "projects" || route == "gameya" || route == "recurring" || route == "reminders" ||
            route == "settings" || route == "about" || route == "theme" || route == "backup" ||
            route == "filters" || route == "calendar" || route == "assistant" || route == "ask" ||
            route == "spaces" || route == "accounts" || route == "categories" -> route
        else -> null
    }

    /** Assistant answer drill-down: the transactions behind a number (M22). */
    fun drillAll(): String = "ledger"
}
