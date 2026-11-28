package com.abulkhair.wealthlab.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.abulkhair.wealthlab.WealthLabApp
import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.data.prefs.Prefs
import com.abulkhair.wealthlab.domain.assistant.Answer
import com.abulkhair.wealthlab.domain.assistant.AssistantEngine
import com.abulkhair.wealthlab.domain.assistant.Insight
import com.abulkhair.wealthlab.domain.assistant.QuickDraft
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.filter.EntityListType
import com.abulkhair.wealthlab.domain.filter.FilterState
import com.abulkhair.wealthlab.domain.filter.FilterEngine
import com.abulkhair.wealthlab.domain.model.Id
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.security.PinHasher
import com.abulkhair.wealthlab.security.SessionSecrets
import com.abulkhair.wealthlab.ui.theme.Brand
import com.abulkhair.wealthlab.ui.theme.ThemeCatalogue
import com.abulkhair.wealthlab.widget.WidgetRefresh
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch as coroutineLaunch
import kotlinx.coroutines.withContext

/**
 * One ViewModel for the whole app (single-module, beginner-readable). It exposes immutable state
 * snapshots; every mutation goes through [AccountingEngine] so all rules stay enforced, then the
 * relevant state is rebuilt from the store. That keeps the UI dumb and the numbers consistent.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as WealthLabApp).container
    private val store = container.store

    /**
     * The ViewModel owns its scope explicitly instead of relying on `viewModelScope`, so it has no
     * dependency on the lifecycle library's internals and could be driven from plain tests. It is
     * cancelled in [onCleared] exactly once, like the standard scope.
     */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** `launch { }` / `launch(Dispatchers.IO) { }`, on the scope this ViewModel owns. */
    private fun launch(block: suspend CoroutineScope.() -> Unit): Job =
        scope.coroutineLaunch(block = block)

    private fun launch(dispatcher: CoroutineDispatcher, block: suspend CoroutineScope.() -> Unit): Job =
        scope.coroutineLaunch(dispatcher, block = block)

    override fun onCleared() {
        scope.cancel()
        super.onCleared()
    }
    private val accounting = container.accounting
    private val assistant = container.assistant

    data class UiState(
        val prefs: Prefs = Prefs(),
        val ready: Boolean = false,
        val users: List<User> = emptyList(),
        val profiles: List<Profile> = emptyList(),
        val accounts: List<Account> = emptyList(),
        val categories: List<Category> = emptyList(),
        val snapshot: ProfileSnapshot? = null,
        val transactions: List<Transaction> = emptyList(),
        val debts: List<Debt> = emptyList(),
        val assets: List<Asset> = emptyList(),
        val investments: List<Investment> = emptyList(),
        val goals: List<Goal> = emptyList(),
        val budgets: List<Budget> = emptyList(),
        val projects: List<Project> = emptyList(),
        val gameyas: List<Gameya> = emptyList(),
        val rounds: List<GameyaRound> = emptyList(),
        val recurring: List<RecurringRule> = emptyList(),
        val reminders: List<Reminder> = emptyList(),
        val rates: List<ExchangeRate> = emptyList(),
        val insights: List<Insight> = emptyList(),
        val lockscreen: Boolean = false,
        val toast: String? = null,
        val filter: FilterState = FilterState.empty(EntityListType.TRANSACTIONS),
        val savedFilters: List<SavedFilter> = emptyList()
    ) {
        val arabic: Boolean get() = prefs.isArabic
        val theme get() = ThemeCatalogue.byId(prefs.themeId)
        val activeProfile: Profile? get() = profiles.firstOrNull { it.id == prefs.activeProfileId }
        val activeUser: User? get() = users.firstOrNull { it.id == prefs.activeUserId }
        fun categoriesFor(kind: CategoryKind?): List<Category> =
            if (kind == null) categories else categories.filter { it.kind == kind || it.kind == CategoryKind.BOTH }
        fun mainCategories(kind: CategoryKind? = null): List<Category> =
            categoriesFor(kind).filter { it.parentId == null }
        fun subcategories(mainId: Id?): List<Category> =
            categories.filter { it.parentId == mainId }
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        launch {
            container.prefs.flow.collect { p ->
                _state.value = _state.value.copy(prefs = p)
                container.baseCurrency = p.baseCurrency
                reload(p)
            }
        }
    }

    // ---------------------------------------------------------------- loading

    fun reload(prefs: Prefs = _state.value.prefs) = launch(Dispatchers.IO) {
        val users = store.users()
        val profiles = if (prefs.activeUserId != 0L) store.profilesOf(prefs.activeUserId) else emptyList()
        val profileId = prefs.activeProfileId
        val settings = store.settings()
        val gold = Gold.pricesOf(settings)
        accounting.setBaseCurrency(profileId, prefs.baseCurrency)
        val insightsEngine = InsightsEngine(store, accounting, prefs.baseCurrency)
        val snapshot = if (profileId != 0L) insightsEngine.snapshot(profileId, gold) else null
        val txs = if (profileId != 0L) store.transactions(profileId) else emptyList()
        val ai = AssistantEngine(store, accounting, prefs.baseCurrency, { Gold.pricesOf(store.settings()) })
        val next = UiState(
            prefs = prefs,
            ready = true,
            users = users,
            profiles = profiles,
            accounts = if (profileId != 0L) store.accounts(profileId) else emptyList(),
            categories = if (profileId != 0L) store.categories(profileId) else emptyList(),
            snapshot = snapshot,
            transactions = txs,
            debts = if (profileId != 0L) store.debts(profileId) else emptyList(),
            assets = if (profileId != 0L) store.assets(profileId) else emptyList(),
            investments = if (profileId != 0L) store.investments(profileId) else emptyList(),
            goals = if (profileId != 0L) store.goals(profileId) else emptyList(),
            budgets = if (profileId != 0L) store.budgets(profileId) else emptyList(),
            projects = if (profileId != 0L) store.projects(profileId) else emptyList(),
            gameyas = if (profileId != 0L) store.gameyas(profileId) else emptyList(),
            rounds = if (profileId != 0L) store.gameyas(profileId).flatMap { store.rounds(it.id) } else emptyList(),
            recurring = if (profileId != 0L) store.recurringRules(profileId) else emptyList(),
            reminders = if (profileId != 0L) store.reminders(profileId) else emptyList(),
            rates = if (profileId != 0L) store.exchangeRates(profileId) else emptyList(),
            insights = if (profileId != 0L) ai.insightsFor(profileId, "home") else emptyList(),
            lockscreen = _state.value.lockscreen,
            filter = _state.value.filter,
            savedFilters = if (profileId != 0L) store.savedFilters(profileId) else emptyList()
        )
        withContext(Dispatchers.Main) { _state.value = next }
    }

    fun refreshInsights(screen: String) = launch(Dispatchers.IO) {
        val p = _state.value.prefs
        if (p.activeProfileId == 0L) return@launch
        val ai = AssistantEngine(store, accounting, p.baseCurrency, { Gold.pricesOf(store.settings()) })
        val list = ai.insightsFor(p.activeProfileId, screen)
        withContext(Dispatchers.Main) { _state.value = _state.value.copy(insights = list) }
    }

    fun toast(message: String) {
        _state.value = _state.value.copy(toast = message)
    }
    fun clearToast() {
        _state.value = _state.value.copy(toast = null)
    }

    // ---------------------------------------------------------------- onboarding (M1)

    fun completeOnboarding(
        userName: String, profileName: String, accountName: String, currency: String,
        arabic: Boolean, eastern: Boolean, withDemo: Boolean,
        /** M27: the mode chosen in onboarding (defaults to Full, never a surprise) */
        mode: com.abulkhair.wealthlab.domain.modes.InterfaceMode =
            com.abulkhair.wealthlab.domain.modes.InterfaceMode.FULL
    ) =
        launch(Dispatchers.IO) {
            val userId = store.insertUser(User(name = userName.ifBlank { "Me" }, avatarColor = ThemeCatalogue.brandDark.primary, createdAt = System.currentTimeMillis()))
            val profileId = store.insertProfile(Profile(userId = userId, name = profileName.ifBlank { "Personal" }, color = ThemeCatalogue.brandDark.secondary, createdAt = System.currentTimeMillis()))
            accounting.setBaseCurrency(profileId, currency)
            val cats = com.abulkhair.wealthlab.domain.engine.SeedCatalogue.seed(store, profileId)
            store.insertAccount(Account(profileId = profileId, name = accountName.ifBlank { "Cash" }, type = AccountType.CASH, currencyCode = currency, openingBalanceMinor = 0L))
            com.abulkhair.wealthlab.domain.engine.SeedCatalogue.starterTags.forEach { store.insertTag(Tag(profileId = profileId, name = it)) }
            Gold.defaultPrices().forEach { (k, v) -> store.putSetting(Gold.priceKey(k), v.toString()) }
            store.putSetting("baseCurrency", currency)
            if (withDemo) {
                container.seedDemoData()
            }
            container.prefs.setLanguage(if (arabic) "ar" else "en")
            container.prefs.setDigits(if (eastern) "eastern" else "western")
            container.prefs.setBaseCurrency(currency)
            container.prefs.setActiveSpace(userId, profileId)
            container.prefs.setInterfaceMode(profileId, mode)
            container.setActingUser(userId)
            container.prefs.setOnboarding(true, true)
            WidgetRefresh.request(getApplication())
        }

    fun resumeOnboardingStep(step: Int) = launch { container.prefs.setOnboardingStep(step) }

    // ---------------------------------------------------------------- spaces (M5)

    fun switchSpace(userId: Id, profileId: Id) = launch {
        container.prefs.setActiveSpace(userId, profileId)
        toast(if (_state.value.arabic) "تم تغيير المساحة" else "Space switched")
    }

    fun createUser(name: String, color: Long, pin: String?) = launch(Dispatchers.IO) {
        val salt = PinHasher.newSalt()
        val user = User(name = name, avatarColor = color, createdAt = System.currentTimeMillis(),
            pinHash = pin?.takeIf { it.isNotBlank() }?.let { PinHasher.hash(it, salt) },
            pinSalt = pin?.takeIf { it.isNotBlank() }?.let { salt })
        val userId = store.insertUser(user)
        val profileId = store.insertProfile(Profile(userId = userId, name = if (_state.value.arabic) "شخصي" else "Personal",
            color = ThemeCatalogue.brandDark.secondary, createdAt = System.currentTimeMillis()))
        SeedCatalogue.seed(store, profileId)
        SeedCatalogue.starterTags.forEach { store.insertTag(Tag(profileId = profileId, name = it)) }
        store.insertAccount(Account(profileId = profileId, name = if (_state.value.arabic) "نقدي" else "Cash", currencyCode = _state.value.prefs.baseCurrency))
        withContext(Dispatchers.Main) { toast(if (_state.value.arabic) "تم إنشاء المساحة" else "Space created") }
        reload()
    }

    fun createProfile(userId: Id, name: String) = launch(Dispatchers.IO) {
        val profileId = store.insertProfile(Profile(userId = userId, name = name, color = Brand.SKY, createdAt = System.currentTimeMillis()))
        accounting.setBaseCurrency(profileId, _state.value.prefs.baseCurrency)
        SeedCatalogue.seed(store, profileId)
        store.insertAccount(Account(profileId = profileId, name = if (_state.value.arabic) "نقدي" else "Cash", currencyCode = _state.value.prefs.baseCurrency))
        reload()
    }

    /** Profiles of any user (the switcher needs them before switching). */
    suspend fun profilesOf(userId: Id): List<Profile> = withContext(Dispatchers.IO) { store.profilesOf(userId) }

    fun verifyUserPin(userId: Id, pin: String): Boolean {
        val user = _state.value.users.firstOrNull { it.id == userId } ?: return true
        if (!user.hasPin) return true
        return PinHasher.verify(pin, user.pinSalt!!, user.pinHash!!)
    }

    // ---------------------------------------------------------------- settings (M20)

    fun setLanguage(mode: String) = launch { container.prefs.setLanguage(mode) }
    fun setDigits(style: String) = launch { container.prefs.setDigits(style) }
    fun setTheme(id: String) = launch { container.prefs.setTheme(id) }
    fun setBaseCurrency(code: String) = launch { container.prefs.setBaseCurrency(code) }
    fun setHideAmounts(hide: Boolean) = launch { container.prefs.setHideAmounts(hide) }
    fun setHijri(enabled: Boolean) = launch { container.prefs.setHijri(enabled) }
    fun setDashboardSections(sections: List<String>) = launch {
        container.prefs.setDashboardSections(sections.joinToString(","))
    }
    fun setProfileTheme(profileId: Id, themeId: String?) = launch(Dispatchers.IO) {
        store.profile(profileId)?.let { store.updateProfile(it.copy(themeId = themeId)) }
        reload()
    }

    // app lock (M20 / Step 11)
    fun enableAppLock(pin: String) = launch {
        val salt = PinHasher.newSalt()
        container.securePrefs.setAppLock(PinHasher.hash(pin, salt), salt)
        container.prefs.setLock(true)
        toast(if (_state.value.arabic) "تم تفعيل قفل التطبيق" else "App lock enabled")
    }
    fun disableAppLock(pin: String): Boolean {
        val hash = container.securePrefs.appLockHash()
        val salt = container.securePrefs.appLockSalt()
        if (hash == null || salt == null) { launch { container.prefs.setLock(false) }; return true }
        return if (PinHasher.verify(pin, salt, hash)) {
            container.securePrefs.setAppLock(null, null)
            launch { container.prefs.setLock(false) }
            true
        } else false
    }
    fun unlockApp(pin: String): Boolean {
        val hash = container.securePrefs.appLockHash() ?: return true
        val salt = container.securePrefs.appLockSalt() ?: return true
        val ok = PinHasher.verify(pin, salt, hash)
        if (ok) _state.value = _state.value.copy(lockscreen = false)
        return ok
    }
    fun requireLock() {
        if (_state.value.prefs.appLockEnabled && container.securePrefs.hasAppLock()) {
            _state.value = _state.value.copy(lockscreen = true)
        }
    }

    // ---------------------------------------------------------------- ledger (M3)

    fun recordDraft(draft: QuickDraft, onDone: (WriteResult?) -> Unit = {}) = launch(Dispatchers.IO) {
        val result = runCatching {
            accounting.record(
                TxDraft(
                    profileId = draft.let { _state.value.prefs.activeProfileId },
                    accountId = draft.accountId ?: _state.value.accounts.first().id,
                    type = draft.type,
                    amountMinor = draft.amountMinor,
                    categoryId = draft.subCategoryId ?: draft.categoryId,
                    tagNames = draft.tagNames,
                    note = draft.note,
                    dateMillis = draft.dateMillis,
                    goalId = draft.goalId,
                    projectId = draft.projectId,
                    debtId = draft.debtId,
                    goalAllocation = draft.goalId != null && draft.type == TxType.EXPENSE
                )
            )
        }
        withContext(Dispatchers.Main) {
            result.onSuccess {
                toast(if (_state.value.arabic) "تم الحفظ" else "Saved")
                WidgetRefresh.request(getApplication())
            }.onFailure {
                toast(if (_state.value.arabic) "حصلت مشكلة، مفيش حاجة اتسجلت" else "Something went wrong. Nothing was saved.")
            }
            onDone(result.getOrNull())
        }
        reload()
    }

    fun saveTransaction(draft: TxDraft, onDone: (WriteResult?) -> Unit = {}) = launch(Dispatchers.IO) {
        val result = runCatching { accounting.record(draft) }
        withContext(Dispatchers.Main) {
            result.onSuccess { WidgetRefresh.request(getApplication()); toast(if (_state.value.arabic) "تم الحفظ" else "Saved") }
                .onFailure { e -> toast(errorText(e)) }
            onDone(result.getOrNull())
        }
        reload()
    }

    fun editTransaction(id: Id, draft: TxDraft, onDone: (Boolean) -> Unit = {}) = launch(Dispatchers.IO) {
        val result = runCatching { accounting.updateTransaction(id, draft) }
        withContext(Dispatchers.Main) {
            result.onSuccess { toast(if (_state.value.arabic) "تم التعديل" else "Updated") }
                .onFailure { e -> toast(errorText(e)) }
            onDone(result.isSuccess)
        }
        reload()
    }

    fun deleteTransaction(id: Id) = launch(Dispatchers.IO) {
        runCatching { accounting.deleteTransaction(id) }
        withContext(Dispatchers.Main) { toast(if (_state.value.arabic) "تم الحذف" else "Deleted") }
        reload()
    }

    fun errorText(e: Throwable): String {
        val key = (e as? EngineException)?.messageKey ?: "something_wrong"
        return com.abulkhair.wealthlab.core.text.Strings.raw(key, _state.value.arabic)
    }

    fun previewSideEffects(id: Id, draft: TxDraft): List<SideEffect> = runCatching { accounting.previewUpdate(id, draft) }.getOrDefault(emptyList())

    // ---------------------------------------------------------------- accounts / categories

    fun saveAccount(account: Account) = launch(Dispatchers.IO) {
        if (account.id == NO_ID) store.insertAccount(account) else store.updateAccount(account)
        reload()
    }

    fun saveCategory(category: Category) = launch(Dispatchers.IO) {
        if (category.id == NO_ID) store.insertCategory(category) else store.updateCategory(category)
        reload()
    }

    // ---------------------------------------------------------------- budgets, goals, projects

    fun saveBudget(budget: Budget) = launch(Dispatchers.IO) {
        if (budget.id == NO_ID) store.insertBudget(budget) else store.updateBudget(budget)
        reload()
    }
    fun deleteBudget(id: Id) = launch(Dispatchers.IO) {
        store.budget(id)?.let { store.updateBudget(it.copy(archived = true)) }
        reload()
    }
    fun saveGoal(goal: Goal) = launch(Dispatchers.IO) {
        if (goal.id == NO_ID) store.insertGoal(goal) else store.updateGoal(goal)
        reload()
    }
    fun allocateToGoal(goalId: Id, accountId: Id, amountMinor: Long, note: String) = launch(Dispatchers.IO) {
        runCatching { accounting.allocateToGoal(_state.value.prefs.activeProfileId, accountId, goalId, amountMinor, note) }
        withContext(Dispatchers.Main) { toast(if (_state.value.arabic) "تم تخصيص المبلغ" else "Allocated") }
        reload()
    }
    fun saveProject(project: Project) = launch(Dispatchers.IO) {
        if (project.id == NO_ID) store.insertProject(project) else store.updateProject(project)
        reload()
    }

    // ---------------------------------------------------------------- debts / assets / gold

    fun borrow(accountId: Id, amountMinor: Long, counterparty: String, note: String, dueMillis: Long?) =
        launch(Dispatchers.IO) {
            runCatching { accounting.borrow(_state.value.prefs.activeProfileId, accountId, amountMinor, counterparty, note, null, dueMillis) }
            reload()
        }
    fun lend(accountId: Id, amountMinor: Long, counterparty: String, note: String) = launch(Dispatchers.IO) {
        runCatching { accounting.lend(_state.value.prefs.activeProfileId, accountId, amountMinor, counterparty, note) }
        reload()
    }
    fun repayDebt(debtId: Id, accountId: Id, amountMinor: Long, note: String) = launch(Dispatchers.IO) {
        val r = runCatching { accounting.repayDebt(_state.value.prefs.activeProfileId, accountId, debtId, amountMinor, note) }
        withContext(Dispatchers.Main) { r.onFailure { e -> toast(errorText(e)) } }
        reload()
    }
    fun buyGold(accountId: Id, asset: Asset) = launch(Dispatchers.IO) {
        val r = runCatching { accounting.buyGold(_state.value.prefs.activeProfileId, accountId, asset) }
        withContext(Dispatchers.Main) { r.onFailure { e -> toast(errorText(e)) } }
        reload()
    }
    fun sellAsset(assetId: Id, accountId: Id, proceedsMinor: Long) = launch(Dispatchers.IO) {
        runCatching { accounting.sellAsset(_state.value.prefs.activeProfileId, accountId, assetId, proceedsMinor) }
        reload()
    }
    fun saveInvestment(investment: Investment) = launch(Dispatchers.IO) {
        if (investment.id == NO_ID) store.insertInvestment(investment) else store.updateInvestment(investment)
        reload()
    }
    fun setGoldPrice(karat: Int, priceMinor: Long) = launch(Dispatchers.IO) {
        store.putSetting(Gold.priceKey(karat), priceMinor.toString())
        reload()
    }

    // ---------------------------------------------------------------- gameya, recurring, reminders

    fun createGameya(gameya: Gameya, members: List<String>) = launch(Dispatchers.IO) {
        runCatching { accounting.createGameya(gameya, members) }
        reload()
    }
    fun payGameyaRound(roundId: Id, accountId: Id) = launch(Dispatchers.IO) {
        runCatching { accounting.payGameyaContribution(roundId, accountId) }
        reload()
    }
    fun receiveGameyaPayout(roundId: Id, accountId: Id) = launch(Dispatchers.IO) {
        runCatching { accounting.receiveGameyaPayout(roundId, accountId) }
        reload()
    }
    fun saveRecurring(rule: RecurringRule) = launch(Dispatchers.IO) {
        if (rule.id == NO_ID) store.insertRecurringRule(rule) else store.updateRecurringRule(rule)
        reload()
    }
    fun runRecurringNow() = launch(Dispatchers.IO) {
        val p = _state.value.prefs.activeProfileId
        com.abulkhair.wealthlab.domain.recurring.RecurringEngine.runDueForProfile(store, accounting, p, System.currentTimeMillis())
        reload()
    }
    fun saveReminder(reminder: Reminder) = launch(Dispatchers.IO) {
        if (reminder.id == NO_ID) store.insertReminder(reminder) else store.updateReminder(reminder)
        reload()
    }
    fun completeReminder(id: Id) = launch(Dispatchers.IO) {
        val profileId = _state.value.prefs.activeProfileId
        store.reminders(profileId).firstOrNull { it.id == id }?.let { store.updateReminder(it.copy(done = true)) }
        reload()
    }

    // ---------------------------------------------------------------- M25 calendar / M26 tracker / M30 exports

    /** M25: the calendar report engine for the active profile and base currency. */
    fun calendarEngine(): com.abulkhair.wealthlab.domain.engine.CalendarReportEngine =
        com.abulkhair.wealthlab.domain.engine.CalendarReportEngine(store, _state.value.prefs.baseCurrency)

    /** M25: the user's own rolling span (salary-to-salary) from preferences. */
    fun periodSpan(): Pair<java.time.LocalDate, java.time.LocalDate>? {
        val p = _state.value.prefs
        if (p.periodStartEpochDay == 0L || p.periodEndEpochDay == 0L) return null
        return java.time.LocalDate.ofEpochDay(p.periodStartEpochDay) to java.time.LocalDate.ofEpochDay(p.periodEndEpochDay)
    }

    fun setPeriodSpan(startEpochDay: Long, endEpochDay: Long) = launch(Dispatchers.IO) {
        container.prefs.setPeriodSpan(startEpochDay, endEpochDay)
    }

    /** M26: the trail feed. Read-only by construction — there is no write path from the UI. */
    fun trackerFeed(
        filter: com.abulkhair.wealthlab.domain.tracker.TrackerFilter =
            com.abulkhair.wealthlab.domain.tracker.TrackerFilter()
    ): com.abulkhair.wealthlab.domain.tracker.TrackerEngine.FeedPage =
        container.tracker.feed(_state.value.prefs.activeProfileId, filter)

    fun historyFor(module: String, recordId: Id) =
        container.tracker.history(_state.value.prefs.activeProfileId, module, recordId)

    /** M30: schedules + the engine that names/clocks them. */
    fun exportSchedules(): List<com.abulkhair.wealthlab.domain.export.ExportSchedule> =
        store.exportSchedules(_state.value.prefs.activeProfileId)

    fun saveExportSchedule(schedule: com.abulkhair.wealthlab.domain.export.ExportSchedule) = launch(Dispatchers.IO) {
        // the schedule arithmetic lives in one place; the view-model only supplies a clock
        val engine = com.abulkhair.wealthlab.domain.export.ExportScheduler(
            object : com.abulkhair.wealthlab.domain.export.ExportWriter {
                override fun write(folderUri: String, fileName: String, bytes: ByteArray): Long = bytes.size.toLong()
                override fun list(folderUri: String): List<String> = emptyList()
                override fun delete(folderUri: String, fileName: String) {}
            }
        )
        val withNext = schedule.copy(
            nextRunMillis = if (schedule.nextRunMillis == 0L) engine.nextRunAfter(schedule) else schedule.nextRunMillis
        )
        if (withNext.id == NO_ID) store.insertExportSchedule(withNext) else store.updateExportSchedule(withNext)
        toast(if (_state.value.arabic) "تم حفظ الجدولة" else "Schedule saved")
    }

    fun deleteExportSchedule(id: Id) = launch(Dispatchers.IO) {
        store.deleteExportSchedule(id)
        toast(if (_state.value.arabic) "تم حذف الجدولة" else "Schedule deleted")
    }

    fun runExportNow(schedule: com.abulkhair.wealthlab.domain.export.ExportSchedule) = launch(Dispatchers.IO) {
        // the actual write happens in the worker; this records the user's intent and stamps the time
        store.updateExportSchedule(schedule.copy(lastRunMillis = System.currentTimeMillis()))
        toast(if (_state.value.arabic) "بدأ التصدير" else "Export started")
    }

    /** M27: interface mode for the active profile. */
    fun interfaceMode(): com.abulkhair.wealthlab.domain.modes.InterfaceMode =
        _state.value.prefs.interfaceModeFor(_state.value.prefs.activeProfileId)

    fun setInterfaceMode(mode: com.abulkhair.wealthlab.domain.modes.InterfaceMode) = launch(Dispatchers.IO) {
        container.prefs.setInterfaceMode(_state.value.prefs.activeProfileId, mode)
        reload()
    }

    /** notes + saved calculations (M9/M29) */
    fun notes(): List<Note> = store.notes(_state.value.prefs.activeProfileId)

    fun saveNote(n: Note) = launch(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (n.id == NO_ID) store.insertNote(n.copy(createdAt = now, updatedAt = now))
        else store.updateNote(n.copy(updatedAt = now))
        reload()
    }

    fun deleteNote(id: Id) = launch(Dispatchers.IO) { store.deleteNote(id); reload() }

    fun savedCalculations(): List<SavedCalculation> = store.savedCalculations(_state.value.prefs.activeProfileId)

    fun deleteSavedCalculation(id: Id) = launch(Dispatchers.IO) {
        store.deleteSavedCalculation(id)
    }

    fun saveCalculation(expression: String, resultMinor: Long, name: String? = null, linkedType: LinkedType? = null, linkedId: Id? = null) =
        launch(Dispatchers.IO) {
            store.insertSavedCalculation(
                SavedCalculation(
                    profileId = _state.value.prefs.activeProfileId,
                    name = name, expression = expression, resultMinor = resultMinor,
                    currencyCode = _state.value.prefs.baseCurrency,
                    linkedType = linkedType, linkedId = linkedId,
                    createdAt = System.currentTimeMillis()
                )
            )
            reload()
        }

    /** M28 — only the drive flavor can connect; the FOSS build says so instead of failing silently. */
    fun connectDrive() = launch {
        val available = runCatching { com.abulkhair.wealthlab.BuildConfig.DRIVE_ENABLED }.getOrDefault(false)
        toast(
            when {
                available -> if (_state.value.arabic) "المزامنة هتتظبط في إصدار درايف" else "Sync is configured in the drive build"
                else -> if (_state.value.arabic) "إصدار درايف مش مبني في النسخة دي" else "This build has no Drive flavor"
            }
        )
    }

    // ---------------------------------------------------------------- rates

    fun saveRate(rate: ExchangeRate) = launch(Dispatchers.IO) {
        val row = if (rate.updatedAt > 0L) rate else rate.copy(updatedAt = System.currentTimeMillis())
        if (row.id == NO_ID) store.insertExchangeRate(row) else store.updateExchangeRate(row)
        reload()
    }

    fun rates(): List<ExchangeRate> = store.exchangeRates(_state.value.prefs.activeProfileId)

    fun deleteRate(id: Id) = launch(Dispatchers.IO) { store.deleteExchangeRate(id); reload() }

    // ---------------------------------------------------------------- tags, aliases, notes

    fun tags(): List<Tag> = store.tags(_state.value.prefs.activeProfileId)

    fun aliases(): List<AliasRule> = store.aliases(_state.value.prefs.activeProfileId)

    fun saveTag(t: Tag) = launch(Dispatchers.IO) {
        if (t.id == NO_ID) store.insertTag(t) else store.updateTag(t)
        reload()
    }

    fun deleteTag(id: Id) = launch(Dispatchers.IO) { store.deleteTag(id); reload() }

    fun deleteAlias(id: Id) = launch(Dispatchers.IO) { store.deleteAlias(id); reload() }

    // ---------------------------------------------------------------- assistant + quick entry

    fun ask(question: String): Answer = assistant.answer(question, _state.value.prefs.activeProfileId)

    fun parseQuickEntry(text: String): QuickDraft =
        com.abulkhair.wealthlab.domain.assistant.QuickEntry.parse(text, _state.value.prefs.activeProfileId, store, System.currentTimeMillis(), _state.value.prefs.baseCurrency)

    fun learnQuickEntry(draft: QuickDraft, categoryId: Id?, subCategoryId: Id?) = launch(Dispatchers.IO) {
        com.abulkhair.wealthlab.domain.assistant.QuickEntry.learnAlias(store, _state.value.prefs.activeProfileId, draft, categoryId, subCategoryId)
        reload()
    }

    fun proposeAction(text: String) = runCatching { assistant.proposeAction(text, _state.value.prefs.activeProfileId) }.getOrNull()

    // ---------------------------------------------------------------- filters (M24)

    fun setFilter(state: FilterState) { _state.value = _state.value.copy(filter = state) }
    fun toggleFilterValue(field: String, value: String) =
        setFilter(_state.value.filter.toggleValue(field, value))
    fun clearFilter() = setFilter(_state.value.filter.clearAll())

    fun filterEngineFields(): List<String> =
        container.filters.fieldsFor(_state.value.filter.entity)

    fun filterElements(field: String): List<FilterEngine.FilterElement> =
        container.filters.elementsFor(_state.value.prefs.activeProfileId, _state.value.filter.entity, field)

    fun filteredTransactions(): com.abulkhair.wealthlab.domain.filter.FilteredTransactions =
        container.filters.filterTransactions(_state.value.prefs.activeProfileId, _state.value.filter)

    fun filterChips(): List<Pair<String, String>> =
        container.filters.chips(_state.value.prefs.activeProfileId, _state.value.filter)

    fun saveCurrentFilter(name: String) = launch(Dispatchers.IO) {
        val s = _state.value
        val preset = container.filters.savePreset(s.prefs.activeProfileId, s.filter.entity, name, s.filter)
        store.insertSavedFilter(preset)
        reload()
    }
    fun applySavedFilter(preset: SavedFilter) {
        container.filters.loadPreset(preset)?.let { setFilter(it) }
    }

    // ---------------------------------------------------------------- demo data + backup

    fun loadDemo() = launch(Dispatchers.IO) {
        val seeded = container.seedDemoData()
        container.prefs.setActiveSpace(seeded.userId, seeded.profileId)
        container.prefs.setDemoLoaded(true)
        reload()
    }

    fun removeDemo() = launch(Dispatchers.IO) {
        val demoUsers = store.users().filter { it.isDemo }
        demoUsers.forEach { store.deleteUserCascade(it.id) }
        container.prefs.setDemoLoaded(false)
        val remaining = store.users()
        if (remaining.isNotEmpty()) {
            val p = store.profilesOf(remaining.first().id).firstOrNull()
            if (p != null) container.prefs.setActiveSpace(remaining.first().id, p.id) else container.prefs.setActiveSpace(0, 0)
        } else container.prefs.setActiveSpace(0, 0)
        reload()
    }

    /** M18: encrypted backup into the user-chosen SAF folder. No network, no cloud, no SDK. */
    fun backupNow(folderUri: String?, passphrase: String, onResult: (String) -> Unit) = launch(Dispatchers.IO) {
        val result = runCatching {
            val bundle = container.backup.collect()
            val plain = com.abulkhair.wealthlab.data.backup.BackupCodec.encode(bundle)
            val encrypted = com.abulkhair.wealthlab.data.backup.BackupCrypto.encryptText(plain, passphrase.toCharArray())
            val fileName = com.abulkhair.wealthlab.data.backup.BackupRepository.fileName()
            if (folderUri != null) {
                val tree = android.net.Uri.parse(folderUri)
                val docUri = androidx.documentfile.provider.DocumentFile.fromTreeUri(getApplication(), tree)
                    ?.createFile("application/octet-stream", fileName)?.uri
                docUri?.let { uri -> getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(encrypted) } }
            }
            SessionSecrets.backupPassphrase = passphrase
            container.prefs.markBackupNow(System.currentTimeMillis())
            container.prefs.setAutoBackup(true, folderUri)
            fileName
        }
        withContext(Dispatchers.Main) {
            onResult(result.getOrElse { "error" })
            toast(result.fold({ if (_state.value.arabic) "تم عمل نسخة مشفّرة: $it" else "Encrypted backup written: $it" },
                { if (_state.value.arabic) "النسخة الاحتياطية فشلت" else "Backup failed" }))
        }
        reload()
    }

    fun setAutoBackupFolder(uri: String?) = launch {
        container.prefs.setAutoBackup(_state.value.prefs.autoBackupEnabled, uri)
    }

    fun setAutoBackup(enabled: Boolean, folderUri: String?) = launch {
        container.prefs.setAutoBackup(enabled, folderUri)
    }

    /** Reads a backup file the user picked (SAF) and restores it after the passphrase check. */
    fun restoreFromFile(fileName: String, passphrase: String, onResult: (Boolean) -> Unit) = launch(Dispatchers.IO) {
        val ok = runCatching {
            val bytes = readPickedFile(fileName) ?: return@runCatching false
            val plain = com.abulkhair.wealthlab.data.backup.BackupCrypto.decryptText(bytes, passphrase.toCharArray())
            val bundle = com.abulkhair.wealthlab.data.backup.BackupCodec.decode(plain) ?: return@runCatching false
            store.wipeAll()
            container.backup.restore(bundle, _state.value.prefs.baseCurrency)
            true
        }.getOrDefault(false)
        withContext(Dispatchers.Main) {
            toast(if (ok) (if (_state.value.arabic) "تم الاسترجاع" else "Restored") else (if (_state.value.arabic) "كلمة السر غلط أو الملف تالف" else "Wrong passphrase or corrupt file"))
            onResult(ok)
        }
        reload()
    }

    /** Files picked through SAF are copied into app storage once so a restore can retry without re-picking. */
    private fun readPickedFile(name: String): ByteArray? {
        val app = getApplication<Application>()
        val file = java.io.File(app.filesDir, "picked/$name")
        return if (file.exists()) file.readBytes() else null
    }

    fun stashPickedBackup(name: String, bytes: ByteArray): Boolean = runCatching {
        val dir = java.io.File(getApplication<Application>().filesDir, "picked").apply { mkdirs() }
        java.io.File(dir, name).writeBytes(bytes)
        true
    }.getOrDefault(false)

    /** M17 CSV import using the engine's own parser + the profile's categories. */
    fun importCsv(text: String): Int = runCatching {
        val rows = com.abulkhair.wealthlab.data.csv.CsvCodec.preview(text, baseCurrency = _state.value.prefs.baseCurrency)
        var inserted = 0
        rows.forEach { row ->
            if (row.error == null && row.amountMinor > 0) {
                val account = store.accounts(_state.value.prefs.activeProfileId)
                    .firstOrNull { it.name.equals(row.accountName, true) }
                    ?: store.accounts(_state.value.prefs.activeProfileId).firstOrNull()
                if (account != null) {
                    val cat = row.categoryName?.let { name ->
                        store.categories(_state.value.prefs.activeProfileId).firstOrNull {
                            it.name.equals(name, true) || (it.nameAr ?: "").equals(name, true)
                        }
                    }
                    runCatching {
                        accounting.record(
                            TxDraft(
                                profileId = _state.value.prefs.activeProfileId,
                                accountId = account.id,
                                type = row.type,
                                amountMinor = row.amountMinor,
                                currencyCode = row.currency,
                                categoryId = cat?.id,
                                tagNames = row.tags,
                                note = row.note,
                                dateMillis = row.dateMillis
                            )
                        )
                        inserted++
                    }
                }
            }
        }
        reload()
        inserted
    }.getOrDefault(0)

    fun restoreFrom(fileName: String, bytes: ByteArray, passphrase: String, onResult: (Boolean) -> Unit) =
        launch(Dispatchers.IO) {
            val ok = runCatching {
                val plain = com.abulkhair.wealthlab.data.backup.BackupCrypto.decryptText(bytes, passphrase.toCharArray())
                val bundle = com.abulkhair.wealthlab.data.backup.BackupCodec.decode(plain) ?: return@runCatching false
                store.wipeAll()
                container.backup.restore(bundle, _state.value.prefs.baseCurrency)
                true
            }.getOrDefault(false)
            withContext(Dispatchers.Main) {
                toast(if (ok) (if (_state.value.arabic) "تم الاسترجاع" else "Restored") else (if (_state.value.arabic) "كلمة السر غلط أو الملف تالف" else "Wrong passphrase or corrupt file"))
                onResult(ok)
            }
            reload()
        }

    // ---------------------------------------------------------------- reports (M7) + gold prices

    /** Gold prices are user-entered settings, never fetched (Section 7). */
    fun goldPricesNow(): Map<Int, Long> = Gold.pricesOf(runCatching { store.settings() }.getOrDefault(emptyMap()))

    fun periodSummary(range: LongRange): com.abulkhair.wealthlab.domain.engine.ReportEngine.PeriodSummary =
        com.abulkhair.wealthlab.domain.engine.ReportEngine(store, _state.value.prefs.baseCurrency).periodSummary(_state.value.prefs.activeProfileId, range)

    fun monthlyTrend(months: Int): List<com.abulkhair.wealthlab.domain.engine.ReportEngine.PeriodSummary> =
        com.abulkhair.wealthlab.domain.engine.ReportEngine(store, _state.value.prefs.baseCurrency).monthlyTrend(_state.value.prefs.activeProfileId, months)

    fun spendByMainCategory(range: LongRange): List<com.abulkhair.wealthlab.domain.engine.ReportEngine.CategoryTotal> =
        com.abulkhair.wealthlab.domain.engine.ReportEngine(store, _state.value.prefs.baseCurrency).spendByMainCategory(_state.value.prefs.activeProfileId, range)

    fun bucketTotals(range: LongRange): Map<com.abulkhair.wealthlab.domain.model.ReportBucket, Long> =
        com.abulkhair.wealthlab.domain.engine.ReportEngine(store, _state.value.prefs.baseCurrency).totalsByBucket(_state.value.prefs.activeProfileId, range)

    fun transactionsIn(range: LongRange, categoryId: Id? = null): List<Transaction> {
        val engine = com.abulkhair.wealthlab.domain.engine.ReportEngine(store, _state.value.prefs.baseCurrency)
        val p = _state.value.prefs.activeProfileId
        return if (categoryId == null) engine.inRange(p, range) else engine.transactionsForCategory(p, range, categoryId)
    }

    // ---------------------------------------------------------------- export

    fun spendForCategory(range: LongRange, categoryId: Id): Long =
        com.abulkhair.wealthlab.domain.engine.ReportEngine(store, _state.value.prefs.baseCurrency)
            .spendForCategory(_state.value.prefs.activeProfileId, range, categoryId)

    fun projectPL(projectId: Id): Pair<Long, Long> =
        com.abulkhair.wealthlab.domain.engine.ReportEngine(store, _state.value.prefs.baseCurrency)
            .projectPL(_state.value.prefs.activeProfileId, projectId)

    /** What deleting this transaction will reverse (R13) — shown before the confirm dialog. */
    fun deletePreview(id: Id): List<SideEffect> = runCatching {
        val t = store.transaction(id) ?: return@runCatching emptyList()
        val out = mutableListOf<SideEffect>()
        out += SideEffect(
            "preview_balance",
            store.account(t.accountId)?.name ?: "-",
            accountBalanceText(t.accountId, t.currencyCode)
        )
        t.debtId?.let { debtId ->
            store.debt(debtId)?.let { d ->
                out += SideEffect("preview_debt_remaining", Money.format(d.remainingMinor, d.currencyCode),
                    Money.format(d.remainingMinor + t.amountMinor, d.currencyCode))
            }
        }
        if (t.goalAllocation && t.goalId != null) {
            store.goal(t.goalId)?.let { g ->
                out += SideEffect("preview_goal_saved", Money.format(g.savedMinor, _state.value.prefs.baseCurrency),
                    Money.format((g.savedMinor - t.amountMinor).coerceAtLeast(0L), _state.value.prefs.baseCurrency))
            }
        }
        if (t.type == com.abulkhair.wealthlab.domain.model.TxType.ASSET_SALE && t.assetId != null) {
            store.asset(t.assetId)?.let { a ->
                out += SideEffect("preview_asset_state", a.name, com.abulkhair.wealthlab.core.text.Strings.raw("reopened", _state.value.arabic))
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun accountBalanceText(accountId: Id, currency: String): String {
        val balances = _state.value.snapshot?.accountBalances ?: emptyMap()
        return Money.format(balances[accountId] ?: 0L, currency)
    }

    fun profileCountOf(userId: Id): Int = runCatching { store.profilesOf(userId).size }.getOrDefault(0)

    /** Profiles of a user, cached synchronously for the spaces screen (refreshed on every reload). */
    fun profilesOfCached(userId: Id): List<Profile> =
        runCatching { kotlinx.coroutines.runBlocking { store.profilesOf(userId) } }.getOrDefault(emptyList())

    fun csvExport(): String = com.abulkhair.wealthlab.data.csv.CsvCodec.export(store, _state.value.prefs.activeProfileId)
    fun reportSummary(range: LongRange): String = com.abulkhair.wealthlab.data.csv.ReportText.summary(
        store, _state.value.prefs.activeProfileId, range, _state.value.prefs.baseCurrency, _state.value.arabic
    )
}
