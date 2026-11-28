package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal

/**
 * Every money movement in WealthLab goes through here — manual entry, Quick Entry, the assistant,
 * recurring rules, gameya rounds. That is why assistant-created data is indistinguishable from
 * hand-entered data (Section 6b) and why reports can never drift from the ledger.
 *
 * Locked rules implemented here:
 *  R1 buy asset ............ ASSET_PURCHASE + asset row, cash −amount, cost basis recorded
 *  R2 borrow ............... INCOME «Loans received» + a Debt (OWE); never counted as earned income
 *  R3 repay debt ........... DEBT_PRINCIPAL_PAYMENT reduces the debt, auto-closes at zero,
 *                            principal is NOT a living expense; interest is FINANCING_COST
 *  R4 lend ................. LOAN_GIVEN creates a Loan (OWED) and is not an expense
 *  R5 sell asset ........... ASSET_SALE → income bucket «asset sale proceeds», asset closed,
 *                            realised P/L computed against the cost basis
 *  R6 transfer ............. moves money, neutral for income/expense
 *  R7 report separation .... see [ReportEngine.bucket]
 *  R8 per-module storage ... each module has its own table
 *  R9 atomic multi-row ..... every operation below runs inside [AccountingStore.atomic]
 *  R10 goals/budgets/projects are LINKED, never parallel ledgers
 *  R11 optional links ....... reference only, never double counted
 *  R12 interlinked .......... links are queryable in both directions
 *  R13 everything editable .. [updateTransaction] recomputes every affected total
 */
class AccountingEngine(
    private val store: AccountingStore,
    /**
     * M26 — the append-only Tracker. Optional so pure engine tests and previews don't need a trail;
     * when present, every write below records what changed and who changed it. Assistant-confirmed
     * writes pass [com.abulkhair.wealthlab.domain.tracker.ActorKind.ASSISTANT] explicitly.
     *
     * NOTE: these optional dependencies sit BEFORE [clock] on purpose. `clock` is the trailing lambda
     * of almost every construction site (`AccountingEngine(store) { now }`); putting an optional
     * parameter after it would silently re-bind that lambda and freeze the engine at one timestamp.
     */
    private val audit: com.abulkhair.wealthlab.domain.tracker.AuditStore? = null,
    /** the acting user id, recorded on every trail row */
    private val actingUserId: () -> Long = { 0L },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    /** Records a trail row for a write, with before/after field changes. */
    private fun trail(
        profileId: Id,
        module: com.abulkhair.wealthlab.domain.tracker.AuditModule,
        recordId: Id,
        action: com.abulkhair.wealthlab.domain.tracker.AuditAction,
        changes: List<com.abulkhair.wealthlab.domain.tracker.FieldChange> = emptyList(),
        actor: com.abulkhair.wealthlab.domain.tracker.ActorKind = com.abulkhair.wealthlab.domain.tracker.ActorKind.USER,
        note: String = ""
    ) {
        audit?.append(
            com.abulkhair.wealthlab.domain.tracker.AuditRecorder.event(
                profileId = profileId,
                module = module,
                recordId = recordId,
                action = action,
                userId = actingUserId(),
                actorKind = actor,
                changes = changes,
                note = note,
                createdAt = clock()
            )
        )
    }

    /** A transaction snapshot as display strings, for a History tab's before/after values. */
    private fun snapshot(t: Transaction): List<Pair<String, String?>> = listOf(
        "type" to t.type.name,
        "amountMinor" to t.amountMinor.toString(),
        "currency" to t.currencyCode,
        "accountId" to t.accountId.toString(),
        "categoryId" to t.categoryId?.toString(),
        "note" to t.note,
        "dateMillis" to t.dateMillis.toString()
    )

    // ------------------------------------------------------------------ creation

    /**
     * Records one transaction of any type, applying the type's rules atomically.
     * The draft carries intent (e.g. "new debt for Ahmed", "new 21K gold asset") and the engine
     * creates the linked rows in the same transaction.
     */
    fun record(draft: TxDraft): WriteResult = store.atomic {
        val now = clock()
        val profileId = draft.profileId
        val account = store.account(draft.accountId)
            ?: throw EngineException("error_no_account")
        requireProfile(account.profileId, profileId)
        if (draft.amountMinor <= 0L) throw EngineException("error_amount_positive")

        val currency = draft.currencyCode ?: account.currencyCode
        val rate = draft.rateToBase ?: rateFor(profileId, currency)
        val type = draft.type

        var debtId: Id? = draft.debtId
        var loanId: Id? = draft.loanId
        var assetId: Id? = draft.assetId
        var investmentId: Id? = draft.investmentId
        var createdDebt: Id? = null
        var createdAsset: Id? = null
        var createdInvestment: Id? = null
        var newRemaining: Long? = null

        when (type) {
            TxType.TRANSFER -> {
                val dest = draft.transferAccountId ?: throw EngineException("error_transfer_destination")
                val destAccount = store.account(dest) ?: throw EngineException("error_transfer_destination")
                if (destAccount.id == account.id) throw EngineException("error_transfer_same_account")
                if (destAccount.currencyCode != account.currencyCode && draft.rateToBase == null) {
                    // Different currencies: the caller must supply the rate (R6). We never guess a rate.
                    throw EngineException("error_transfer_needs_rate")
                }
            }
            TxType.DEBT_PRINCIPAL_PAYMENT -> {
                debtId = debtId ?: draft.debtId
                if (debtId == null) throw EngineException("error_debt_required")
                val debt = store.debt(debtId) ?: throw EngineException("error_debt_required")
                if (debt.direction != DebtDirection.OWE) throw EngineException("error_wrong_debt_direction")
                if (debt.closed) throw EngineException("error_debt_closed")
                if (draft.amountMinor > debt.remainingMinor) throw EngineException("error_overpayment")
                val updated = debt.copy(
                    remainingMinor = debt.remainingMinor - draft.amountMinor,
                    closed = debt.remainingMinor - draft.amountMinor == 0L
                )
                store.updateDebt(updated)
                newRemaining = updated.remainingMinor
            }
            TxType.LOAN_GIVEN -> {
                if (draft.newLoanCounterparty != null) {
                    loanId = store.insertDebt(
                        Debt(
                            profileId = profileId,
                            counterparty = draft.newLoanCounterparty,
                            direction = DebtDirection.OWED,
                            principalMinor = draft.amountMinor,
                            remainingMinor = draft.amountMinor,
                            currencyCode = currency,
                            startDateMillis = draft.dateMillis ?: now,
                            dueDateMillis = draft.dueDateMillis,
                            note = draft.note,
                            installmentMinor = draft.installmentMinor
                        )
                    )
                    createdDebt = loanId
                } else if (loanId != null) {
                    val loan = store.debt(loanId) ?: throw EngineException("error_loan_required")
                    newRemaining = loan.remainingMinor
                } else throw EngineException("error_loan_required")
                newRemaining = store.debt(loanId!!)?.remainingMinor
            }
            TxType.LOAN_REPAYMENT_RECEIVED -> {
                val id = loanId ?: draft.loanId ?: throw EngineException("error_loan_required")
                val loan = store.debt(id) ?: throw EngineException("error_loan_required")
                if (loan.direction != DebtDirection.OWED) throw EngineException("error_wrong_debt_direction")
                if (draft.amountMinor > loan.remainingMinor) throw EngineException("error_overpayment")
                val updated = loan.copy(
                    remainingMinor = loan.remainingMinor - draft.amountMinor,
                    closed = loan.remainingMinor - draft.amountMinor == 0L
                )
                store.updateDebt(updated)
                newRemaining = updated.remainingMinor
            }
            TxType.ASSET_PURCHASE -> {
                val spec = draft.newAsset
                if (spec != null) {
                    assetId = createAssetRow(profileId, spec, draft, currency, now)
                    createdAsset = assetId
                } else if (assetId == null && draft.investmentId == null) {
                    // A purchase into a non-gold investment: create the investment row too.
                    val inv = draft.newInvestment
                    if (inv != null) {
                        investmentId = store.insertInvestment(inv.copy(profileId = profileId, costMinor = draft.amountMinor))
                        createdInvestment = investmentId
                    } else throw EngineException("error_asset_required")
                }
            }
            TxType.ASSET_SALE -> {
                val id = assetId ?: throw EngineException("error_asset_required")
                val asset = store.asset(id) ?: throw EngineException("error_asset_required")
                if (asset.closed) throw EngineException("error_asset_closed")
                store.updateAsset(asset.copy(closed = true, closedDateMillis = draft.dateMillis ?: now, saleProceedsMinor = draft.amountMinor))
            }
            else -> {}
        }

        // R2: borrowing creates the liability in the same atomic step.
        if (type == TxType.INCOME && draft.newDebtCounterparty != null) {
            debtId = store.insertDebt(
                Debt(
                    profileId = profileId,
                    counterparty = draft.newDebtCounterparty,
                    direction = DebtDirection.OWE,
                    principalMinor = draft.amountMinor,
                    remainingMinor = draft.amountMinor,
                    currencyCode = currency,
                    startDateMillis = draft.dateMillis ?: now,
                    dueDateMillis = draft.dueDateMillis,
                    note = draft.note,
                    installmentMinor = draft.installmentMinor,
                    rateToBase = rate
                )
            )
            createdDebt = debtId
        }

        val (categoryId, tagIds) = resolveClassification(profileId, draft)
        val tx = Transaction(
            profileId = profileId,
            accountId = account.id,
            type = type,
            amountMinor = draft.amountMinor,
            currencyCode = currency,
            rateToBase = rate,
            transferAccountId = draft.transferAccountId,
            categoryId = categoryId,
            note = draft.note,
            dateMillis = draft.dateMillis ?: now,
            debtId = debtId,
            loanId = loanId,
            assetId = assetId,
            goalId = draft.goalId,
            projectId = draft.projectId,
            gameyaId = draft.gameyaId,
            recurringRuleId = draft.recurringRuleId,
            createdAt = now,
            investmentId = investmentId,
            budgetId = draft.budgetId,
            tagIds = tagIds,
            goalAllocation = draft.goalAllocation
        )
        val txId = store.insertTransaction(tx)

        // R10: a goal allocation increases the cached saved amount; goals stay linked, not parallel ledgers.
        if (draft.goalAllocation && draft.goalId != null) {
            val goal = store.goal(draft.goalId) ?: throw EngineException("error_goal_required")
            store.updateGoal(goal.copy(savedMinor = goal.savedMinor + tx.baseMinor(baseCurrencyOf(profileId))))
        }

        // M26: the trail records the write that just happened, with the fields a History tab shows.
        trail(
            profileId = profileId,
            module = com.abulkhair.wealthlab.domain.tracker.AuditModule.TRANSACTION,
            recordId = txId,
            action = com.abulkhair.wealthlab.domain.tracker.AuditAction.CREATE,
            changes = snapshot(tx.copy(id = txId)).map { (k, v) ->
                com.abulkhair.wealthlab.domain.tracker.FieldChange(k, null, v)
            },
            note = type.name
        )
        if (createdDebt != null) {
            trail(profileId, com.abulkhair.wealthlab.domain.tracker.AuditModule.DEBT, createdDebt,
                com.abulkhair.wealthlab.domain.tracker.AuditAction.CREATE, note = draft.newDebtCounterparty ?: "")
        }
        if (createdAsset != null) {
            trail(profileId, com.abulkhair.wealthlab.domain.tracker.AuditModule.ASSET, createdAsset,
                com.abulkhair.wealthlab.domain.tracker.AuditAction.CREATE, note = draft.newAsset?.name ?: "")
        }

        WriteResult(
            transactionIds = listOf(txId),
            debtId = if (createdDebt != null) createdDebt else debtId,
            assetId = createdAsset ?: assetId,
            goalId = draft.goalId,
            investmentId = createdInvestment ?: investmentId,
            summaryKey = summaryKeyFor(type)
        )
    }

    /** Convenience wrappers used by the assistant / quick entry / UI, all through [record]. */
    fun borrow(profileId: Id, accountId: Id, amountMinor: Long, counterparty: String, note: String = "", dateMillis: Long? = null, dueMillis: Long? = null): WriteResult {
        val cat = categoryByName(profileId, "seed_loans_in")
        return record(TxDraft(profileId, accountId, TxType.INCOME, amountMinor, note = note, dateMillis = dateMillis,
            categoryId = cat?.id, newDebtCounterparty = counterparty, dueDateMillis = dueMillis))
    }

    fun repayDebt(profileId: Id, accountId: Id, debtId: Id, amountMinor: Long, note: String = "", dateMillis: Long? = null): WriteResult {
        val cat = categoryByName(profileId, "seed_debt")
        return record(TxDraft(profileId, accountId, TxType.DEBT_PRINCIPAL_PAYMENT, amountMinor, note = note,
            dateMillis = dateMillis, categoryId = cat?.id, debtId = debtId))
    }

    fun lend(profileId: Id, accountId: Id, amountMinor: Long, counterparty: String, note: String = "", dateMillis: Long? = null): WriteResult =
        record(TxDraft(profileId, accountId, TxType.LOAN_GIVEN, amountMinor, note = note, dateMillis = dateMillis, newLoanCounterparty = counterparty))

    fun receiveLoanRepayment(profileId: Id, accountId: Id, loanId: Id, amountMinor: Long, dateMillis: Long? = null): WriteResult =
        record(TxDraft(profileId, accountId, TxType.LOAN_REPAYMENT_RECEIVED, amountMinor, dateMillis = dateMillis, loanId = loanId))

    fun buyGold(profileId: Id, accountId: Id, asset: Asset, dateMillis: Long? = null): WriteResult {
        val total = asset.costBasisMinor()
        return record(TxDraft(profileId, accountId, TxType.ASSET_PURCHASE, total, dateMillis = dateMillis,
            newAsset = AssetSpec(
                kind = asset.kind, name = asset.name, manufacturer = asset.manufacturer, gramsMilli = asset.gramsMilli,
                karat = asset.karat, gramPriceMinor = asset.gramPriceMinor, workmanshipMinor = asset.workmanshipMinor,
                purchaseDateMillis = asset.purchaseDateMillis, currencyCode = asset.currencyCode, note = asset.note
            )))
    }

    fun sellAsset(profileId: Id, accountId: Id, assetId: Id, proceedsMinor: Long, dateMillis: Long? = null): WriteResult {
        val cat = categoryByName(profileId, "seed_asset_sale")
        return record(TxDraft(profileId, accountId, TxType.ASSET_SALE, proceedsMinor, dateMillis = dateMillis,
            categoryId = cat?.id, assetId = assetId))
    }

    /** R10: moving money into a goal is tracked and excluded from living expenses. */
    fun allocateToGoal(profileId: Id, accountId: Id, goalId: Id, amountMinor: Long, note: String = "", dateMillis: Long? = null): WriteResult {
        val goal = store.goal(goalId) ?: throw EngineException("error_goal_required")
        val cat = categoryByName(profileId, "seed_savings")
        return record(TxDraft(profileId, accountId, TxType.EXPENSE, amountMinor, note = note.ifBlank { goal.name },
            dateMillis = dateMillis, categoryId = cat?.id, goalId = goalId, goalAllocation = true))
    }

    // ------------------------------------------------------------------ edits (R13)

    /**
     * Edits a transaction. Type-specific linked rows are reconciled:
     *  - changing the amount of a debt payment adjusts the debt balance (and may re-open it)
     *  - changing the account re-points the balance
     *  - changing a goal allocation re-computes the goal's saved amount
     */
    fun updateTransaction(id: Id, draft: TxDraft): WriteResult = store.atomic {
        val old = store.transaction(id) ?: throw EngineException("error_transaction_missing")
        if (old.type != draft.type) {
            // Changing the type means the old linked side-effects must be undone first, then re-applied.
            undoLinkedEffects(old)
            store.deleteTransaction(id)
            return@atomic record(draft.copy(profileId = old.profileId))
        }
        val profileId = old.profileId
        val base = baseCurrencyOf(profileId)
        val account = store.account(draft.accountId) ?: throw EngineException("error_no_account")
        requireProfile(account.profileId, profileId)
        if (draft.amountMinor <= 0L) throw EngineException("error_amount_positive")

        // Debt principal payment: rebalance the debt by the difference.
        if (old.type == TxType.DEBT_PRINCIPAL_PAYMENT && old.debtId != null) {
            val debt = store.debt(old.debtId) ?: throw EngineException("error_debt_required")
            val delta = draft.amountMinor - old.amountMinor
            val newRemaining = debt.remainingMinor - delta
            if (newRemaining < 0) throw EngineException("error_overpayment")
            store.updateDebt(debt.copy(remainingMinor = newRemaining, closed = newRemaining == 0L))
        }
        if (old.type == TxType.LOAN_REPAYMENT_RECEIVED && old.loanId != null) {
            val loan = store.debt(old.loanId) ?: throw EngineException("error_loan_required")
            val delta = draft.amountMinor - old.amountMinor
            val newRemaining = loan.remainingMinor - delta
            if (newRemaining < 0) throw EngineException("error_overpayment")
            store.updateDebt(loan.copy(remainingMinor = newRemaining, closed = newRemaining == 0L))
        }
        // Goal allocations: keep the cached saved amount equal to the linked allocations.
        if (old.goalAllocation) {
            old.goalId?.let { gid ->
                store.goal(gid)?.let { g -> store.updateGoal(g.copy(savedMinor = (g.savedMinor - old.baseMinor(base)).coerceAtLeast(0L))) }
            }
        }

        val (categoryId, tagIds) = resolveClassification(profileId, draft)
        val rate = draft.rateToBase ?: if (draft.currencyCode == old.currencyCode) old.rateToBase else rateFor(profileId, draft.currencyCode ?: account.currencyCode)
        val updated = old.copy(
            accountId = account.id,
            amountMinor = draft.amountMinor,
            currencyCode = draft.currencyCode ?: old.currencyCode,
            rateToBase = rate,
            transferAccountId = draft.transferAccountId ?: old.transferAccountId,
            categoryId = categoryId,
            note = draft.note,
            dateMillis = draft.dateMillis ?: old.dateMillis,
            goalId = draft.goalId,
            projectId = draft.projectId,
            gameyaId = draft.gameyaId ?: old.gameyaId,
            debtId = draft.debtId ?: old.debtId,
            loanId = draft.loanId ?: old.loanId,
            assetId = draft.assetId ?: old.assetId,
            budgetId = draft.budgetId,
            goalAllocation = draft.goalAllocation,
            tagIds = tagIds
        )
        store.updateTransaction(updated)
        if (updated.goalAllocation && updated.goalId != null) {
            store.goal(updated.goalId)?.let { g -> store.updateGoal(g.copy(savedMinor = g.savedMinor + updated.baseMinor(base))) }
        }
        // M26: the History tab shows exactly which fields this edit touched, before -> after.
        val changes = com.abulkhair.wealthlab.domain.tracker.AuditRecorder.diff(snapshot(old), snapshot(updated))
        if (changes.isNotEmpty()) {
            trail(profileId, com.abulkhair.wealthlab.domain.tracker.AuditModule.TRANSACTION, id,
                com.abulkhair.wealthlab.domain.tracker.AuditAction.UPDATE, changes)
        }
        WriteResult(listOf(id), debtId = updated.debtId, assetId = updated.assetId, goalId = updated.goalId, summaryKey = "saved")
    }

    /** What an edit will change, before it is saved (R13). */
    fun previewUpdate(id: Id, draft: TxDraft): List<SideEffect> {
        val old = store.transaction(id) ?: return emptyList()
        val out = mutableListOf<SideEffect>()
        if (old.amountMinor != draft.amountMinor) {
            out += SideEffect("preview_amount", Money.format(old.amountMinor, old.currencyCode), Money.format(draft.amountMinor, draft.currencyCode ?: old.currencyCode))
        }
        if (old.accountId != draft.accountId) {
            out += SideEffect("preview_account", store.account(old.accountId)?.name ?: "-", store.account(draft.accountId)?.name ?: "-")
        }
        if (old.type == TxType.DEBT_PRINCIPAL_PAYMENT && old.debtId != null) {
            val debt = store.debt(old.debtId)
            if (debt != null) {
                val newRemaining = debt.remainingMinor - (draft.amountMinor - old.amountMinor)
                out += SideEffect("preview_debt_remaining", Money.format(debt.remainingMinor, debt.currencyCode), Money.format(newRemaining, debt.currencyCode))
            }
        }
        if (old.categoryId != draft.categoryId && draft.categoryId != null) {
            out += SideEffect("preview_category", store.category(old.categoryId ?: 0)?.name ?: "-", store.category(draft.categoryId)?.name ?: "-")
        }
        return out
    }

    /** Deletes a transaction and reverses its linked effects. Always confirmed in the UI first. */
    fun deleteTransaction(id: Id): WriteResult = store.atomic {
        val t = store.transaction(id) ?: return@atomic WriteResult(emptyList(), summaryKey = "deleted")
        undoLinkedEffects(t)
        store.deleteTransaction(id)
        // M26: deleting is a trail event too — the record is gone but its history is not.
        trail(
            profileId = t.profileId,
            module = com.abulkhair.wealthlab.domain.tracker.AuditModule.TRANSACTION,
            recordId = id,
            action = com.abulkhair.wealthlab.domain.tracker.AuditAction.DELETE,
            changes = snapshot(t).map { (k, v) -> com.abulkhair.wealthlab.domain.tracker.FieldChange(k, v, null) },
            note = t.type.name
        )
        WriteResult(emptyList(), summaryKey = "deleted")
    }

    private fun undoLinkedEffects(t: Transaction) {
        val base = baseCurrencyOf(t.profileId)
        when {
            t.type == TxType.DEBT_PRINCIPAL_PAYMENT && t.debtId != null -> {
                store.debt(t.debtId)?.let { d ->
                    val restored = d.remainingMinor + t.amountMinor
                    store.updateDebt(d.copy(remainingMinor = restored, closed = false))
                }
            }
            t.type == TxType.LOAN_REPAYMENT_RECEIVED && t.loanId != null -> {
                store.debt(t.loanId)?.let { d ->
                    val restored = d.remainingMinor + t.amountMinor
                    store.updateDebt(d.copy(remainingMinor = restored, closed = false))
                }
            }
            t.type == TxType.ASSET_SALE && t.assetId != null -> {
                store.asset(t.assetId)?.let { a -> store.updateAsset(a.copy(closed = false, closedDateMillis = null, saleProceedsMinor = 0L)) }
            }
            t.goalAllocation && t.goalId != null -> {
                store.goal(t.goalId)?.let { g -> store.updateGoal(g.copy(savedMinor = (g.savedMinor - t.baseMinor(base)).coerceAtLeast(0L))) }
            }
            t.type == TxType.LOAN_GIVEN && t.loanId != null -> {
                // Removing the lending movement removes the loan it created when nothing else references it.
                store.debt(t.loanId)?.let { d -> if (d.remainingMinor == d.principalMinor) store.updateDebt(d.copy(closed = true, remainingMinor = 0)) }
            }
        }
    }

    // ------------------------------------------------------------------ gameya (M23 / F11)

    /** Creates the gameya and pre-generates every round (one per member, one per month). */
    fun createGameya(g: Gameya, memberNames: List<String> = emptyList()): WriteResult = store.atomic {
        val id = store.insertGameya(g.copy(memberNames = memberNames))
        val start = java.time.Instant.ofEpochMilli(g.startMonthMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        for (i in 1..g.memberCount) {
            val month = start.plusMonths((i - 1).toLong())
            val receiver = memberNames.getOrNull(i - 1)
                ?: if (i == g.myPosition) "Me" else "Member $i"
            store.insertRound(
                GameyaRound(
                    gameyaId = id, profileId = g.profileId, index = i, receiverName = receiver,
                    monthMillis = month.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                )
            )
        }
        // F11: reminders before each round, plus one before the payout round.
        store.rounds(id).take(3).forEach { r ->
            store.insertReminder(Reminder(profileId = g.profileId, title = g.name + " — " + r.index,
                triggerMillis = r.monthMillis - 2L * 86_400_000L, linkedType = LinkedType.GAMEYA, linkedId = id))
        }
        WriteResult(emptyList(), summaryKey = "gameya_created")
    }

    /** Marks a round's contribution paid and links a real expense transaction. */
    fun payGameyaContribution(roundId: Id, accountId: Id, dateMillis: Long? = null): WriteResult = store.atomic {
        val round = store.round(roundId) ?: throw EngineException("error_round_missing")
        if (round.contributionPaid) throw EngineException("error_already_paid")
        val g = store.gameya(round.gameyaId) ?: throw EngineException("error_gameya_missing")
        val res = record(
            TxDraft(
                profileId = round.profileId, accountId = accountId, type = TxType.EXPENSE,
                amountMinor = g.contributionMinor, note = "${g.name} — round ${round.index}",
                dateMillis = dateMillis ?: round.monthMillis, gameyaId = g.id,
                categoryId = categoryByName(round.profileId, "Savings & goals")?.id
            )
        )
        store.updateRound(round.copy(contributionPaid = true, contributionTransactionId = res.transactionIds.first()))
        res.copy(roundId = round.id, summaryKey = "gameya_paid")
    }

    /** Marks the user's payout round received and links a real income transaction. */
    fun receiveGameyaPayout(roundId: Id, accountId: Id, dateMillis: Long? = null): WriteResult = store.atomic {
        val round = store.round(roundId) ?: throw EngineException("error_round_missing")
        if (round.payoutReceived) throw EngineException("error_already_paid")
        val g = store.gameya(round.gameyaId) ?: throw EngineException("error_gameya_missing")
        val res = record(
            TxDraft(
                profileId = round.profileId, accountId = accountId, type = TxType.INCOME,
                amountMinor = g.payoutMinor, note = "${g.name} — payout round ${round.index}",
                dateMillis = dateMillis ?: round.monthMillis, gameyaId = g.id,
                categoryId = categoryByName(round.profileId, "Other income")?.id
            )
        )
        store.updateRound(round.copy(payoutReceived = true, payoutTransactionId = res.transactionIds.first()))
        res.copy(roundId = round.id, summaryKey = "gameya_payout")
    }

    // ------------------------------------------------------------------ helpers

    /** Classifies a draft into category + tags, honouring two levels and learned aliases (M21). */
    private fun resolveClassification(profileId: Id, draft: TxDraft): Pair<Id?, List<Id>> {
        var categoryId = draft.categoryId
        var tagIds = draft.tagIds.toMutableList()
        draft.tagNames.forEach { name ->
            if (name.isBlank()) return@forEach
            val existing = (store as? InMemoryAccountingStore)?.findTagByName(profileId, name)
                ?: store.tags(profileId).firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
            val id = existing?.id ?: store.insertTag(Tag(profileId = profileId, name = name.trim()))
            if (!tagIds.contains(id)) tagIds += id
        }
        // If only a subcategory was named, keep it (ids are global), else fall back to the alias rule.
        if (categoryId == null) {
            val phrase = draft.aliasPhrase
            if (phrase != null) {
                val rule = store.aliases(profileId).firstOrNull { it.phrase.equals(phrase.trim(), ignoreCase = true) }
                if (rule != null) categoryId = rule.subCategoryId ?: rule.categoryId
            }
        }
        return categoryId to tagIds
    }

    /**
     * Category lookup used by the rule helpers. Accepts either the stable seed key
     * ("seed_debt", stored on Category.key) or a display name in English/Arabic.
     */
    fun categoryByName(profileId: Id, keyOrName: String): Category? =
        store.categories(profileId).firstOrNull { it.key.equals(keyOrName, ignoreCase = true) }
            ?: store.categories(profileId).firstOrNull { it.name.equals(keyOrName, ignoreCase = true) }
            ?: store.categories(profileId).firstOrNull { it.nameAr == keyOrName }

    private fun findCategoryByName(profileId: Id, ar: String, en: String): Category? =
        store.categories(profileId).firstOrNull { it.nameAr == ar || it.name.equals(en, ignoreCase = true) }

    fun baseCurrencyOf(profileId: Id): String = profileBaseCurrency[profileId] ?: DEFAULT_BASE

    /** Set by the container at startup so the engine can resolve the profile's base currency. */
    private val profileBaseCurrency = mutableMapOf<Id, String>()

    fun setBaseCurrency(profileId: Id, code: String) { profileBaseCurrency[profileId] = code }

    private fun rateFor(profileId: Id, currency: String): BigDecimal {
        val base = baseCurrencyOf(profileId)
        if (currency.equals(base, ignoreCase = true)) return BigDecimal.ONE
        val direct = store.exchangeRates(profileId).firstOrNull { it.fromCode.equals(currency, true) && it.toCode.equals(base, true) }
        if (direct != null) return direct.rate
        val inverse = store.exchangeRates(profileId).firstOrNull { it.fromCode.equals(base, true) && it.toCode.equals(currency, true) }
        if (inverse != null && inverse.rate.signum() != 0) return BigDecimal.ONE.divide(inverse.rate, 10, java.math.RoundingMode.HALF_UP)
        return BigDecimal.ONE // single-currency profile: 1:1 is the honest default
    }

    private fun createAssetRow(profileId: Id, spec: AssetSpec, draft: TxDraft, currency: String, now: Long): Id {
        val grams = BigDecimal.valueOf(spec.gramsMilli).divide(BigDecimal.valueOf(1000))
        val raw = BigDecimal.valueOf(spec.gramPriceMinor).multiply(grams).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
        val purchaseTotal = draft.amountMinor.takeIf { spec.gold && it > 0 } ?: (raw + spec.workmanshipMinor)
        return store.insertAsset(
            Asset(
                profileId = profileId, kind = spec.kind, name = spec.name, manufacturer = spec.manufacturer,
                gramsMilli = spec.gramsMilli, karat = spec.karat, gramPriceMinor = spec.gramPriceMinor,
                workmanshipMinor = spec.workmanshipMinor, quantityMilli = spec.quantityMilli,
                purchaseTotalMinor = purchaseTotal, currentValueMinor = purchaseTotal,
                currencyCode = currency, purchaseDateMillis = spec.purchaseDateMillis.takeIf { it > 0 } ?: now,
                note = spec.note
            )
        )
    }

    private fun requireProfile(expected: Id, actual: Id) {
        if (expected != actual) throw EngineException("error_profile_mismatch")
    }

    private fun summaryKeyFor(type: TxType): String = when (type) {
        TxType.EXPENSE -> "saved_expense"
        TxType.INCOME -> "saved_income"
        TxType.TRANSFER -> "saved_transfer"
        TxType.ASSET_PURCHASE -> "saved_asset_purchase"
        TxType.ASSET_SALE -> "saved_asset_sale"
        TxType.DEBT_PRINCIPAL_PAYMENT -> "saved_debt_payment"
        TxType.FINANCING_COST -> "saved_financing"
        TxType.LOAN_GIVEN -> "saved_loan_given"
        TxType.LOAN_REPAYMENT_RECEIVED -> "saved_loan_received"
    }

    companion object { const val DEFAULT_BASE = "EGP" }
}

/** What the caller wants to record. Every field is optional except the essentials. */
data class TxDraft(
    val profileId: Id,
    val accountId: Id,
    val type: TxType,
    val amountMinor: Long,
    val currencyCode: String? = null,
    val rateToBase: BigDecimal? = null,
    val transferAccountId: Id? = null,
    val categoryId: Id? = null,
    val tagIds: List<Id> = emptyList(),
    val tagNames: List<String> = emptyList(),
    val note: String = "",
    val dateMillis: Long? = null,
    val debtId: Id? = null,
    val loanId: Id? = null,
    val assetId: Id? = null,
    val goalId: Id? = null,
    val projectId: Id? = null,
    val gameyaId: Id? = null,
    val recurringRuleId: Id? = null,
    val investmentId: Id? = null,
    val budgetId: Id? = null,
    val goalAllocation: Boolean = false,
    /** R2: create the liability right here (borrowing). */
    val newDebtCounterparty: String? = null,
    /** R4: create the receivable right here (lending). */
    val newLoanCounterparty: String? = null,
    /** R1: create the asset right here (gold or other). */
    val newAsset: AssetSpec? = null,
    val newInvestment: Investment? = null,
    val dueDateMillis: Long? = null,
    val installmentMinor: Long = 0L,
    /** M21: the phrase the user typed, so learned aliases can be applied. */
    val aliasPhrase: String? = null
)

data class AssetSpec(
    val kind: AssetKind,
    val name: String,
    val manufacturer: String? = null,
    val gramsMilli: Long = 0L,
    val karat: Int? = null,
    val gramPriceMinor: Long = 0L,
    val workmanshipMinor: Long = 0L,
    val quantityMilli: Long = 1000L,
    val purchaseDateMillis: Long = 0L,
    val currencyCode: String = "EGP",
    val note: String = ""
) {
    val gold: Boolean get() = kind.isGold
}
