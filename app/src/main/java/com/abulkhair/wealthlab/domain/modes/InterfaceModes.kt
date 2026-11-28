package com.abulkhair.wealthlab.domain.modes

/**
 * M27 — interface modes.
 *
 * A mode is PRESENTATION ONLY. It decides which modules are on the home grid, how tall the touch
 * targets are, and which fields a form shows first. It never decides what is stored, never hides a
 * running feature's effects, and never changes a number: every mode reads and writes the same
 * records through the same engine.
 *
 * The two rules that make that true are encoded here rather than left to the UI:
 *  - [InterfaceMode.hiddenButRunning] lists the things a lighter mode collapses. They keep running
 *    in the background (recurring rules, reminders, budget tracking, the Tracker); hiding a module
 *    is not disabling it.
 *  - [InterfacePolicy.moduleVisible] combines the mode with "has this profile ever used it?", so
 *    Easy Mode reveals a module once the user owns a record of that type instead of pretending the
 *    data is gone.
 */
enum class InterfaceMode(val key: String) {
    EASY("easy"),
    QUICK("quick"),
    FULL("full"),
    AI("ai");

    companion object {
        fun ofKey(k: String?): InterfaceMode = entries.firstOrNull { it.key == k } ?: FULL
    }
}

/** Modules as they appear on the home grid / drawer. Keys are stable and stored per profile. */
enum class AppModule(val key: String) {
    DASHBOARD("dashboard"),
    LEDGER("ledger"),
    CALENDAR("calendar"),
    BUDGETS("budgets"),
    GOALS("goals"),
    DEBTS("debts"),
    LOANS("loans"),
    ASSETS("assets"),
    INVESTMENTS("investments"),
    GOLD("gold"),
    PROJECTS("projects"),
    GAMEYA("gameya"),
    RECURRING("recurring"),
    REMINDERS("reminders"),
    REPORTS("reports"),
    TRACKER("tracker"),
    NOTES("notes"),
    CALCULATOR("calculator"),
    FILTERS("filters"),
    SETTINGS("settings"),
    ASSISTANT("assistant");

    companion object {
        fun ofKey(k: String?): AppModule? = entries.firstOrNull { it.key == k }
    }
}

/**
 * What a mode changes about presentation. Defaults are Full Mode; lighter modes relax them
 * deliberately and document the change so a reviewer can check "presentation only" at a glance.
 */
data class InterfacePolicy(
    val mode: InterfaceMode,
    /** minimum touch target in dp — accessibility guidance is 48dp, Easy Mode goes higher */
    val minTouchTargetDp: Int = 48,
    val bodyTextSp: Int = 14,
    /** fields like category/project/tags/currency start collapsed behind "more options" */
    val advancedFieldsCollapsed: Boolean = false,
    /** the full M24 filter panel is expanded instead of behind a chip */
    val filtersExpanded: Boolean = true,
    /** a quick-add strip sits under the app bar at all times */
    val quickAddAlwaysVisible: Boolean = false,
    /** entry sheets focus the amount field and raise the keypad */
    val focusAmountOnOpen: Boolean = false,
    /** home = assistant chat instead of the dashboard */
    val assistantFirstHome: Boolean = false,
    /** modules the profile has never used are hidden (they reappear on first record) */
    val hideUnusedModules: Boolean = false,
    /** swipe shortcuts on lists */
    val swipeShortcuts: Boolean = false,
    val maxNavDepth: Int = 4
) {
    companion object {
        fun forMode(mode: InterfaceMode): InterfacePolicy = when (mode) {
            InterfaceMode.EASY -> InterfacePolicy(
                mode = mode,
                minTouchTargetDp = 56,
                bodyTextSp = 17,
                advancedFieldsCollapsed = true,
                filtersExpanded = false,
                focusAmountOnOpen = false,
                hideUnusedModules = true,
                maxNavDepth = 2
            )
            InterfaceMode.QUICK -> InterfacePolicy(
                mode = mode,
                minTouchTargetDp = 52,
                bodyTextSp = 14,
                advancedFieldsCollapsed = true,
                filtersExpanded = false,
                quickAddAlwaysVisible = true,
                focusAmountOnOpen = true,
                swipeShortcuts = true,
                maxNavDepth = 2
            )
            InterfaceMode.FULL -> InterfacePolicy(mode = mode)
            InterfaceMode.AI -> InterfacePolicy(
                mode = mode,
                assistantFirstHome = true,
                // the assistant cannot bypass the safety rule: write confirmation cards stay mandatory
                maxNavDepth = 2
            )
        }
    }
}

/**
 * The per-profile mode decision, plus the module-visibility rules that must not live in a Composable
 * (they are tested here instead).
 */
object InterfaceModes {

    /** The home grid for a mode, given the modules the profile has actually used. */
    fun homeModules(
        mode: InterfaceMode,
        usedModules: Set<AppModule> = emptySet(),
        // Full and AI always show everything, whatever has been used
        alwaysInclude: Set<AppModule> = emptySet()
    ): List<AppModule> {
        val all = AppModule.entries.toList()
        val base = when (mode) {
            InterfaceMode.EASY -> listOf(
                AppModule.DASHBOARD, AppModule.LEDGER, AppModule.BUDGETS, AppModule.ASSISTANT,
                AppModule.SETTINGS
            ) + usedModules.filter { it in all }
            InterfaceMode.QUICK -> listOf(
                AppModule.DASHBOARD, AppModule.LEDGER, AppModule.CALENDAR, AppModule.BUDGETS,
                AppModule.ASSISTANT, AppModule.SETTINGS
            ) + usedModules
            InterfaceMode.FULL -> all
            InterfaceMode.AI -> listOf(
                AppModule.ASSISTANT, AppModule.DASHBOARD, AppModule.LEDGER, AppModule.REPORTS,
                AppModule.SETTINGS
            ) + usedModules
        }
        return (base + alwaysInclude).distinct().sortedBy { all.indexOf(it) }
    }

    /**
     * Easy Mode's contract: a module that has data must never disappear just because it is "advanced".
     * Hidden modules are collapsed, not deleted, and the data behind them keeps being counted.
     */
    fun moduleVisible(mode: InterfaceMode, module: AppModule, hasRecords: Boolean): Boolean = when (mode) {
        InterfaceMode.FULL -> true
        InterfaceMode.EASY, InterfaceMode.QUICK, InterfaceMode.AI -> hasRecords || module in homeModules(mode)
    }

    /** Features a mode collapses but keeps RUNNING in the background. */
    fun hiddenButRunning(mode: InterfaceMode): Set<String> = when (mode) {
        InterfaceMode.FULL -> emptySet()
        InterfaceMode.EASY -> setOf("recurring", "reminders", "tracker", "budget_tracking", "reports")
        InterfaceMode.QUICK -> setOf("tracker", "reports")
        InterfaceMode.AI -> setOf("recurring", "reminders", "budget_tracking")
    }

    /**
     * Deep links and notifications must still open their screen even when the module is collapsed —
     * hiding a module from the home grid may never make a record unreachable (R13).
     */
    fun canOpen(mode: InterfaceMode, module: AppModule): Boolean =
        module in homeModules(mode) || module in homeModules(mode, usedModules = setOf(module))

    /**
     * The mode is per profile and survives restarts. This is the tiny persistence shape the settings
     * row uses, plus the default for a brand-new profile (Full Mode, so nothing is hidden by surprise
     * for someone who chose "skip" in onboarding).
     */
    data class ProfileModes(val byProfile: Map<Long, InterfaceMode> = emptyMap()) {
        fun modeFor(profileId: Long): InterfaceMode = byProfile[profileId] ?: InterfaceMode.FULL

        /** Switching is instant and data-preserving: only this small map changes. */
        fun withMode(profileId: Long, mode: InterfaceMode): ProfileModes =
            copy(byProfile = byProfile + (profileId to mode))

        fun serialized(): String = byProfile.entries.joinToString(",") { "${it.key}:${it.value.key}" }

        companion object {
            fun parse(raw: String?): ProfileModes {
                if (raw.isNullOrBlank()) return ProfileModes()
                val map = raw.split(',').mapNotNull { part ->
                    val bits = part.split(':')
                    if (bits.size != 2) return@mapNotNull null
                    val pid = bits[0].trim().toLongOrNull() ?: return@mapNotNull null
                    val mode = InterfaceMode.entries.firstOrNull { it.key == bits[1].trim() } ?: return@mapNotNull null
                    pid to mode
                }.toMap()
                return ProfileModes(map)
            }
        }
    }
}
