package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal

/**
 * Pure in-memory implementation of [AccountingStore].
 * Used by the unit-test suite, the demo seeder's dry runs and dashboard previews.
 * Every mutation happens inside [atomic] so tests exercise the same rollback semantics as Room.
 */
class InMemoryAccountingStore : AccountingStore {

    private val users = linkedMapOf<Id, User>()
    private val profiles = linkedMapOf<Id, Profile>()
    private val accountRows = linkedMapOf<Id, Account>()
    private val categoryRows = linkedMapOf<Id, Category>()
    private val tagRows = linkedMapOf<Id, Tag>()
    private val txnRows = linkedMapOf<Id, Transaction>()
    private val txnTagRows = mutableMapOf<Id, MutableList<Id>>() // transactionId -> tagIds
    private val txnsByProfile = mutableMapOf<Id, MutableList<Id>>() // profileId -> transactionIds
    private val debtRows = linkedMapOf<Id, Debt>()
    private val assetRows = linkedMapOf<Id, Asset>()
    private val investmentRows = linkedMapOf<Id, Investment>()
    private val goalRows = linkedMapOf<Id, Goal>()
    private val budgetRows = linkedMapOf<Id, Budget>()
    private val projectRows = linkedMapOf<Id, Project>()
    private val gameyaRows = linkedMapOf<Id, Gameya>()
    private val roundRows = linkedMapOf<Id, GameyaRound>()
    private val recurringRows = linkedMapOf<Id, RecurringRule>()
    private val reminderRows = linkedMapOf<Id, Reminder>()
    private val rateRows = linkedMapOf<Id, ExchangeRate>()
    private val aliasRows = linkedMapOf<Id, AliasRule>()
    private val noteRows = linkedMapOf<Id, Note>()
    private val calcRows = linkedMapOf<Id, SavedCalculation>()
    private val scheduleRows = linkedMapOf<Id, com.abulkhair.wealthlab.domain.export.ExportSchedule>()
    private val attachmentRows = mutableListOf<Attachment>()

    private var seq = 1L
    private var depth = 0
    private var tracking = false
    private val undoLog = ArrayList<() -> Unit>()

    /** Records how to revert one map write, so a failed atomic block rolls back exactly. */
    private fun <K, V> put(map: MutableMap<K, V>, key: K, value: V) {
        if (tracking) {
            val had = map.containsKey(key)
            val old = map[key]
            undoLog += { if (had) map[key] = old as V else map.remove(key) }
        }
        map[key] = value
    }

    private fun <K, V> removeKey(map: MutableMap<K, V>, key: K) {
        if (tracking && map.containsKey(key)) {
            val old = map[key]
            undoLog += { map[key] = old as V }
        }
        map.remove(key)
    }

    override fun <T> atomic(block: () -> T): T {
        if (depth > 0) return block() // already inside a transaction
        tracking = true
        depth++
        try {
            val r = block()
            depth--
            tracking = false
            undoLog.clear()
            return r
        } catch (e: Throwable) {
            depth--
            tracking = false
            for (i in undoLog.indices.reversed()) undoLog[i]()
            undoLog.clear()
            throw e
        }
    }

    private fun next(): Id = seq++

    // ---------- users/profiles (not profile-scoped) ----------
    fun users(): List<User> = users.values.sortedBy { it.id }
    fun user(id: Id): User? = users[id]
    fun profilesOf(userId: Id): List<Profile> = profiles.values.filter { it.userId == userId }.sortedBy { it.id }
    fun deleteUserCascade(userId: Id) = atomic {
        profilesOf(userId).forEach { deleteProfileCascade(it.id) }
        removeKey(users, userId)
    }

    fun deleteProfileCascade(profileId: Id) = atomic {
        txnRows.values.filter { it.profileId == profileId }.forEach { deleteTransaction(it.id) }
        accountRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(accountRows::remove)
        categoryRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(categoryRows::remove)
        tagRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(tagRows::remove)
        debtRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(debtRows::remove)
        assetRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(assetRows::remove)
        investmentRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(investmentRows::remove)
        goalRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(goalRows::remove)
        budgetRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(budgetRows::remove)
        projectRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(projectRows::remove)
        roundRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(roundRows::remove)
        gameyaRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(gameyaRows::remove)
        recurringRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(recurringRows::remove)
        reminderRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(reminderRows::remove)
        rateRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(rateRows::remove)
        aliasRows.values.filter { it.profileId == profileId }.map { it.id }.forEach(aliasRows::remove)
        removeKey(profiles, profileId)
        removeKey(txnsByProfile, profileId)
    }

    override fun insertUser(u: User): Id { val id = if (u.id == NO_ID) next() else u.id; put(users, id, u.copy(id = id)); return id }
    override fun insertProfile(p: Profile): Id { val id = if (p.id == NO_ID) next() else p.id; put(profiles, id, p.copy(id = id)); return id }
    override fun profile(profileId: Id): Profile? = profiles[profileId]

    // ---------- reads ----------
    override fun accounts(profileId: Id) = accountRows.values.filter { it.profileId == profileId }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
    override fun account(id: Id) = accountRows[id]
    override fun categories(profileId: Id) = categoryRows.values.filter { it.profileId == profileId }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
    override fun category(id: Id) = categoryRows[id]
    override fun tags(profileId: Id) = tagRows.values.filter { it.profileId == profileId }.sortedBy { it.name }
    override fun transactions(profileId: Id): List<Transaction> {
        val ids = txnsByProfile[profileId] ?: emptyList()
        val out = ArrayList<Transaction>(ids.size)
        ids.forEach { id -> txnRows[id]?.let { out.add(it.copy(tagIds = txnTagRows[id]?.toList() ?: emptyList())) } }
        out.sortWith(compareByDescending<Transaction> { it.dateMillis }.thenByDescending { it.id })
        return out
    }
    override fun transactionsFor(accountId: Id) = txnRows.values
        .filter { it.accountId == accountId || it.transferAccountId == accountId }
        .map { it.copy(tagIds = txnTagRows[it.id]?.toList() ?: emptyList()) }
        .sortedWith(compareByDescending<Transaction> { it.dateMillis }.thenByDescending { it.id })
    override fun transaction(id: Id) = txnRows[id]?.copy(tagIds = txnTagRows[id]?.toList() ?: emptyList())
    override fun debts(profileId: Id) = debtRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun debt(id: Id) = debtRows[id]
    override fun assets(profileId: Id) = assetRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun asset(id: Id) = assetRows[id]
    override fun investments(profileId: Id) = investmentRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun investment(id: Id) = investmentRows[id]
    override fun goals(profileId: Id) = goalRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun goal(id: Id) = goalRows[id]
    override fun budgets(profileId: Id) = budgetRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun budget(id: Id) = budgetRows[id]
    override fun projects(profileId: Id) = projectRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun project(id: Id) = projectRows[id]
    override fun gameyas(profileId: Id) = gameyaRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun gameya(id: Id) = gameyaRows[id]
    override fun rounds(gameyaId: Id) = roundRows.values.filter { it.gameyaId == gameyaId }.sortedBy { it.index }
    override fun round(id: Id) = roundRows[id]
    override fun recurringRules(profileId: Id) = recurringRows.values.filter { it.profileId == profileId }.sortedBy { it.nextRunMillis }
    override fun reminders(profileId: Id) = reminderRows.values.filter { it.profileId == profileId }.sortedBy { it.triggerMillis }
    override fun exchangeRates(profileId: Id) = rateRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun aliases(profileId: Id) = aliasRows.values.filter { it.profileId == profileId }.sortedBy { it.id }

    fun attachmentsFor(transactionId: Id) = attachmentRows.filter { it.transactionId == transactionId }
    fun addAttachment(a: Attachment): Id { val id = next(); attachmentRows += a.copy(id = id); return id }

    // ---------- writes ----------
    override fun insertAccount(a: Account): Id { val id = if (a.id == NO_ID) next() else a.id; put(accountRows, id, a.copy(id = id)); return id }
    override fun updateAccount(a: Account) { put(accountRows, a.id, a) }
    override fun insertCategory(c: Category): Id { val id = if (c.id == NO_ID) next() else c.id; put(categoryRows, id, c.copy(id = id)); return id }
    override fun updateCategory(c: Category) { put(categoryRows, c.id, c) }
    override fun insertTag(t: Tag): Id { val id = if (t.id == NO_ID) next() else t.id; put(tagRows, id, t.copy(id = id)); return id }
    override fun updateTag(t: Tag) { put(tagRows, t.id, t) }
    override fun deleteTag(id: Id) { tagRows.remove(id) }

    fun findTagByName(profileId: Id, name: String): Tag? =
        tagRows.values.firstOrNull { it.profileId == profileId && it.name.equals(name.trim(), ignoreCase = true) }

    override fun insertTransaction(t: Transaction): Id {
        val id = if (t.id == NO_ID) next() else t.id
        put(txnRows, id, t.copy(id = id, tagIds = emptyList()))
        put(txnTagRows, id, t.tagIds.toMutableList())
        val list = txnsByProfile.getOrPut(t.profileId) { mutableListOf() }
        val copied = list.toMutableList()
        undoLog += { txnsByProfile[t.profileId] = copied }
        if (!list.contains(id)) list.add(id)
        return id
    }

    override fun updateTransaction(t: Transaction) {
        put(txnRows, t.id, t.copy(tagIds = emptyList()))
        put(txnTagRows, t.id, t.tagIds.toMutableList())
    }

    override fun deleteTransaction(id: Id) {
        val profileId = txnRows[id]?.profileId
        removeKey(txnRows, id); removeKey(txnTagRows, id)
        if (profileId != null) txnsByProfile[profileId]?.remove(id)
        attachmentRows.removeAll { it.transactionId == id }
    }
    override fun insertDebt(d: Debt): Id { val id = if (d.id == NO_ID) next() else d.id; put(debtRows, id, d.copy(id = id)); return id }
    override fun updateDebt(d: Debt) { put(debtRows, d.id, d) }
    override fun insertAsset(a: Asset): Id { val id = if (a.id == NO_ID) next() else a.id; put(assetRows, id, a.copy(id = id)); return id }
    override fun updateAsset(a: Asset) { put(assetRows, a.id, a) }
    override fun insertInvestment(i: Investment): Id { val id = if (i.id == NO_ID) next() else i.id; put(investmentRows, id, i.copy(id = id)); return id }
    override fun updateInvestment(i: Investment) { put(investmentRows, i.id, i) }
    override fun insertGoal(g: Goal): Id { val id = if (g.id == NO_ID) next() else g.id; put(goalRows, id, g.copy(id = id)); return id }
    override fun updateGoal(g: Goal) { put(goalRows, g.id, g) }
    override fun insertBudget(b: Budget): Id { val id = if (b.id == NO_ID) next() else b.id; put(budgetRows, id, b.copy(id = id)); return id }
    override fun updateBudget(b: Budget) { put(budgetRows, b.id, b) }
    override fun insertProject(p: Project): Id { val id = if (p.id == NO_ID) next() else p.id; put(projectRows, id, p.copy(id = id)); return id }
    override fun updateProject(p: Project) { put(projectRows, p.id, p) }
    override fun insertGameya(g: Gameya): Id { val id = if (g.id == NO_ID) next() else g.id; put(gameyaRows, id, g.copy(id = id)); return id }
    override fun updateGameya(g: Gameya) { put(gameyaRows, g.id, g) }
    override fun insertRound(r: GameyaRound): Id { val id = if (r.id == NO_ID) next() else r.id; put(roundRows, id, r.copy(id = id)); return id }
    override fun updateRound(r: GameyaRound) { put(roundRows, r.id, r) }
    override fun insertRecurringRule(r: RecurringRule): Id { val id = if (r.id == NO_ID) next() else r.id; put(recurringRows, id, r.copy(id = id)); return id }
    override fun updateRecurringRule(r: RecurringRule) { put(recurringRows, r.id, r) }
    override fun insertReminder(r: Reminder): Id { val id = if (r.id == NO_ID) next() else r.id; put(reminderRows, id, r.copy(id = id)); return id }
    override fun updateReminder(r: Reminder) { put(reminderRows, r.id, r) }
    override fun insertExchangeRate(r: ExchangeRate): Id { val id = if (r.id == NO_ID) next() else r.id; put(rateRows, id, r.copy(id = id)); return id }
    override fun updateExchangeRate(r: ExchangeRate) { put(rateRows, r.id, r) }
    override fun deleteExchangeRate(id: Id) { rateRows.remove(id) }
    override fun insertAlias(a: AliasRule): Id { val id = if (a.id == NO_ID) next() else a.id; put(aliasRows, id, a.copy(id = id)); return id }
    override fun updateAlias(a: AliasRule) { put(aliasRows, a.id, a) }
    override fun deleteAlias(id: Id) { aliasRows.remove(id) }

    // ---------- notes, saved calculations, export schedules ----------
    override fun notes(profileId: Id): List<Note> =
        noteRows.values.filter { it.profileId == profileId }.sortedWith(compareByDescending<Note> { it.updatedAt }.thenByDescending { it.id })
    override fun notesFor(profileId: Id, linkedType: LinkedType, linkedId: Id): List<Note> =
        notes(profileId).filter { it.linkedType == linkedType && it.linkedId == linkedId }
    override fun insertNote(n: Note): Id { val id = if (n.id == NO_ID) next() else n.id; put(noteRows, id, n.copy(id = id)); return id }
    override fun updateNote(n: Note) { put(noteRows, n.id, n) }
    override fun deleteNote(id: Id) { noteRows.remove(id) }

    override fun savedCalculations(profileId: Id): List<SavedCalculation> =
        calcRows.values.filter { it.profileId == profileId }.sortedWith(compareByDescending<SavedCalculation> { it.createdAt }.thenByDescending { it.id })
    override fun insertSavedCalculation(c: SavedCalculation): Id {
        val id = if (c.id == NO_ID) next() else c.id; put(calcRows, id, c.copy(id = id)); return id
    }
    override fun deleteSavedCalculation(id: Id) { calcRows.remove(id) }

    override fun exportSchedules(profileId: Id): List<com.abulkhair.wealthlab.domain.export.ExportSchedule> =
        scheduleRows.values.filter { it.profileId == profileId }.sortedBy { it.id }
    override fun insertExportSchedule(s: com.abulkhair.wealthlab.domain.export.ExportSchedule): Id {
        val id = if (s.id == NO_ID) next() else s.id; put(scheduleRows, id, s.copy(id = id)); return id
    }
    override fun updateExportSchedule(s: com.abulkhair.wealthlab.domain.export.ExportSchedule) { put(scheduleRows, s.id, s) }
    override fun deleteExportSchedule(id: Id) { scheduleRows.remove(id) }

    // ---------- helpers used by tests and the seeder ----------
    fun createProfile(userName: String, profileName: String, baseCurrency: String = "EGP"): Profile {
        val uid = insertUser(User(name = userName, avatarColor = 0xFF216A85, createdAt = 0L))
        val pid = insertProfile(Profile(userId = uid, name = profileName, color = 0xFF65A7C2, createdAt = 0L))
        return profile(pid)!!
    }

    fun accountBalances(profileId: Id, baseCurrency: String = "EGP"): Map<Id, Long> {
        val result = mutableMapOf<Id, Long>()
        accounts(profileId).forEach { acc -> result[acc.id] = acc.openingBalanceMinor }
        transactions(profileId).forEach { t ->
            val amt = t.baseMinor(baseCurrency)
            val add = if (t.type.isOutflow) -amt else amt
            result[t.accountId] = (result[t.accountId] ?: 0L) + add
            t.transferAccountId?.let { dest -> result[dest] = (result[dest] ?: 0L) + amt }
        }
        return result
    }

    fun defaultRate(from: String, base: String, profileId: Id): BigDecimal {
        if (from.equals(base, ignoreCase = true)) return BigDecimal.ONE
        val direct = exchangeRates(profileId).firstOrNull { it.fromCode.equals(from, true) && it.toCode.equals(base, true) }
        if (direct != null) return direct.rate
        val inverse = exchangeRates(profileId).firstOrNull { it.fromCode.equals(base, true) && it.toCode.equals(from, true) }
        if (inverse != null && inverse.rate.signum() != 0) return BigDecimal.ONE.divide(inverse.rate, 10, java.math.RoundingMode.HALF_UP)
        return BigDecimal.ONE
    }
}
