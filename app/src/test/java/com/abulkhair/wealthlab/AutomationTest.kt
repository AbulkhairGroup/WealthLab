package com.abulkhair.wealthlab

import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.domain.recurring.RecurringEngine
import com.abulkhair.wealthlab.security.PinHasher
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Step 8/9 checkpoints: recurring rules generate exactly once, reminders fire, app lock hashing. */
class AutomationTest {

    private lateinit var store: InMemoryAccountingStore
    private lateinit var engine: AccountingEngine
    private var pid: Long = 0
    private var cash: Long = 0
    private val now: Long = WlTime.startOfDayMillis(LocalDate.of(2026, 11, 28)).plus(9 * 3600_000L)

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        engine = AccountingEngine(store) { now }
        val uid = store.insertUser(User(name = "A", avatarColor = 0))
        pid = store.insertProfile(Profile(userId = uid, name = "P", color = 0))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 10_000_00L))
    }

    private fun rule(nextRun: Long, freq: Frequency = Frequency.MONTHLY, end: Long? = null, interval: Int = 1): RecurringRule {
        val template = RecurringEngine.Template(TxType.EXPENSE, 600_00L, cash,
            categoryId = store.categories(pid).first { it.key == "seed_rent" }.id, note = "Rent").toJson()
        val id = store.insertRecurringRule(RecurringRule(profileId = pid, templateJson = template, frequency = freq,
            interval = interval, nextRunMillis = nextRun, endDateMillis = end, title = "Rent"))
        return store.recurringRules(pid).first { it.id == id }
    }

    @Test fun nextRunPreservesTimeOfDayAndClampsMonths() {
        val jan31 = WlTime.startOfDayMillis(LocalDate.of(2026, 1, 31)).plus(9 * 3600_000L)
        val next = RecurringEngine.nextRun(jan31, Frequency.MONTHLY, 1)
        val d = WlTime.toLocalDateTime(next)
        Assert.assertEquals(2, d.monthValue)
        Assert.assertEquals(28, d.dayOfMonth) // 2026 is not a leap year
        Assert.assertEquals(LocalTime.of(9, 0), d.toLocalTime())
        // weekly + interval
        Assert.assertEquals(WlTime.toLocalDate(now).plusWeeks(2), WlTime.toLocalDate(RecurringEngine.nextRun(now, Frequency.WEEKLY, 2)))
        // yearly
        Assert.assertEquals(WlTime.toLocalDate(now).plusYears(1), WlTime.toLocalDate(RecurringEngine.nextRun(now, Frequency.YEARLY, 1)))
    }

    @Test fun step9_ruleWithNextRunInThePastGeneratesExactlyOnce() {
        val past = now - 45L * 86_400_000L
        val r = rule(past)
        val first = RecurringEngine.runRule(store, engine, store.recurringRules(pid).first { it.id == r.id }, now)
        Assert.assertTrue("a missed month must be caught up", first.generated >= 1)
        Assert.assertTrue(first.newNextRun!! > now)
        val generatedIds = store.transactions(pid).filter { it.recurringRuleId == r.id }
        Assert.assertEquals(first.generated, generatedIds.size)

        // running again immediately generates nothing new (idempotent)
        val second = RecurringEngine.runRule(store, engine, store.recurringRules(pid).first { it.id == r.id }, now)
        Assert.assertEquals(0, second.generated)
        Assert.assertEquals(generatedIds.size, store.transactions(pid).count { it.recurringRuleId == r.id })
    }

    @Test fun step9_pausedRuleNeverGeneratesAndEndDateStopsIt() {
        val paused = rule(now - 86_400_000L).let { store.updateRecurringRule(it.copy(active = false)); store.recurringRules(pid).first { x -> x.id == it.id } }
        Assert.assertEquals(0, RecurringEngine.runRule(store, engine, paused, now).generated)
        store.updateRecurringRule(paused.copy(active = true))

        val ending = rule(now - 40L * 86_400_000L, end = now - 20L * 86_400_000L)
        val report = RecurringEngine.runRule(store, engine, store.recurringRules(pid).first { it.id == ending.id }, now)
        val after = store.recurringRules(pid).first { it.id == ending.id }
        Assert.assertFalse("a finished rule must deactivate itself", after.active)
        store.transactions(pid).filter { it.recurringRuleId == ending.id }.forEach {
            Assert.assertTrue(it.dateMillis <= now - 20L * 86_400_000L)
        }
    }

    @Test fun step9_runDueForProfileHandlesManyRulesAtomically() {
        rule(now - 5L * 86_400_000L, Frequency.DAILY)
        rule(now - 10L * 86_400_000L, Frequency.WEEKLY)
        val reports = RecurringEngine.runDueForProfile(store, engine, pid, now)
        Assert.assertEquals(2, reports.size)
        Assert.assertTrue(reports.all { it.failures.isEmpty() })
        Assert.assertTrue(store.transactions(pid).size >= 2)
        // every generated movement keeps its rule link (Section 8b)
        Assert.assertTrue(store.transactions(pid).all { it.recurringRuleId != null })
    }

    @Test fun remindersAreLinkedAndOrdered() {
        val debtId = engine.borrow(pid, cash, 1_000_00L, "Bank").debtId!!
        store.insertReminder(Reminder(profileId = pid, title = "Installment due", triggerMillis = now + 1000L,
            linkedType = LinkedType.DEBT, linkedId = debtId))
        store.insertReminder(Reminder(profileId = pid, title = "Later", triggerMillis = now + 100_000L))
        val reminders = store.reminders(pid)
        Assert.assertEquals("Installment due", reminders.first().title)
        Assert.assertEquals(debtId, reminders.first().linkedId)
        Assert.assertFalse(reminders.first().done)
    }

    @Test fun pinIsSaltedHashedAndNeverStoredInPlaintext() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("4821", salt)
        Assert.assertFalse(hash.contains("4821"))
        Assert.assertEquals(64, hash.length) // 32-byte digest as hex
        Assert.assertTrue(PinHasher.verify("4821", salt, hash))
        Assert.assertFalse(PinHasher.verify("4822", salt, hash))
        // a different salt produces a different hash for the same PIN
        Assert.assertNotEquals(hash, PinHasher.hash("4821", PinHasher.newSalt()))
        Assert.assertTrue(PinHasher.isValidPin("1234"))
        Assert.assertFalse(PinHasher.isValidPin("12"))
    }

    @Test fun userPinProtectsALocalSpace() {
        val salt = PinHasher.newSalt()
        val uid = store.insertUser(User(name = "Wife", avatarColor = 0, pinHash = PinHasher.hash("9999", salt), pinSalt = salt))
        val u = store.user(uid)!!
        Assert.assertTrue(u.hasPin)
        Assert.assertTrue(PinHasher.verify("9999", u.pinSalt!!, u.pinHash!!))
        Assert.assertFalse(PinHasher.verify("0000", u.pinSalt!!, u.pinHash!!))
        Assert.assertFalse(store.user(store.users().first().id)!!.hasPin)
    }
}
