package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/**
 * The "Demo" profile required by Section 11: 3 months of transactions covering every module,
 * 2 debts, 1 loan, gold + 1 other investment, 2 goals (one sinking fund), 3 budgets, 1 project,
 * a gameya, recurring rent, reminders, a saved filter and multi-currency data.
 *
 * Everything is created THROUGH the AccountingEngine, so demo data obeys exactly the same rules as
 * hand-entered data (that is also what makes F1–F11 testable on it).
 */
class DemoSeeder(
    private val store: AccountingStore,
    private val engine: AccountingEngine,
    private val now: Long = System.currentTimeMillis()
) {

    private val base = "EGP"

    data class Seeded(val userId: Id, val profileId: Id, val accountIds: Map<String, Id>, val cashAccountId: Id)

    fun seed(): Seeded = store.atomic { build() }

    private fun build(): Seeded {
        val uid = store.insertUser(User(name = "Demo User", avatarColor = 0xFF216A85, createdAt = now, isDemo = true))
        val pid = store.insertProfile(Profile(userId = uid, name = "Demo · تجريبي", color = 0xFF65A7C2, createdAt = now))
        engine.setBaseCurrency(pid, base)
        val cats = SeedCatalogue.seed(store, pid)
        SeedCatalogue.starterTags.forEach { store.insertTag(Tag(profileId = pid, name = it)) }
        fun cat(key: String): Id? = cats[key]?.id
        fun sub(main: String, i: Int): Id? = cats[SeedCatalogue.subKey(main, i)]?.id

        val cash = store.insertAccount(Account(profileId = pid, name = "Cash", type = AccountType.CASH, currencyCode = "EGP", openingBalanceMinor = 2_000_00L, sortOrder = 0))
        val bank = store.insertAccount(Account(profileId = pid, name = "Bank", type = AccountType.BANK, currencyCode = "EGP", openingBalanceMinor = 18_000_00L, sortOrder = 1))
        val wallet = store.insertAccount(Account(profileId = pid, name = "Wallet", type = AccountType.WALLET, currencyCode = "EGP", openingBalanceMinor = 500_00L, sortOrder = 2))
        val usd = store.insertAccount(Account(profileId = pid, name = "USD savings", type = AccountType.SAVINGS, currencyCode = "USD", openingBalanceMinor = 300_00L, sortOrder = 3))
        store.insertExchangeRate(ExchangeRate(profileId = pid, fromCode = "USD", toCode = "EGP", rate = BigDecimal("48.50"), updatedAt = now))
        store.insertExchangeRate(ExchangeRate(profileId = pid, fromCode = "EUR", toCode = "EGP", rate = BigDecimal("52.40"), updatedAt = now))

        val zone = WlTime.zone()
        val thisMonth = YearMonth.now(zone)
        fun day(monthsBack: Long, dayOfMonth: Int): Long {
            val ym = thisMonth.minusMonths(monthsBack)
            val d = LocalDate.of(ym.year, ym.month, dayOfMonth.coerceAtMost(ym.lengthOfMonth()))
            return WlTime.startOfDayMillis(d, zone)
        }

        // ---------------- 3 months of movements ----------------
        for (m in 2 downTo 0) {
            val mb = m.toLong()
            // salary
            engine.record(TxDraft(pid, bank, TxType.INCOME, 20_000_00L, categoryId = cat("seed_salary"),
                note = if (m == 0) "Salary — October" else "Salary", dateMillis = day(mb, 1), tagNames = listOf("work")))
            // side income (clinic work, per the Quick Entry example)
            engine.record(TxDraft(pid, cash, TxType.INCOME, 3_500_00L, categoryId = cat("seed_freelance"),
                note = "Clinic shifts", dateMillis = day(mb, 12), tagNames = listOf("work")))
            // rent (recurring rule generates the current month too, so skip month 0 rent)
            if (m > 0) engine.record(TxDraft(pid, bank, TxType.EXPENSE, 6_000_00L, categoryId = cat("seed_rent"),
                note = "Apartment rent", dateMillis = day(mb, 3), tagNames = listOf("monthly")))
            // food
            engine.record(TxDraft(pid, cash, TxType.EXPENSE, 2_400_00L, categoryId = sub("seed_food", 0),
                note = "Groceries", dateMillis = day(mb, 5)))
            engine.record(TxDraft(pid, cash, TxType.EXPENSE, 380_00L, categoryId = sub("seed_food", 1),
                note = "Vegetables", dateMillis = day(mb, 7), tagNames = listOf("family")))
            engine.record(TxDraft(pid, cash, TxType.EXPENSE, 900_00L, categoryId = sub("seed_food", 2),
                note = "Meat & chicken", dateMillis = day(mb, 9)))
            engine.record(TxDraft(pid, wallet, TxType.EXPENSE, 240_00L, categoryId = sub("seed_food", 3),
                note = "Dinner out", dateMillis = day(mb, 14)))
            // bills
            engine.record(TxDraft(pid, bank, TxType.EXPENSE, 430_00L, categoryId = sub("seed_bills", 0),
                note = "Electricity", dateMillis = day(mb, 10)))
            engine.record(TxDraft(pid, bank, TxType.EXPENSE, 260_00L, categoryId = sub("seed_bills", 3),
                note = "Internet", dateMillis = day(mb, 11)))
            // transport
            engine.record(TxDraft(pid, cash, TxType.EXPENSE, 800_00L, categoryId = sub("seed_transport", 1),
                note = "Fuel", dateMillis = day(mb, 6)))
            engine.record(TxDraft(pid, wallet, TxType.EXPENSE, 150_00L, categoryId = sub("seed_transport", 2),
                note = "Metro & taxi", dateMillis = day(mb, 16)))
            // health, cosmetics, fun, education
            engine.record(TxDraft(pid, cash, TxType.EXPENSE, 650_00L, categoryId = sub("seed_health", 1),
                note = "Pharmacy", dateMillis = day(mb, 18)))
            engine.record(TxDraft(pid, wallet, TxType.EXPENSE, 320_00L, categoryId = sub("seed_cosmetics", 1),
                note = "Haircut", dateMillis = day(mb, 20)))
            engine.record(TxDraft(pid, bank, TxType.EXPENSE, 199_00L, categoryId = sub("seed_fun", 1),
                note = "Streaming", dateMillis = day(mb, 21)))
            engine.record(TxDraft(pid, cash, TxType.EXPENSE, 1_200_00L, categoryId = sub("seed_education", 0),
                note = "School fees", dateMillis = day(mb, 22), tagNames = listOf("family", "monthly")))
            // family
            engine.record(TxDraft(pid, cash, TxType.EXPENSE, 700_00L, categoryId = sub("seed_family", 1),
                note = "Wedding gift", dateMillis = day(mb, 24)))
            // savings goal allocation (excluded from living expenses, R10)
            if (m == 2) {
                // created after goals below; handled there
            }
        }

        // ---------------- goals ----------------
        val goalUmrah = store.insertGoal(Goal(profileId = pid, name = "Umrah trip", targetMinor = 60_000_00L, savedMinor = 0L,
            deadlineMillis = day(-6, 1), color = 0xFF65A7C2, isSinkingFund = false))
        val goalCar = store.insertGoal(Goal(profileId = pid, name = "Car maintenance fund", targetMinor = 15_000_00L, savedMinor = 0L,
            deadlineMillis = day(-3, 1), color = 0xFF216A85, isSinkingFund = true, linkedCategoryId = cat("seed_bills"),
            monthlySuggestionMinor = 2_500_00L))
        engine.allocateToGoal(pid, bank, goalUmrah, 5_000_00L, "Monthly Umrah saving", day(2, 2))
        engine.allocateToGoal(pid, bank, goalUmrah, 5_000_00L, "Monthly Umrah saving", day(1, 2))
        engine.allocateToGoal(pid, cash, goalUmrah, 5_000_00L, "Monthly Umrah saving", day(0, 2))
        engine.allocateToGoal(pid, bank, goalCar, 1_500_00L, "Sinking fund — car", day(1, 6))
        engine.allocateToGoal(pid, bank, goalCar, 1_500_00L, "Sinking fund — car", day(0, 6))

        // ---------------- project ----------------
        val projectId = store.insertProject(Project(profileId = pid, name = "Small shop", note = "Buying and reselling household goods"))
        engine.record(TxDraft(pid, bank, TxType.EXPENSE, 4_000_00L, categoryId = cat("seed_projects"), note = "Opening stock",
            dateMillis = day(2, 15), projectId = projectId))
        engine.record(TxDraft(pid, cash, TxType.INCOME, 2_600_00L, categoryId = cat("seed_other_income"), note = "Shop sales week 1",
            dateMillis = day(1, 15), projectId = projectId))
        engine.record(TxDraft(pid, cash, TxType.INCOME, 3_100_00L, categoryId = cat("seed_other_income"), note = "Shop sales week 2",
            dateMillis = day(0, 15), projectId = projectId))

        // ---------------- budgets ----------------
        store.insertBudget(Budget(profileId = pid, categoryId = cat("seed_food")!!, amountMinor = 6_000_00L, startDateMillis = day(0, 1)))
        store.insertBudget(Budget(profileId = pid, categoryId = cat("seed_transport")!!, amountMinor = 1_500_00L, startDateMillis = day(0, 1)))
        store.insertBudget(Budget(profileId = pid, categoryId = cat("seed_bills")!!, amountMinor = 1_200_00L, startDateMillis = day(0, 1)))

        // ---------------- borrowing + debts (R2, R3) ----------------
        val ahmed = engine.borrow(pid, bank, 5_000_00L, "Ahmed", "Borrowed for the shop", day(2, 10), day(-5, 1)).debtId!!
        engine.repayDebt(pid, bank, ahmed, 1_000_00L, "First installment", day(1, 10))

        val carLoanDebt = store.insertDebt(Debt(profileId = pid, counterparty = "Car installments", direction = DebtDirection.OWE,
            principalMinor = 12_000_00L, remainingMinor = 9_000_00L, currencyCode = base, startDateMillis = day(2, 1),
            dueDateMillis = day(-9, 1), installmentMinor = 1_500_00L, note = "6 installments left"))
        engine.record(TxDraft(pid, bank, TxType.DEBT_PRINCIPAL_PAYMENT, 1_500_00L, categoryId = cat("seed_debt"),
            note = "Car installment", dateMillis = day(0, 8), debtId = carLoanDebt, dueDateMillis = day(-9, 1)))
        engine.record(TxDraft(pid, bank, TxType.FINANCING_COST, 320_00L, categoryId = cat("seed_debt"),
            note = "Installment interest", dateMillis = day(0, 8), debtId = carLoanDebt))
        // a reminder for the next installment
        store.insertReminder(Reminder(profileId = pid, title = "Car installment", body = "1,500 EGP due",
            triggerMillis = day(-1, 8), linkedType = LinkedType.DEBT, linkedId = carLoanDebt))

        // ---------------- lending (R4) ----------------
        val mona = engine.lend(pid, cash, 2_000_00L, "Mona", "Lent for her tuition", day(1, 20)).debtId!!
        engine.receiveLoanRepayment(pid, cash, mona, 500_00L, day(0, 20))

        // ---------------- assets: gold, other investment (R1, R5) ----------------
        val prices = Gold.defaultPrices()
        val goldBar = engine.buyGold(pid, cash, Asset(
            profileId = pid, kind = AssetKind.GOLD_BAR, name = "10 g bar 21K", manufacturer = "BTC",
            gramsMilli = 10_000, karat = 21, gramPriceMinor = 355_000L, workmanshipMinor = 50_000L,
            purchaseDateMillis = day(1, 18), currencyCode = base
        ), day(1, 18)).assetId!!
        val coin = engine.buyGold(pid, bank, Asset(
            profileId = pid, kind = AssetKind.GOLD_COIN, name = "Gold coin (pound)", manufacturer = "Cairo Mint",
            gramsMilli = 8_500, karat = 21, gramPriceMinor = 340_000L, workmanshipMinor = 10_000L,
            purchaseDateMillis = day(2, 18), currencyCode = base
        ), day(2, 18)).assetId!!
        store.insertAsset(Asset(profileId = pid, kind = AssetKind.GOLD_SCRAP, name = "Scrap gold (old rings)",
            gramsMilli = 4_200, karat = 18, gramPriceMinor = 300_000L, workmanshipMinor = 0L,
            purchaseTotalMinor = 1_260_00L, currentValueMinor = 1_260_00L, purchaseDateMillis = day(2, 25)))
        store.insertInvestment(Investment(profileId = pid, name = "Egyptian treasury bills", type = "Fixed income",
            costMinor = 10_000_00L, currentValueMinor = 11_200_00L, note = "Manual estimate"))
        // F6-style sale: a small coin bought at 15,000 sold for 17,500 (realised +2,500)
        val soldCoin = engine.buyGold(pid, cash, Asset(
            profileId = pid, kind = AssetKind.GOLD_COIN, name = "Quarter pound coin", manufacturer = "Cairo Mint",
            gramsMilli = 2_000, karat = 21, gramPriceMinor = 750_000L, workmanshipMinor = 0L,
            purchaseDateMillis = day(2, 20), currencyCode = base
        ), day(2, 20)).assetId!!
        engine.sellAsset(pid, cash, soldCoin, 17_500_00L, day(0, 5))

        // ---------------- gameya (M23 / F11): 12 members, 500/month, position 4 ----------------
        engine.createGameya(
            Gameya(profileId = pid, name = "Family gameya", contributionMinor = 500_00L, memberCount = 12, myPosition = 4,
                startMonthMillis = day(2, 1), currencyCode = base),
            listOf("Hany", "Samir", "Noha", "Me", "Hoda", "Tarek", "Amal", "Sherif", "Dina", "Khaled", "Maged", "Yasmin")
        )
        val gameya = store.gameyas(pid).first()
        val rounds = store.rounds(gameya.id)
        // pay rounds 1 and 2 (user is position 4, pays every round except their own payout round)
        engine.payGameyaContribution(rounds[0].id, cash, day(2, 4))
        engine.payGameyaContribution(rounds[1].id, cash, day(1, 4))

        // ---------------- recurring rule: rent ----------------
        val rentTemplate = """{"type":"EXPENSE","amountMinor":600000,"accountId":$bank,"categoryId":${cat("seed_rent")},"note":"Apartment rent"}"""
        store.insertRecurringRule(RecurringRule(profileId = pid, templateJson = rentTemplate, frequency = Frequency.MONTHLY,
            interval = 1, nextRunMillis = day(0, 3), active = true, title = "Apartment rent"))
        // gym subscription, weekly
        val gymTemplate = """{"type":"EXPENSE","amountMinor":15000,"accountId":$wallet,"categoryId":${cat("seed_fun")},"note":"Gym"}"""
        store.insertRecurringRule(RecurringRule(profileId = pid, templateJson = gymTemplate, frequency = Frequency.WEEKLY,
            interval = 1, nextRunMillis = day(0, 1), active = true, title = "Gym"))

        // ---------------- reminder for a budget ----------------
        store.insertReminder(Reminder(profileId = pid, title = "Check food budget", body = "You are close to the monthly limit",
            triggerMillis = now + 2L * 86_400_000L, linkedType = LinkedType.BUDGET, linkedId = store.budgets(pid).first().id))

        // ---------------- learned alias (M21) ----------------
        store.insertAlias(AliasRule(profileId = pid, phrase = "خضروات", categoryId = cat("seed_food")!!, subCategoryId = sub("seed_food", 1)))

        return Seeded(uid, pid, mapOf("cash" to cash, "bank" to bank, "wallet" to wallet, "usd" to usd, "goldBar" to goldBar, "coin" to coin), cash)
    }
}
