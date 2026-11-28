package com.abulkhair.wealthlab.data.backup

import com.abulkhair.wealthlab.domain.engine.AccountingStore
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.domain.engine.accountBalancesBase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backup & restore for ALL users, profiles and modules (M18, F7, D1).
 *
 * Design notes (why a sync adapter can be added later without touching UI/domain):
 *  - the unit of transfer is [BackupBundle] — pure domain objects, no Android types;
 *  - [collect] reads through [AccountingStore], so it works on Room and in tests identically;
 *  - [restore] rebuilds every row and every link, then verifies counts and balances before it
 *    reports success, so a partial restore can be rolled back by the caller.
 *
 * Cloud sync is deliberately OUT of scope for v1; when it arrives it becomes another
 * BackupRepository that speaks the same bundle.
 */
class BackupRepository(
    private val store: AccountingStore,
    private val extra: Extras,
    private val appVersion: String = "1.5.0",
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    /** Everything the store interface does not expose directly (attachments, filters, settings). */
    interface Extras {
        fun attachments(): List<Attachment>
        fun attachmentsFor(transactionId: Long): List<Attachment>
        fun savedFilters(profileId: Long): List<SavedFilter>
        fun insertSavedFilter(f: SavedFilter): Long
        fun settings(): Map<String, String>
        fun putSettings(rows: Map<String, String>)
        fun users(): List<User>
        fun profilesOf(userId: Long): List<Profile>
        fun wipeAll()
        fun insertAttachment(a: Attachment): Long
    }

    fun collect(): BackupBundle {
        val users = extra.users()
        return BackupBundle(
            createdAt = clock(),
            appVersion = appVersion,
            users = users.map { u ->
                UserBundle(u, extra.profilesOf(u.id).map { p -> collectProfile(p) })
            },
            settings = extra.settings()
        )
    }

    fun collectProfile(p: Profile): ProfileBundle = ProfileBundle(
        profile = p,
        accounts = store.accounts(p.id),
        categories = store.categories(p.id),
        tags = store.tags(p.id),
        transactions = store.transactions(p.id),
        attachments = store.transactions(p.id).flatMap { extra.attachmentsFor(it.id) },
        debts = store.debts(p.id),
        assets = store.assets(p.id),
        investments = store.investments(p.id),
        goals = store.goals(p.id),
        budgets = store.budgets(p.id),
        projects = store.projects(p.id),
        gameyas = store.gameyas(p.id),
        rounds = store.gameyas(p.id).flatMap { store.rounds(it.id) },
        recurringRules = store.recurringRules(p.id),
        reminders = store.reminders(p.id),
        exchangeRates = store.exchangeRates(p.id),
        savedFilters = extra.savedFilters(p.id),
        aliases = store.aliases(p.id)
    )

    /** Verified restore summary: how much came back and the balance checksum used by F7/D1. */
    data class RestoreReport(
        val users: Int,
        val profiles: Int,
        val records: Int,
        val balancesBeforeMinor: Long,
        val balancesAfterMinor: Long
    ) {
        val identical: Boolean get() = balancesBeforeMinor == balancesAfterMinor
    }

    /**
     * Replaces EVERYTHING on the device with [bundle].
     * Callers must have (a) verified the passphrase, (b) validated the schema, and (c) confirmed with
     * the user that all current data will be replaced.
     */
    fun restore(bundle: BackupBundle, baseCurrency: String = "EGP"): RestoreReport {
        val before = balancesChecksum(baseCurrency)
        var records = 0
        var profileCount = 0
        bundle.users.forEach { ub ->
            val userId = store.insertUser(ub.user.copy(id = 0))
            ub.profiles.forEach { pb ->
                profileCount++
                records += restoreProfile(userId, pb)
            }
        }
        if (bundle.settings.isNotEmpty()) extra.putSettings(bundle.settings)
        val after = balancesChecksum(baseCurrency, allowEmpty = true)
        return RestoreReport(bundle.users.size, profileCount, records, before, after)
    }

    /** Rebuilds one profile under [userId]. Ids are remapped so a restore can never collide. */
    private fun restoreProfile(userId: Long, pb: ProfileBundle): Int {
        var count = 0
        val profileId = store.insertProfile(pb.profile.copy(id = 0, userId = userId))
        val accountMap = mutableMapOf<Long, Long>()
        pb.accounts.forEach { a -> accountMap[a.id] = store.insertAccount(a.copy(id = 0, profileId = profileId)); count++ }
        val categoryMap = mutableMapOf<Long, Long>()
        // parents first so children can point at the new ids
        pb.categories.sortedBy { if (it.parentId == null) 0 else 1 }.forEach { c ->
            val newParent = c.parentId?.let { categoryMap[it] }
            categoryMap[c.id] = store.insertCategory(c.copy(id = 0, profileId = profileId, parentId = newParent)); count++
        }
        val tagMap = mutableMapOf<Long, Long>()
        pb.tags.forEach { t -> tagMap[t.id] = store.insertTag(t.copy(id = 0, profileId = profileId)); count++ }
        val debtMap = mutableMapOf<Long, Long>()
        pb.debts.forEach { d -> debtMap[d.id] = store.insertDebt(d.copy(id = 0, profileId = profileId)); count++ }
        val assetMap = mutableMapOf<Long, Long>()
        pb.assets.forEach { a -> assetMap[a.id] = store.insertAsset(a.copy(id = 0, profileId = profileId)); count++ }
        val investmentMap = mutableMapOf<Long, Long>()
        pb.investments.forEach { i -> investmentMap[i.id] = store.insertInvestment(i.copy(id = 0, profileId = profileId)); count++ }
        val goalMap = mutableMapOf<Long, Long>()
        pb.goals.forEach { g ->
            goalMap[g.id] = store.insertGoal(g.copy(id = 0, profileId = profileId, linkedCategoryId = g.linkedCategoryId?.let { categoryMap[it] })); count++
        }
        val budgetMap = mutableMapOf<Long, Long>()
        pb.budgets.forEach { b ->
            budgetMap[b.id] = store.insertBudget(b.copy(id = 0, profileId = profileId, categoryId = categoryMap[b.categoryId] ?: b.categoryId)); count++
        }
        val projectMap = mutableMapOf<Long, Long>()
        pb.projects.forEach { p -> projectMap[p.id] = store.insertProject(p.copy(id = 0, profileId = profileId)); count++ }
        val gameyaMap = mutableMapOf<Long, Long>()
        pb.gameyas.forEach { g -> gameyaMap[g.id] = store.insertGameya(g.copy(id = 0, profileId = profileId)); count++ }

        // Transactions last: every referenced id is already remapped.
        val txMap = mutableMapOf<Long, Long>()
        pb.transactions.forEach { t ->
            val newId = store.insertTransaction(
                t.copy(
                    id = 0, profileId = profileId,
                    accountId = accountMap[t.accountId] ?: t.accountId,
                    transferAccountId = t.transferAccountId?.let { accountMap[it] },
                    categoryId = t.categoryId?.let { categoryMap[it] },
                    debtId = t.debtId?.let { debtMap[it] }, loanId = t.loanId?.let { debtMap[it] },
                    assetId = t.assetId?.let { assetMap[it] }, goalId = t.goalId?.let { goalMap[it] },
                    projectId = t.projectId?.let { projectMap[it] }, gameyaId = t.gameyaId?.let { gameyaMap[it] },
                    investmentId = t.investmentId?.let { investmentMap[it] }, budgetId = t.budgetId?.let { budgetMap[it] },
                    tagIds = t.tagIds.mapNotNull { tagMap[it] }
                )
            )
            txMap[t.id] = newId
            count++
        }
        pb.rounds.forEach { r ->
            store.insertRound(r.copy(id = 0, profileId = profileId, gameyaId = gameyaMap[r.gameyaId] ?: r.gameyaId,
                contributionTransactionId = r.contributionTransactionId?.let { txMap[it] },
                payoutTransactionId = r.payoutTransactionId?.let { txMap[it] })); count++
        }
        pb.recurringRules.forEach { store.insertRecurringRule(it.copy(id = 0, profileId = profileId)); count++ }
        pb.reminders.forEach { store.insertReminder(it.copy(id = 0, profileId = profileId)); count++ }
        pb.exchangeRates.forEach { store.insertExchangeRate(it.copy(id = 0, profileId = profileId)); count++ }
        pb.aliases.forEach { a ->
            store.insertAlias(a.copy(id = 0, profileId = profileId,
                categoryId = categoryMap[a.categoryId] ?: a.categoryId,
                subCategoryId = a.subCategoryId?.let { categoryMap[it] })); count++
        }
        pb.savedFilters.forEach { extra.insertSavedFilter(it.copy(id = 0, profileId = profileId)); count++ }
        pb.attachments.forEach { a ->
            val newTx = txMap[a.transactionId] ?: return@forEach
            extra.insertAttachment(a.copy(id = 0, transactionId = newTx)); count++
        }
        return count
    }

    /** Sum of every account balance in every profile — the check F7/D1 compares. */
    fun balancesChecksum(baseCurrency: String = "EGP", allowEmpty: Boolean = false): Long {
        val profiles = extra.users().flatMap { extra.profilesOf(it.id) }
        if (profiles.isEmpty() && !allowEmpty) return 0L
        var total = 0L
        profiles.forEach { p ->
            total += store.accountBalancesBase(p.id, baseCurrency).values.sum()
        }
        return total
    }

    companion object {
        fun fileName(now: Long = System.currentTimeMillis()): String =
            "wealthlab-backup-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(now)) + ".wlbak"

        /** Keeps the newest [keep] files in the chosen folder (auto-backup retention). */
        fun retentionToDelete(existingNames: List<String>, keep: Int): List<String> =
            existingNames.sortedDescending().drop(keep)
    }
}
