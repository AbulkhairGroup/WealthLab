package com.abulkhair.wealthlab.domain.assistant

import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal
import java.time.LocalDate

/**
 * The DEFAULT, 100% offline assistant (Section 6b, M22).
 *
 * It reads every module through the same engines the screens use, and it can only WRITE by handing
 * back an editable draft that the UI shows in a confirmation card; saving goes through the
 * AccountingEngine. It never gives investment advice or fatwas — projections are labelled
 * «حساب رياضي مش نصيحة» / "math, not advice".
 */
class AssistantEngine(
    private val store: AccountingStore,
    private val engine: AccountingEngine,
    private val baseCurrency: String = "EGP",
    private val goldPrices: () -> Map<Int, Long> = { Gold.defaultPrices() },
    /** M26 — when supplied, "what changed this week?" is answered from the append-only Tracker. */
    private val tracker: com.abulkhair.wealthlab.domain.tracker.TrackerEngine? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val reports = ReportEngine(store, baseCurrency)
    private val insights = InsightsEngine(store, engine, baseCurrency, clock)

    // ------------------------------------------------------------------ parsing

    /** Intent keywords per question family (Q1–Q12). Order matters: specific first. */
    private data class IntentRule(val intent: Intent, val ar: List<String>, val en: List<String>)

    private val intentRules = listOf(
        IntentRule(Intent.WHAT_CHANGED,
            listOf("اتغير", "التغيرات", "ايه الجديد", "إيه الجديد", "اخر تعديلات", "سجل المتابعة", "التراكر"),
            listOf("what changed", "changes", "what's new", "whats new", "recent activity", "audit", "tracker", "history of changes")),
        IntentRule(Intent.PAYOFF,
            listOf("اسدد", "سدّد", "سدد", "اقسط", "اقساط", "قسط", "مده", "امتى اخلص", "هخلص"),
            listOf("payoff", "pay off", "how long", "how many installments", "installment", "finish", "settle", "remaining installments")),
        IntentRule(Intent.GOALS,
            listOf("اهدافي", "هدف", "احقق", "اوصل", "هدفى", "اهدافى"),
            listOf("goal", "goals", "reach my target", "achieve")),
        IntentRule(Intent.NET_WORTH,
            listOf("صافي ثروتي", "صافي الثروه", "صافي", "ثروتي", "نت وورث", "صافي قيمة"),
            listOf("net worth", "networth", "wealth")),
        IntentRule(Intent.TOTAL_ASSETS,
            listOf("اصولي", "اصول", "املاكي", "موجوداتي"),
            listOf("assets", "my assets", "property", "holdings")),
        IntentRule(Intent.LIABILITIES,
            listOf("التزاماتي", "التزامات", "مديونياتي"),
            listOf("liabilities", "what do i owe", "obligations")),
        IntentRule(Intent.GOLD,
            listOf("الدهب", "دهبي", "الذهب", "جرام"),
            listOf("gold", "grams", "karat")),
        IntentRule(Intent.BALANCES,
            listOf("ارصده", "رصيد", "فلوسي", "كاش", "في الحساب"),
            listOf("balance", "balances", "cash", "in my account", "how much money")),
        IntentRule(Intent.DEBTS,
            listOf("عليا دين", "ديوني", "ديون", "مديون", "عليا فلوس", "ليا عند"),
            listOf("debt", "debts", "owe", "owed", "loan")),
        IntentRule(Intent.TOP_CATEGORIES,
            listOf("اكتر حاجه صرفت", "اكتر حاجه", "اكبر مصروف", "اكتر تصنيف", "اكتر بند"),
            listOf("top spending", "most spent", "biggest expense", "where did i spend most", "top categories")),
        IntentRule(Intent.SPEND_PROJECT,
            listOf("مشروع", "المشروع"),
            listOf("project")),
        IntentRule(Intent.SPEND_GOAL,
            listOf("على هدف", "للهدف"),
            listOf("on my goal")),
        IntentRule(Intent.SPEND_CATEGORY,
            listOf("صرفت على", "صرفت في", "مصروف على", "صرفت كام", "كام صرفت"),
            listOf("spend on", "spent on", "how much did i spend", "expenses on", "cost of")),
        IntentRule(Intent.INCOME,
            listOf("دخلي", "دخل", "قبضي", "قبض", "ايراداتي", "كسبت", "مرتبي"),
            listOf("income", "earn", "earned", "salary", "how much did i make")),
        IntentRule(Intent.EXPENSES,
            listOf("مصروفي", "مصروف", "صرفت", "صرف", "خرجت", "دفعت"),
            listOf("expense", "expenses", "spent", "spending", "how much did i pay")),
        IntentRule(Intent.HELP,
            listOf("ساعدني", "بتعرف تعمل ايه", "ممكن تسالني"),
            listOf("help", "what can you do"))
    )

    fun parse(question: String, profileId: Id): ParsedQuestion {
        val arabic = TextNormalizer.isArabic(question)
        val text = TextNormalizer.normalize(question)
        val period = PeriodParser.resolve(question, clock())
        if (text.isBlank()) return ParsedQuestion(question, Intent.UNKNOWN, arabic = arabic, period = period)

        // Entity detection first so "how much did I spend on the shop project" hits SPEND_PROJECT.
        val entity = findEntity(question, profileId)

        var bestIntent = Intent.UNKNOWN
        var bestScore = 0
        intentRules.forEach { rule ->
            var score = 0
            rule.ar.forEach { if (TextNormalizer.containsWord(text, it)) score += 3 }
            rule.en.forEach { if (TextNormalizer.containsWord(text, it)) score += 3 }
            if (score > bestScore) { bestScore = score; bestIntent = rule.intent }
        }
        // Entity-aware refinement
        if (entity != null && bestScore == 0) {
            bestIntent = when (entity.type) {
                LinkedType.PROJECT -> Intent.SPEND_PROJECT
                LinkedType.GOAL -> Intent.SPEND_GOAL
                LinkedType.DEBT -> Intent.DEBTS
                LinkedType.ASSET -> Intent.TOTAL_ASSETS
                else -> Intent.UNKNOWN
            }
            bestScore = 2
        }
        // A category name alone ("خضروات") means: how much on vegetables?
        if (bestIntent == Intent.UNKNOWN && entity?.type == LinkedType.CATEGORY) { bestIntent = Intent.SPEND_CATEGORY; bestScore = 2 }
        // "how much did I spend on vegetables" also contains a bare expense verb; when a category is
        // named, the specific question wins over the generic one.
        if (entity?.type == LinkedType.CATEGORY && bestIntent == Intent.EXPENSES) { bestIntent = Intent.SPEND_CATEGORY; bestScore += 2 }
        if (entity?.type == LinkedType.CATEGORY && bestIntent == Intent.INCOME) { bestIntent = Intent.SPEND_CATEGORY; bestScore += 2 }
        val amount = TextNormalizer.firstNumber(question)?.let { BigDecimal.valueOf(it) }
        return ParsedQuestion(question, bestIntent, entity, period, amount, arabic, bestScore)
    }

    /** Longest-name-wins entity resolution across categories, projects, goals, debts and accounts. */
    fun findEntity(question: String, profileId: Id): EntityRef? {
        val text = TextNormalizer.normalize(question)
        val candidates = mutableListOf<Triple<EntityRef, String, String>>()
        store.categories(profileId).filter { !it.archived }.forEach { c ->
            candidates += Triple(EntityRef(LinkedType.CATEGORY, c.id, c.name, c.nameAr), c.name, c.nameAr ?: "")
        }
        store.projects(profileId).forEach { p -> candidates += Triple(EntityRef(LinkedType.PROJECT, p.id, p.name), p.name, "") }
        store.goals(profileId).forEach { g -> candidates += Triple(EntityRef(LinkedType.GOAL, g.id, g.name), g.name, "") }
        store.debts(profileId).filter { !it.closed }.forEach { d ->
            candidates += Triple(EntityRef(LinkedType.DEBT, d.id, d.counterparty, d.counterparty), d.counterparty, "")
        }
        store.assets(profileId).filter { !it.closed }.forEach { a ->
            candidates += Triple(EntityRef(LinkedType.ASSET, a.id, a.name, a.name), a.name, "")
        }
        store.accounts(profileId).forEach { acc -> candidates += Triple(EntityRef(LinkedType.ACCOUNT, acc.id, acc.name, acc.name), acc.name, "") }
        var best: EntityRef? = null
        var bestLen = 0
        candidates.forEach { (ref, en, ar) ->
            listOf(en, ar).filter { it.isNotBlank() }.forEach { name ->
                if (name.length >= 3 && TextNormalizer.containsWord(text, name) && name.length > bestLen) {
                    best = ref; bestLen = name.length
                }
            }
        }
        return best
    }

    // ------------------------------------------------------------------ answering

    fun answer(question: String, profileId: Id): Answer {
        val parsed = parse(question, profileId)
        val arabic = parsed.arabic
        val period = parsed.period ?: PeriodParser.resolve(question, clock())
        return try {
            when (parsed.intent) {
                Intent.TOTAL_ASSETS -> answerAssets(profileId, arabic)
                Intent.LIABILITIES -> answerLiabilities(profileId, arabic)
                Intent.NET_WORTH -> answerNetWorth(profileId, arabic)
                Intent.INCOME -> answerIncome(profileId, period, arabic)
                Intent.EXPENSES -> answerExpenses(profileId, period, arabic)
                Intent.DEBTS -> answerDebts(profileId, arabic)
                Intent.PAYOFF -> answerPayoff(profileId, parsed, arabic)
                Intent.GOALS -> answerGoals(profileId, arabic)
                Intent.SPEND_CATEGORY -> answerSpendEntity(profileId, period, parsed, arabic)
                Intent.SPEND_PROJECT -> answerProject(profileId, period, parsed, arabic)
                Intent.SPEND_GOAL -> answerGoalSpend(profileId, period, parsed, arabic)
                Intent.TOP_CATEGORIES -> answerTopCategories(profileId, period, arabic)
                Intent.GOLD -> answerGold(profileId, arabic)
                Intent.BALANCES -> answerBalances(profileId, arabic)
                Intent.WHAT_CHANGED -> answerWhatChanged(profileId, arabic)
                Intent.HELP -> answerHelp(arabic)
                Intent.UNKNOWN -> answerUnknown(arabic)
            }
        } catch (e: Exception) {
            Answer(
                "I couldn't compute that from your data. Nothing was changed.",
                "مقدرتش أحسب ده من بياناتك. مفيش أي حاجة اتغيرت.",
                templates = suggestionTemplates(arabic), missingData = true, intent = Intent.UNKNOWN
            )
        }
    }

    private fun fmt(minor: Long, arabic: Boolean) = Money.format(minor, baseCurrency, isArabic = arabic)

    private fun answerAssets(profileId: Id, arabic: Boolean): Answer {
        val assets = store.assets(profileId).filter { !it.closed }
        val prices = goldPrices()
        val goldTotal = assets.filter { it.isGold }.sumOf { it.currentValueAtPrices(prices) }
        val otherTotal = assets.filter { !it.isGold }.sumOf { it.currentValueMinor }
        val invTotal = store.investments(profileId).filter { !it.closed }.sumOf { it.currentValueMinor }
        val total = goldTotal + otherTotal + invTotal
        val rows = mutableListOf<AnswerRow>()
        assets.filter { it.isGold }.forEach { a ->
            rows += AnswerRow("Gold · ${a.name}", "دهب · ${a.name}", a.currentValueAtPrices(prices), link = EntityRef(LinkedType.ASSET, a.id, a.name))
        }
        assets.filter { !it.isGold }.forEach { a -> rows += AnswerRow(a.name, a.name, a.currentValueMinor, link = EntityRef(LinkedType.ASSET, a.id, a.name)) }
        store.investments(profileId).filter { !it.closed }.forEach { i ->
            rows += AnswerRow("Investment · ${i.name}", "استثمار · ${i.name}", i.currentValueMinor)
        }
        return Answer(
            "Your assets are worth ${fmt(total, false)}.", "أصولك قيمتها ${fmt(total, true)}.",
            breakdown = rows.sortedByDescending { it.valueMinor ?: 0L },
            chart = listOf("Gold" to goldTotal, "Other assets" to otherTotal, "Investments" to invTotal),
            currency = baseCurrency, intent = Intent.TOTAL_ASSETS
        )
    }

    private fun answerLiabilities(profileId: Id, arabic: Boolean): Answer {
        val debts = store.debts(profileId).filter { it.direction == DebtDirection.OWE && !it.closed }
        val total = debts.sumOf { it.remainingMinor }
        val rows = debts.map {
            AnswerRow("${it.counterparty}", it.counterparty, it.remainingMinor, link = EntityRef(LinkedType.DEBT, it.id, it.counterparty),
                noteEn = it.dueDateMillis?.let { d -> "due " + WlTime.formatDate(d, false) },
                noteAr = it.dueDateMillis?.let { d -> "مستحق " + WlTime.formatDate(d, true) })
        }
        return Answer(
            if (total == 0L) "You have no recorded liabilities." else "Your liabilities are ${fmt(total, false)}.",
            if (total == 0L) "مفيش التزامات مسجلة عليك." else "التزاماتك ${fmt(total, true)}.",
            breakdown = rows, currency = baseCurrency, intent = Intent.LIABILITIES,
            missingData = debts.isEmpty()
        )
    }

    private fun answerNetWorth(profileId: Id, arabic: Boolean): Answer {
        val nw = reports.netWorth(profileId, goldPrices())
        val lastMonth = PeriodParser.lastMonthRange(clock())
        val zone = WlTime.zone()
        // Change vs last month: compare month-end snapshots approximated from current data + flows.
        val rows = listOf(
            AnswerRow("Account balances", "أرصدة الحسابات", nw.accountBalancesMinor),
            AnswerRow("Assets & investments", "أصول واستثمارات", nw.assetValuesMinor),
            AnswerRow("Liabilities (I owe)", "التزامات (عليّا)", -nw.liabilitiesMinor)
        )
        return Answer(
            "Your net worth is ${fmt(nw.netWorthMinor, false)}.",
            "صافي ثروتك ${fmt(nw.netWorthMinor, true)}.",
            breakdown = rows, currency = baseCurrency, intent = Intent.NET_WORTH,
            actionHint = "net_worth_formula"
        )
    }

    private fun answerIncome(profileId: Id, period: PeriodWindow, arabic: Boolean): Answer {
        val s = reports.periodSummary(profileId, period.range)
        val rows = listOf(
            AnswerRow("Earned income", "قبض مكتسب", s.earnedIncomeMinor, emphasis = true),
            AnswerRow("Borrowed money (not income)", "فلوس مقترضة (مش دخل)", s.borrowedMoneyMinor),
            AnswerRow("Asset sale proceeds", "حصيلة بيع أصول", s.assetSaleProceedsMinor),
            AnswerRow("Loan repayments received", "سلف رجعت ليّ", s.loanRepaymentInMinor)
        )
        return Answer(
            "You earned ${fmt(s.earnedIncomeMinor, false)} in ${period.en}.",
            "قبضت ${fmt(s.earnedIncomeMinor, true)} في ${period.ar}.",
            breakdown = rows, period = period, currency = baseCurrency, intent = Intent.INCOME,
            drillIds = reports.inRange(profileId, period.range).filter { reports.bucket(it) == ReportBucket.EARNED_INCOME }.map { it.id }
        )
    }

    private fun answerExpenses(profileId: Id, period: PeriodWindow, arabic: Boolean): Answer {
        val s = reports.periodSummary(profileId, period.range)
        val cats = reports.spendByMainCategory(profileId, period.range)
        val rows = mutableListOf(
            AnswerRow("Living expenses", "مصروف معيشة", s.livingExpenseMinor, emphasis = true),
            AnswerRow("Principal repayments", "سداد أصول ديون", s.principalRepaymentMinor),
            AnswerRow("Financing costs", "تكاليف تمويل", s.financingCostMinor),
            AnswerRow("Investments bought", "استثمارات مشتراة", s.investmentOutMinor)
        )
        cats.take(5).forEach { c -> rows += AnswerRow(c.name, c.name, c.totalMinor, drillIds = c.transactionIds) }
        return Answer(
            "You spent ${fmt(s.livingExpenseMinor, false)} on living expenses in ${period.en}.",
            "صرفت ${fmt(s.livingExpenseMinor, true)} مصروف معيشة في ${period.ar}.",
            breakdown = rows, chart = cats.take(6).map { it.name to it.totalMinor }, period = period,
            currency = baseCurrency, intent = Intent.EXPENSES,
            drillIds = reports.inRange(profileId, period.range).filter { reports.bucket(it) == ReportBucket.LIVING_EXPENSE }.map { it.id }
        )
    }

    private fun answerDebts(profileId: Id, arabic: Boolean): Answer {
        val owe = store.debts(profileId).filter { it.direction == DebtDirection.OWE && !it.closed }
        val owed = store.debts(profileId).filter { it.direction == DebtDirection.OWED && !it.closed }
        val total = owe.sumOf { it.remainingMinor }
        val rows = owe.sortedByDescending { it.remainingMinor }.map {
            AnswerRow(it.counterparty, it.counterparty, it.remainingMinor, link = EntityRef(LinkedType.DEBT, it.id, it.counterparty),
                noteEn = it.dueDateMillis?.let { d -> "due " + WlTime.formatDate(d, false) },
                noteAr = it.dueDateMillis?.let { d -> "مستحق " + WlTime.formatDate(d, true) })
        } + owed.map {
            AnswerRow("Owed to me · ${it.counterparty}", "ليّا عند · ${it.counterparty}", it.remainingMinor,
                link = EntityRef(LinkedType.DEBT, it.id, it.counterparty))
        }
        return Answer(
            if (total == 0L) "You owe nothing recorded right now." else "You owe ${fmt(total, false)} in total.",
            if (total == 0L) "مفيش ديون مسجلة عليك دلوقتي." else "عليك ${fmt(total, true)} إجمالًا.",
            breakdown = rows, currency = baseCurrency, intent = Intent.DEBTS, missingData = owe.isEmpty()
        )
    }

    /** Q7: payoff projection — pure arithmetic, clearly labelled. */
    private fun answerPayoff(profileId: Id, parsed: ParsedQuestion, arabic: Boolean): Answer {
        val debts = store.debts(profileId).filter { it.direction == DebtDirection.OWE && !it.closed }
        if (debts.isEmpty()) return Answer("You have no open debts to project.", "مفيش ديون مفتوحة تحسبها.", intent = Intent.PAYOFF, missingData = true)
        val today = LocalDate.now(WlTime.zone())
        val rows = mutableListOf<AnswerRow>()
        var monthsMax = 0L
        var finishLatest: LocalDate? = null
        val named = parsed.amount?.let { Money.fromDecimal(it, baseCurrency) }
        debts.sortedByDescending { it.remainingMinor }.forEach { d ->
            val install = d.installmentMinor.takeIf { it > 0 }
                ?: usualInstallment(profileId) ?: (d.remainingMinor / 6).coerceAtLeast(1)
            val months = (d.remainingMinor + install - 1) / install
            monthsMax = maxOf(monthsMax, months)
            val finish = today.plusMonths(months)
            if (finishLatest == null || finish.isAfter(finishLatest)) finishLatest = finish
            rows += AnswerRow(
                "${d.counterparty}: $months installments of ${fmt(install, false)}",
                "${d.counterparty}: $months قسط بـ ${fmt(install, true)}",
                d.remainingMinor,
                link = EntityRef(LinkedType.DEBT, d.id, d.counterparty),
                noteEn = "Finish around " + WlTime.formatDate(WlTime.startOfDayMillis(finish), false),
                noteAr = "تخلص حوالي " + WlTime.formatDate(WlTime.startOfDayMillis(finish), true)
            )
        }
        if (named != null && named > 0) {
            val totalRemaining = debts.sumOf { it.remainingMinor }
            val months = (totalRemaining + named - 1) / named
            val finish = today.plusMonths(months)
            rows += AnswerRow(
                "If you pay ${fmt(named, false)}/month: $months months (done ~${WlTime.formatDate(WlTime.startOfDayMillis(finish), false)})",
                "لو دفعت ${fmt(named, true)} في الشهر: $months شهر (تخلص ~${WlTime.formatDate(WlTime.startOfDayMillis(finish), true)})",
                totalRemaining, emphasis = true
            )
        }
        val total = debts.sumOf { it.remainingMinor }
        return Answer(
            "At your usual installment, your debts finish in about $monthsMax months (${finishLatest?.let { WlTime.formatDate(WlTime.startOfDayMillis(it), false) } ?: "-"}). Math, not advice.",
            "بأقساطك المعتادة، ديونك تخلص في حوالي $monthsMax شهر (${finishLatest?.let { WlTime.formatDate(WlTime.startOfDayMillis(it), true) } ?: "-"}). حساب رياضي مش نصيحة.",
            breakdown = rows, currency = baseCurrency, intent = Intent.PAYOFF, isProjection = true,
            drillIds = debts.map { it.id }
        ).let { it.copy(breakdown = rows + AnswerRow("Total remaining", "إجمالي المتبقي", total, emphasis = true)) }
    }

    /** "Usual installment" = median of the last 6 principal payments (honest, derived from data). */
    fun usualInstallment(profileId: Id): Long? {
        val payments = store.transactions(profileId)
            .filter { it.type == TxType.DEBT_PRINCIPAL_PAYMENT }
            .sortedByDescending { it.dateMillis }.take(6).map { it.amountMinor }
        if (payments.isEmpty()) return null
        return payments.sorted()[payments.size / 2]
    }

    /** Q8: goal feasibility — arithmetic only. */
    private fun answerGoals(profileId: Id, arabic: Boolean): Answer {
        val goals = store.goals(profileId).filter { !it.archived }
        if (goals.isEmpty()) return Answer("You haven't created any goals yet.", "مفيش أهداف لسه.", intent = Intent.GOALS, missingData = true)
        val rows = goals.map { g ->
            val p = insights.goalProgress(profileId, g)
            AnswerRow(
                "${g.name}: ${p.percent}% · need ${fmt(p.remainingMinor, false)}",
                "${g.name}: ${p.percent}٪ · فاضل ${fmt(p.remainingMinor, true)}",
                p.remainingMinor,
                link = EntityRef(LinkedType.GOAL, g.id, g.name),
                noteEn = buildString {
                    if (p.monthsLeft != null) append("${p.monthsLeft} months to deadline · ")
                    append("save ${fmt(p.monthlyNeededMinor, false)}/month")
                    if (p.etaMonths != null) append(" · at your current pace: ${p.etaMonths} months")
                },
                noteAr = buildString {
                    if (p.monthsLeft != null) append("فاضل ${p.monthsLeft} شهر للموعد · ")
                    append("وفّر ${fmt(p.monthlyNeededMinor, true)} في الشهر")
                    if (p.etaMonths != null) append(" · بمعدلك الحالي: ${p.etaMonths} شهر")
                }
            )
        }
        val first = insights.goalProgress(profileId, goals.first())
        return Answer(
            "To hit your deadlines you need to save ${fmt(goals.sumOf { insights.goalProgress(profileId, it).monthlyNeededMinor }, false)} a month in total. Math, not advice.",
            "عشان تلحق مواعيدك، لازم توفّر ${fmt(goals.sumOf { insights.goalProgress(profileId, it).monthlyNeededMinor }, true)} في الشهر إجمالًا. حساب رياضي مش نصيحة.",
            breakdown = rows, currency = baseCurrency, intent = Intent.GOALS, isProjection = true,
            drillIds = goals.map { it.id }
        )
    }

    private fun answerSpendEntity(profileId: Id, period: PeriodWindow, parsed: ParsedQuestion, arabic: Boolean): Answer {
        val entity = parsed.entity
        if (entity == null || entity.type != LinkedType.CATEGORY) {
            return answerTopCategories(profileId, period, arabic)
        }
        val total = reports.spendForCategory(profileId, period.range, entity.id)
        val all = reports.periodSummary(profileId, period.range).livingExpenseMinor
        val pct = if (all == 0L) 0 else ((total.toDouble() / all) * 100).toInt()
        val txns = reports.transactionsForCategory(profileId, period.range, entity.id)
        val rows = listOf(
            AnswerRow("${entity.display(arabic)} spending", "مصروف ${entity.display(arabic)}", total, emphasis = true),
            AnswerRow("Share of living expenses", "من إجمالي مصروف المعيشة", null, valueText = "$pct%"),
            AnswerRow("Number of movements", "عدد الحركات", null, valueText = txns.size.toString())
        )
        return Answer(
            "You spent ${fmt(total, false)} on ${entity.display(false)} in ${period.en} ($pct% of living expenses).",
            "صرفت ${fmt(total, true)} على ${entity.display(true)} في ${period.ar} ($pct٪ من مصروف المعيشة).",
            breakdown = rows, period = period, currency = baseCurrency, intent = Intent.SPEND_CATEGORY,
            drillIds = txns.filter { reports.bucket(it) == ReportBucket.LIVING_EXPENSE }.map { it.id },
            missingData = txns.isEmpty()
        )
    }

    private fun answerProject(profileId: Id, period: PeriodWindow, parsed: ParsedQuestion, arabic: Boolean): Answer {
        val proj = parsed.entity?.takeIf { it.type == LinkedType.PROJECT }
            ?: store.projects(profileId).firstOrNull()?.let { EntityRef(LinkedType.PROJECT, it.id, it.name) }
            ?: return Answer("You don't have any projects yet.", "مفيش مشاريع لسه.", templates = suggestionTemplates(arabic), missingData = true)
        val txns = reports.inRange(profileId, period.range).filter { it.projectId == proj.id }
        val income = txns.filter { reports.bucket(it) == ReportBucket.EARNED_INCOME }.sumOf { reports.baseAmount(it) }
        val expense = txns.filter { reports.bucket(it) == ReportBucket.LIVING_EXPENSE }.sumOf { reports.baseAmount(it) }
        val rows = listOf(
            AnswerRow("Linked income", "قبض مرتبط", income),
            AnswerRow("Linked expenses", "مصروف مرتبط", expense),
            AnswerRow("Live profit / loss", "الربح/الخسارة الحالي", income - expense, emphasis = true)
        )
        return Answer(
            "${proj.display(false)}: profit of ${fmt(income - expense, false)} in ${period.en}.",
            "${proj.display(true)}: ربح ${fmt(income - expense, true)} في ${period.ar}.",
            breakdown = rows, period = period, currency = baseCurrency, intent = Intent.SPEND_PROJECT,
            drillIds = txns.map { it.id }
        )
    }

    private fun answerGoalSpend(profileId: Id, period: PeriodWindow, parsed: ParsedQuestion, arabic: Boolean): Answer {
        val goal = parsed.entity?.takeIf { it.type == LinkedType.GOAL } ?: return answerGoals(profileId, arabic)
        val allocations = store.transactions(profileId).filter { it.goalId == goal.id && it.goalAllocation && it.dateMillis in period.range }
        val total = allocations.sumOf { reports.baseAmount(it) }
        val p = insights.goalProgress(profileId, store.goal(goal.id)!!)
        return Answer(
            "You put ${fmt(total, false)} into ${goal.display(false)} in ${period.en}. ${p.percent}% of the target is done.",
            "حجزت ${fmt(total, true)} لهدف ${goal.display(true)} في ${period.ar}. خلص ${p.percent}٪ من الهدف.",
            breakdown = listOf(
                AnswerRow("Allocated in period", "المخصص في الفترة", total, emphasis = true),
                AnswerRow("Saved so far", "اتجمع لحد دلوقتي", p.goal.savedMinor),
                AnswerRow("Remaining", "الفاضل", p.remainingMinor)
            ),
            period = period, currency = baseCurrency, intent = Intent.SPEND_GOAL, drillIds = allocations.map { it.id }
        )
    }

    private fun answerTopCategories(profileId: Id, period: PeriodWindow, arabic: Boolean): Answer {
        val cats = reports.spendByMainCategory(profileId, period.range).take(5)
        if (cats.isEmpty()) return Answer("No expenses recorded in ${period.en}.", "مفيش مصروفات في ${period.ar}.", period = period, missingData = true, intent = Intent.TOP_CATEGORIES)
        val total = reports.periodSummary(profileId, period.range).livingExpenseMinor
        val rows = cats.mapIndexed { i, c ->
            val pct = if (total == 0L) 0 else ((c.totalMinor.toDouble() / total) * 100).toInt()
            AnswerRow("${i + 1}. ${c.name}", "${i + 1}. ${c.name}", c.totalMinor, drillIds = c.transactionIds,
                noteEn = "$pct% of living expenses", noteAr = "$pct٪ من مصروف المعيشة")
        }
        return Answer(
            "Your top spending was ${cats.first().name} at ${fmt(cats.first().totalMinor, false)} in ${period.en}.",
            "أكتر حاجة صرفت عليها ${cats.first().name} بـ ${fmt(cats.first().totalMinor, true)} في ${period.ar}.",
            breakdown = rows, chart = cats.map { it.name to it.totalMinor }, period = period,
            currency = baseCurrency, intent = Intent.TOP_CATEGORIES
        )
    }

    private fun answerGold(profileId: Id, arabic: Boolean): Answer {
        val prices = goldPrices()
        val holdings = Gold.holdings(store.assets(profileId), prices)
        if (holdings.isEmpty()) return Answer("You haven't recorded any gold yet.", "مفيش دهب مسجل لسه.", missingData = true, intent = Intent.GOLD)
        val totals = Gold.totals(store.assets(profileId), prices)
        val rows = holdings.map { h ->
            AnswerRow("${h.asset.name} · ${h.gramsText()} g ${h.karat}K", "${h.asset.name} · ${h.gramsText()} جم عيار ${h.karat}",
                h.currentValueMinor, link = EntityRef(LinkedType.ASSET, h.asset.id, h.asset.name),
                noteEn = "cost ${fmt(h.costBasisMinor, false)} · ${if (h.profitMinor >= 0) "+" else ""}${fmt(h.profitMinor, false)}",
                noteAr = "التكلفة ${fmt(h.costBasisMinor, true)} · ${if (h.profitMinor >= 0) "+" else ""}${fmt(h.profitMinor, true)}")
        }
        return Answer(
            "Your gold is worth ${fmt(totals.valueMinor, false)} (${if (totals.profitMinor >= 0) "+" else ""}${fmt(totals.profitMinor, false)} vs cost).",
            "الدهب بتاعك قيمته ${fmt(totals.valueMinor, true)} (${if (totals.profitMinor >= 0) "+" else ""}${fmt(totals.profitMinor, true)} عن التكلفة).",
            breakdown = rows, currency = baseCurrency, intent = Intent.GOLD,
            actionHint = "gold_prices"
        )
    }

    private fun answerBalances(profileId: Id, arabic: Boolean): Answer {
        val balances = reports.accountBalances(profileId)
        val rows = store.accounts(profileId).filter { !it.archived }.map { a ->
            AnswerRow("${a.name} (${a.currencyCode})", "${a.name} (${a.currencyCode})", balances[a.id] ?: 0L,
                link = EntityRef(LinkedType.ACCOUNT, a.id, a.name))
        }
        val total = balances.values.sum()
        return Answer(
            "Your accounts hold ${fmt(total, false)}.", "حساباتك فيها ${fmt(total, true)}.",
            breakdown = rows + AnswerRow("Total", "الإجمالي", total, emphasis = true),
            currency = baseCurrency, intent = Intent.BALANCES
        )
    }

    /**
     * M26: "what changed this week?" — answered from the Tracker, never from a guess. The digest is
     * computed over the last 7 days ending now, and the breakdown is per module so the user can see
     * *where* the changes happened, not just how many there were.
     */
    private fun answerWhatChanged(profileId: Id, arabic: Boolean): Answer {
        val t = tracker ?: return Answer(
            "The Tracker isn't available in this build, so I can't say what changed.",
            "سجل المتابعة مش متاح هنا، فمش هقدر أقولك إيه اللي اتغير.",
            missingData = true, intent = Intent.WHAT_CHANGED
        )
        val to = clock()
        val from = to - 7L * 24 * 60 * 60 * 1000
        val digest = t.digest(profileId, from, to)
        if (digest.isEmpty()) {
            return Answer(
                "Nothing changed in the last 7 days.",
                "مفيش أي حاجة اتغيرت في آخر ٧ أيام.",
                intent = Intent.WHAT_CHANGED
            )
        }
        val rows = digest.byModule.entries.sortedByDescending { it.value }.map { (module, count) ->
            com.abulkhair.wealthlab.domain.assistant.AnswerRow(
                labelEn = module.replace('_', ' '),
                labelAr = module,
                valueText = count.toString()
            )
        }
        val headlineEn = "${digest.totalEvents} changes in the last 7 days: ${digest.creates} added, ${digest.updates} edited, ${digest.deletes} deleted"
        val headlineAr = "${digest.totalEvents} تغيير في آخر ٧ أيام: ${digest.creates} إضافة، ${digest.updates} تعديل، ${digest.deletes} حذف"
        val assistantNoteEn = if (digest.assistantWrites > 0) " (${digest.assistantWrites} of them written by me through confirmation cards)" else ""
        val assistantNoteAr = if (digest.assistantWrites > 0) " (منها ${digest.assistantWrites} كتبتها أنا بكروت تأكيد)" else ""
        return Answer(
            headlineEn + assistantNoteEn,
            headlineAr + assistantNoteAr,
            breakdown = rows,
            intent = Intent.WHAT_CHANGED
        )
    }

    private fun answerHelp(arabic: Boolean): Answer = Answer(
        "I read only your recorded data, offline. Ask me things like the questions below — I can also create a transaction, budget, goal or repayment for you, always after you confirm.",
        "بقرأ بياناتك المسجلة بس، وبدون إنترنت. اسألني زي الأسئلة اللي تحت — وبقدر أعمللك حركة أو ميزانية أو هدف أو سداد، وبعد تأكيدك دايمًا.",
        templates = suggestionTemplates(arabic), intent = Intent.HELP
    )

    private fun answerUnknown(arabic: Boolean): Answer {
        val options = listOf(
            "How much did I spend this month? / صرفت كام الشهر ده؟",
            "What's my net worth? / صافي ثروتي قد إيه؟",
            "Which debt should I finish first? / أسدد أنهي دين الأول؟"
        )
        return Answer(
            "I couldn't understand that. I answer only from your recorded data. Try one of these:",
            "مش فاهم السؤال ده. بجاوب من بياناتك المسجلة بس. جرّب واحد من دول:",
            templates = options, missingData = true, intent = Intent.UNKNOWN
        )
    }

    fun suggestionTemplates(arabic: Boolean): List<String> = if (arabic) listOf(
        "صرفت كام الشهر ده؟",
        "صافي ثروتي قد إيه؟",
        "أسدد أنهي دين الأول؟",
        "الدهب بتاعي يساوي كام؟",
        "مصروفي على خضروات كام؟",
        "أكتر حاجة صرفت عليها الشهر اللي فات؟"
    ) else listOf(
        "How much did I spend this month?",
        "What's my net worth?",
        "Which debt should I finish first?",
        "How much is my gold worth?",
        "How much did I spend on vegetables?",
        "What did I spend most on last month?"
    )

    // ------------------------------------------------------------------ insights (C7)

    /** Contextual insight banner text per screen. Cheap, derived, always honest. */
    fun insightsFor(profileId: Id, screen: String): List<Insight> {
        val now = clock()
        val zone = WlTime.zone()
        val month = reports.periodSummary(profileId, WlTime.monthRange(WlTime.monthOf(now, zone), zone))
        val out = mutableListOf<Insight>()
        val nw = reports.netWorth(profileId, goldPrices())

        if (screen == "home" || screen == "reports") {
            if (month.earnedIncomeMinor > 0 && month.netCashflowMinor < 0) {
                out += Insight("overspend", "Spending is ${fmt(-month.netCashflowMinor, false)} above income this month.",
                    "المصروف أعلى من القبض الشهر ده بـ ${fmt(-month.netCashflowMinor, true)}.", Insight.Severity.WARN, "reports")
            } else if (month.earnedIncomeMinor > 0) {
                out += Insight("saving", "You kept ${month.savingsRatePct}% of your income this month.",
                    "وفّرت ${month.savingsRatePct}٪ من دخلك الشهر ده.", Insight.Severity.GOOD, "reports")
            } else if (store.transactions(profileId).isEmpty()) {
                out += Insight("first", "Start with one expense — it takes 5 seconds.",
                    "ابدأ بمصروف واحد — بياخد ٥ ثواني.", Insight.Severity.INFO, "ledger")
            }
        }
        if (screen == "home" || screen == "wealth") {
            out += Insight("nw", "Net worth ${fmt(nw.netWorthMinor, false)} = accounts + assets − liabilities.",
                "صافي الثروة ${fmt(nw.netWorthMinor, true)} = حسابات + أصول − التزامات.", Insight.Severity.INFO, "wealth")
        }
        if (screen == "budgets") {
            store.budgets(profileId).forEach { b ->
                val st = insights.budgetStatus(profileId, b, insights.budgetRange(b))
                if (st.over) out += Insight("over_${b.id}", "A budget is ${fmt(st.spentMinor - b.amountMinor, false)} over its limit.",
                    "في ميزانية تعدّت حدها بـ ${fmt(st.spentMinor - b.amountMinor, true)}.", Insight.Severity.WARN, "budgets")
            }
        }
        if (screen == "debts") {
            val next = store.debts(profileId).filter { it.direction == DebtDirection.OWE && !it.closed && it.dueDateMillis != null }
                .minByOrNull { it.dueDateMillis!! }
            if (next != null) out += Insight("next_debt", "Next due: ${next.counterparty} on ${WlTime.formatDate(next.dueDateMillis!!, false)}.",
                "الجاي: ${next.counterparty} يوم ${WlTime.formatDate(next.dueDateMillis!!, true)}.", Insight.Severity.INFO, "debts")
        }
        if (screen == "goals") {
            store.goals(profileId).firstOrNull()?.let { g ->
                val p = insights.goalProgress(profileId, g)
                out += Insight("goal_${g.id}", "${g.name} is ${p.percent}% funded. Save ${fmt(p.monthlyNeededMinor, false)}/month to hit the date.",
                    "${g.name} وصل ${p.percent}٪. وفّر ${fmt(p.monthlyNeededMinor, true)} في الشهر عشان تلحق الموعد.", Insight.Severity.INFO, "goals")
            }
        }
        if (screen == "gold") {
            val t = Gold.totals(store.assets(profileId), goldPrices())
            if (t.costMinor > 0) out += Insight("gold_pl", "Gold is ${fmt(t.profitMinor, false)} vs its cost basis. Prices are the ones you entered.",
                "الدهب ${fmt(t.profitMinor, true)} عن التكلفة. الأسعار هي اللي إنت كتبتها.", Insight.Severity.INFO, "gold")
        }
        return out
    }

    // ------------------------------------------------------------------ write intents (confirmation cards)

    /**
     * Turns "create a budget of 3000 for food" / "سجل سداد 1000 لأحمد" into a structured action the UI
     * renders as an EDITABLE confirmation card. Nothing is written here.
     */
    fun proposeAction(text: String, profileId: Id): ProposedAction? {
        val t = TextNormalizer.normalize(text)
        val arabic = TextNormalizer.isArabic(text)
        val amount = TextNormalizer.firstNumber(text)?.let { Money.fromDecimal(BigDecimal.valueOf(it), baseCurrency) }
        // Budget
        if (TextNormalizer.containsAny(t, listOf("ميزانيه", "ميزانية", "budget"))) {
            val cat = findEntity(text, profileId)?.takeIf { it.type == LinkedType.CATEGORY }
                ?: QuickEntry.parse(text, profileId, store, clock(), baseCurrency).let { d ->
                    d.categoryId?.let { id -> store.category(id)?.let { c -> EntityRef(LinkedType.CATEGORY, c.id, c.name, c.nameAr) } }
                }
            if (amount != null && cat != null) return ProposedAction.Budget(cat, amount, BudgetPeriod.MONTHLY)
        }
        // Debt repayment
        if (TextNormalizer.containsAny(t, listOf("سداد", "سدّد", "سدد", "repay", "pay off"))) {
            val debt = store.debts(profileId).firstOrNull { it.direction == DebtDirection.OWE && !it.closed && TextNormalizer.containsWord(t, it.counterparty) }
            if (amount != null && debt != null) return ProposedAction.Repay(debt, amount)
        }
        // Goal allocation
        if (TextNormalizer.containsAny(t, listOf("احجز", "توفير للهدف", "allocate", "put into goal", "save for"))) {
            val goal = findEntity(text, profileId)?.takeIf { it.type == LinkedType.GOAL }
            if (amount != null && goal != null) return ProposedAction.Allocate(goal, amount)
        }
        // Plain transaction
        if (amount != null) {
            val q = QuickEntry.parse(text, profileId, store, clock(), baseCurrency)
            return ProposedAction.RecordTx(q, q.type)
        }
        return null
    }

    sealed class ProposedAction {
        data class Budget(val category: EntityRef, val amountMinor: Long, val period: BudgetPeriod) : ProposedAction()
        data class Repay(val debt: Debt, val amountMinor: Long) : ProposedAction()
        data class Allocate(val goal: EntityRef, val amountMinor: Long) : ProposedAction()
        data class RecordTx(val draft: QuickDraft, val type: TxType) : ProposedAction()
    }
}
