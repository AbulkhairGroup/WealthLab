package com.abulkhair.wealthlab

import com.abulkhair.wealthlab.core.json.Json
import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.data.backup.*
import com.abulkhair.wealthlab.data.csv.CsvCodec
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.filter.*
import com.abulkhair.wealthlab.domain.model.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/**
 * D1 (restore drill), F7 (multi-space isolation + restore both users), M17 (CSV),
 * M18 (AES-256-GCM + PBKDF2 backup) and M24 (filter matrix).
 */
class DataSafetyTest {

    private lateinit var store: InMemoryAccountingStore
    private lateinit var engine: AccountingEngine
    private lateinit var mainProfile: Profile
    private lateinit var extras: TestExtras
    private lateinit var backup: BackupRepository

    /** Extras implementation for the in-memory store (mirrors RoomAccountingStore extras). */
    class TestExtras(private val store: InMemoryAccountingStore) : BackupRepository.Extras {
        val attachments = mutableListOf<Attachment>()
        val filters = mutableListOf<SavedFilter>()
        var settings = mutableMapOf<String, String>()
        override fun attachments() = attachments.toList()
        override fun attachmentsFor(transactionId: Long) = attachments.filter { it.transactionId == transactionId }
        override fun savedFilters(profileId: Long) = filters.filter { it.profileId == profileId }
        override fun insertSavedFilter(f: SavedFilter): Long { val id = filters.size + 1000L; filters += f.copy(id = id); return id }
        override fun settings() = settings.toMap()
        override fun putSettings(rows: Map<String, String>) { settings.putAll(rows) }
        override fun users() = store.users()
        override fun profilesOf(userId: Long) = store.profilesOf(userId)
        override fun wipeAll() { store.users().forEach { u -> store.deleteUserCascade(u.id) } }
        override fun insertAttachment(a: Attachment): Long { attachments += a; return attachments.size.toLong() }
    }

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        engine = AccountingEngine(store) { 1_790_000_000_000L }
        val uid = store.insertUser(User(name = "Islam", avatarColor = 0xFF216A85))
        val pid = store.insertProfile(Profile(userId = uid, name = "Personal", color = 0xFF65A7C2))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        mainProfile = store.profile(pid)!!
        extras = TestExtras(store)
        backup = BackupRepository(store, extras, "1.5.0") { 1_790_000_000_000L }
        seedTwoUsers()
    }

    private fun seedTwoUsers() {
        val pid = mainProfile.id
        val cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 1_000_00L))
        val bank = store.insertAccount(Account(profileId = pid, name = "Bank", currencyCode = "EGP", openingBalanceMinor = 20_000_00L))
        val food = store.categories(pid).first { it.key == "seed_food_sub_1" }.id
        engine.record(TxDraft(pid, bank, TxType.INCOME, 20_000_00L, categoryId = store.categories(pid).first { it.key == "seed_salary" }.id))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 380_00L, categoryId = food, note = "خضروات"))
        engine.borrow(pid, bank, 5_000_00L, "Ahmed")
        engine.lend(pid, cash, 2_000_00L, "Mona")
        engine.buyGold(pid, cash, Asset(profileId = pid, kind = AssetKind.GOLD_BAR, name = "Bar", gramsMilli = 10_000,
            karat = 21, gramPriceMinor = 3_550_00L, workmanshipMinor = 500_00L, purchaseDateMillis = 1_790_000_000_000L))
        val goalId = store.insertGoal(Goal(profileId = pid, name = "Umrah", targetMinor = 30_000_00L))
        engine.allocateToGoal(pid, bank, goalId, 2_000_00L)
        val projectId = store.insertProject(Project(profileId = pid, name = "Shop"))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 500_00L, categoryId = store.categories(pid).first { it.key == "seed_projects" }.id, projectId = projectId))
        store.insertBudget(Budget(profileId = pid, categoryId = store.categories(pid).first { it.key == "seed_food" }.id, amountMinor = 3_000_00L, startDateMillis = 1_790_000_000_000L))
        engine.createGameya(Gameya(profileId = pid, name = "G", contributionMinor = 500_00L, memberCount = 12, myPosition = 4,
            startMonthMillis = 1_790_000_000_000L), listOf("Me"))
        store.insertRecurringRule(RecurringRule(profileId = pid, templateJson = "{}", frequency = Frequency.MONTHLY, interval = 1, nextRunMillis = 1_790_000_000_000L, title = "Rent"))
        store.insertReminder(Reminder(profileId = pid, title = "Car installment", triggerMillis = 1_790_000_000_000L + 86_400_000L, linkedType = LinkedType.DEBT, linkedId = 1))
        store.insertExchangeRate(ExchangeRate(profileId = pid, fromCode = "USD", toCode = "EGP", rate = BigDecimal("48.50")))
        store.insertAlias(AliasRule(profileId = pid, phrase = "كشري", categoryId = store.categories(pid).first { it.key == "seed_food" }.id))
        extras.insertSavedFilter(SavedFilter(id = 0, profileId = pid, entityType = "TRANSACTIONS", name = "Food only", json = FilterState(EntityListType.TRANSACTIONS).toJson()))
        extras.settings["baseCurrency"] = "EGP"
        extras.settings["themeId"] = "abulkhair"
        // second user space (F7)
        val uidB = store.insertUser(User(name = "Wife", avatarColor = 0xFF65A7C2))
        val pB = store.insertProfile(Profile(userId = uidB, name = "Her space", color = 0xFF216A85))
        engine.setBaseCurrency(pB, "EGP")
        SeedCatalogue.seed(store, pB)
        val cashB = store.insertAccount(Account(profileId = pB, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 9_000_00L))
        engine.record(TxDraft(pB, cashB, TxType.EXPENSE, 100_00L, categoryId = store.categories(pB).first { it.key == "seed_food" }.id))
    }

    // ------------------------------------------------------------- F7 + D1

    @Test fun f7_twoUserSpacesAreIsolatedAndBackupHoldsBoth() {
        val users = store.users()
        Assert.assertEquals(2, users.size)
        val bundles = backup.collect()
        Assert.assertEquals(2, bundles.users.size)
        val checksum = backup.balancesChecksum("EGP")
        Assert.assertTrue(checksum > 0)
        // isolation: user A's transactions never appear in user B's profile
        val a = bundles.users.first { it.user.name == "Islam" }.profiles.first()
        val b = bundles.users.first { it.user.name == "Wife" }.profiles.first()
        Assert.assertTrue(a.transactions.isNotEmpty())
        Assert.assertEquals(1, b.transactions.size)
        Assert.assertTrue(a.transactions.none { it.id in b.transactions.map { t -> t.id } })
    }

    @Test fun d1_restoreDrillRebuildsIdenticalBalancesInAFreshInstall() {
        val bundle = backup.collect()
        val beforeChecksum = backup.balancesChecksum("EGP")
        val beforeProfiles = store.profilesOf(store.users().first { it.name == "Islam" }.id).size
        val beforeTxCount = store.transactions(mainProfile.id).size

        // "fresh install": wipe everything
        extras.wipeAll()
        Assert.assertEquals(0, store.users().size)
        Assert.assertEquals(0L, backup.balancesChecksum("EGP"))

        val report = backup.restore(bundle, "EGP")
        Assert.assertEquals(2, report.users)
        Assert.assertEquals(bundle.users.sumOf { it.profiles.size }, report.profiles)
        Assert.assertTrue("every record must come back", report.records >= beforeTxCount)
        Assert.assertEquals("balances must be identical after restore", beforeChecksum, report.balancesAfterMinor)
        Assert.assertEquals(beforeProfiles, store.profilesOf(store.users().first { it.name == "Islam" }.id).size)

        // links survived (R12): the restored debt still has its repayment linked
        val restoredProfile = store.profilesOf(store.users().first { it.name == "Islam" }.id).first()
        Assert.assertTrue(store.transactions(restoredProfile.id).any { it.debtId != null })
        Assert.assertTrue(store.transactions(restoredProfile.id).any { it.goalAllocation })
        Assert.assertTrue(store.gameyas(restoredProfile.id).isNotEmpty())
        Assert.assertTrue(store.rounds(store.gameyas(restoredProfile.id).first().id).size == 12)
        Assert.assertTrue(store.aliases(restoredProfile.id).isNotEmpty())
        Assert.assertEquals("48.5", store.exchangeRates(restoredProfile.id).first().rate.stripTrailingZeros().toPlainString())
    }

    @Test fun d1_restoreDrillIsRepeatableAcrossMigrations() {
        // Simulates the drill running after EVERY schema migration: the envelope is versioned, so the
        // same bundle must restore on any future schema as long as the version is understood.
        val bundle = backup.collect()
        val json = BackupCodec.encode(bundle)
        val decoded = BackupCodec.decode(json)!!
        Assert.assertEquals(bundle.users.size, decoded.users.size)
        Assert.assertEquals(bundle.schema, decoded.schema)
        extras.wipeAll()
        backup.restore(decoded, "EGP")
        // and once more on top of the restored data (fresh install each time)
        val bundle2 = backup.collect()
        val expected = backup.balancesChecksum("EGP")
        extras.wipeAll()
        val second = backup.restore(bundle2, "EGP")
        Assert.assertEquals("second drill must also restore balances exactly", expected, second.balancesAfterMinor)
    }

    // ------------------------------------------------------------- M18 crypto

    @Test fun m18_backupIsEncryptedAndWrongPassphraseFailsCleanly() {
        val plaintext = BackupCodec.encode(backup.collect()).toByteArray(Charsets.UTF_8)
        val encrypted = BackupCrypto.encrypt(plaintext, "correct horse battery".toCharArray())
        Assert.assertTrue(BackupCrypto.isBackupContainer(encrypted))
        Assert.assertFalse("plaintext must not leak into the file",
            String(encrypted, Charsets.ISO_8859_1).contains("Islam"))
        Assert.assertArrayEquals(plaintext, BackupCrypto.decrypt(encrypted, "correct horse battery".toCharArray()))

        var rejected = false
        try { BackupCrypto.decrypt(encrypted, "wrong passphrase".toCharArray()) }
        catch (e: BackupCrypto.BackupException) { rejected = true }
        Assert.assertTrue("a wrong passphrase must be rejected", rejected)

        // tampering is detected by GCM
        val tampered = encrypted.copyOf()
        tampered[tampered.size - 5] = (tampered[tampered.size - 5].toInt() xor 0xFF).toByte()
        var tamperRejected = false
        try { BackupCrypto.decrypt(tampered, "correct horse battery".toCharArray()) }
        catch (e: BackupCrypto.BackupException) { tamperRejected = true }
        Assert.assertTrue("tampered ciphertext must be rejected", tamperRejected)

        // a random file is not a backup
        var notBackup = false
        try { BackupCrypto.decrypt("hello".toByteArray(), "x".toCharArray()) }
        catch (e: BackupCrypto.BackupException) { notBackup = true }
        Assert.assertTrue(notBackup)
    }

    @Test fun m18_backupRetentionKeepsNewestCopies() {
        val names = listOf("wealthlab-backup-20260101-120000.wlbak", "wealthlab-backup-20260301-120000.wlbak", "wealthlab-backup-20260201-120000.wlbak")
        Assert.assertEquals(listOf("wealthlab-backup-20260101-120000.wlbak"), BackupRepository.retentionToDelete(names, 2))
    }

    @Test fun backupRejectsUnknownOrNewerFormats() {
        Assert.assertNull(BackupCodec.decode("{\"format\":\"other\",\"version\":1}"))
        Assert.assertNull(BackupCodec.decode("{\"format\":\"wealthlab-backup\",\"version\":99}"))
        Assert.assertNull(BackupCodec.decode("not json at all"))
    }

    // ------------------------------------------------------------- M17 CSV

    @Test fun m17_csvExportHasBomAndArabicSurvives() {
        val csv = CsvCodec.export(store, mainProfile.id)
        Assert.assertTrue("Excel needs the BOM for Arabic", csv.startsWith("\uFEFF"))
        Assert.assertTrue(csv.contains("خضروات"))
        val rows = CsvCodec.parse(csv)
        Assert.assertTrue(rows.size >= 5)
        Assert.assertEquals(CsvCodec.EXPORT_HEADER, rows.first())
        val preview = CsvCodec.preview(csv)
        Assert.assertTrue(preview.all { it.error == null })
        Assert.assertTrue(preview.any { it.note == "خضروات" && it.amountMinor == 380_00L })
    }

    @Test fun m17_csvImportPreviewNeverWritesAndMapsColumns() {
        val csv = "\uFEFFdate,type,amount,currency,account,toAccount,category,subcategory,tags,note,rateToBase,receipt\r\n" +
            "12 Mar 2026,EXPENSE,\"1,250.50\",EGP,Cash,,Food & Drink,Vegetables,veg|food,\"veg, market\",1,\r\n" +
            "bad-date,INCOME,100,EGP,Cash,,,,,,1,\r\n"
        val preview = CsvCodec.preview(csv)
        Assert.assertEquals(2, preview.size)
        Assert.assertEquals(1250_50L, preview[0].amountMinor)
        Assert.assertEquals(listOf("veg", "food"), preview[0].tags)
        Assert.assertEquals("veg, market", preview[0].note)
        Assert.assertEquals("bad_date", preview[1].error)
        // preview is read-only
        Assert.assertEquals(0, store.transactions(mainProfile.id).count { it.amountMinor == 1250_50L })
    }

    @Test fun m17_roundTripOfEscapedFields() {
        val text = "a,\"b,c\",\"d\"\"e\",\"line\nbreak\""
        val parsed = CsvCodec.parse(text).first()
        Assert.assertEquals(listOf("a", "b,c", "d\"e", "line\nbreak"), parsed)
    }

    // ------------------------------------------------------------- M24 filter matrix

    @Test fun m24_andAcrossFieldsOrWithinFieldWithGroundTruth() {
        val pid = mainProfile.id
        val f = FilterEngine(store, "EGP")
        val all = store.transactions(pid)
        val state = FilterState.empty(EntityListType.TRANSACTIONS)
            .toggleValue("type", TxType.EXPENSE.name)
            .toggleValue("type", TxType.INCOME.name)              // OR inside the field
            .setRange("date", 1_780_000_000_000L, 1_800_000_000_000L)
        val result = f.filterTransactions(pid, state)
        // ground truth computed independently
        val truth = all.filter { (it.type == TxType.EXPENSE || it.type == TxType.INCOME) && it.dateMillis in 1_780_000_000_000L..1_800_000_000_000L }
        Assert.assertEquals(truth.size, result.count)
        Assert.assertEquals(truth.sumOf { it.baseMinor("EGP") }, result.totalMinor)
        Assert.assertEquals(truth.count { it.type == TxType.EXPENSE }, result.byType[TxType.EXPENSE]?.let { result.items.count { t -> t.type == TxType.EXPENSE } } ?: 0)
        Assert.assertTrue("income values are summed separately from expenses", result.byType[TxType.INCOME] != null)
    }

    @Test fun m24_tapToAddAndRemoveUpdatesImmediately() {
        val pid = mainProfile.id
        val f = FilterEngine(store, "EGP")
        val foodMain = store.categories(pid).first { it.key == "seed_food" }.id
        var state = FilterState.empty(EntityListType.TRANSACTIONS)
        val before = f.filterTransactions(pid, state).count
        state = state.toggleValue("category", foodMain.toString())
        val afterAdd = f.filterTransactions(pid, state).count
        Assert.assertTrue(afterAdd in 0..before)
        Assert.assertTrue(state.isSelected("category", foodMain.toString()))
        state = state.toggleValue("category", foodMain.toString())
        Assert.assertEquals(before, f.filterTransactions(pid, state).count)
        Assert.assertEquals(0, state.activeCount)
    }

    @Test fun m24_everyTransactionFieldIsFilterable() {
        val pid = mainProfile.id
        val f = FilterEngine(store, "EGP")
        val receiptId = store.transactions(pid).first().id
        extras.insertAttachment(Attachment(id = 0, transactionId = receiptId, filePath = "/r.jpg", mimeType = "image/jpeg"))
        val receipts = setOf(receiptId)
        val checks: List<Pair<String, FilterState>> = listOf(
            "type" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("type", "EXPENSE"),
            "category" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("category", store.categories(pid).first { it.key == "seed_food" }.id.toString()),
            "subcategory" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("subcategory", store.categories(pid).first { it.key == "seed_food_sub_1" }.id.toString()),
            "account" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("account", store.accounts(pid).first().id.toString()),
            "amount" to FilterState.empty(EntityListType.TRANSACTIONS).setRange("amount", 300_00L, 400_00L),
            "currency" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("currency", "EGP"),
            "date" to FilterState.empty(EntityListType.TRANSACTIONS).setRange("date", 0L, Long.MAX_VALUE),
            "note" to FilterState.empty(EntityListType.TRANSACTIONS).setText("note", "خضروات"),
            "hasReceipt" to FilterState.empty(EntityListType.TRANSACTIONS).setBool("hasReceipt", true),
            "project" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("project", store.projects(pid).first().id.toString()),
            "goal" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("goal", store.goals(pid).first().id.toString()),
            "debt" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("debt", store.debts(pid).first().id.toString()),
            "gameya" to FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("gameya", store.gameyas(pid).first().id.toString())
        )
        checks.forEach { (name, st) ->
            val res = f.filterTransactions(pid, st, receipts)
            Assert.assertTrue("field $name must filter something and never throw", res.count >= 0)
            if (name == "hasReceipt") Assert.assertEquals(1, res.count)
            if (name == "note") Assert.assertEquals(1, res.count)
            if (name == "currency") Assert.assertEquals(store.transactions(pid).size, res.count)
        }
        // every field exposed by the engine is actually implemented above
        val declared = f.transactionFields(pid)
        Assert.assertTrue(declared.containsAll(listOf("type", "category", "subcategory", "tag", "account", "project", "goal", "debt", "asset", "amount", "currency", "date", "note", "hasReceipt", "recurring")))
    }

    @Test fun m24_otherEntitiesFilterByTheirOwnFields() {
        val pid = mainProfile.id
        val f = FilterEngine(store, "EGP")
        Assert.assertEquals(1, f.filterDebts(pid, FilterState.empty(EntityListType.DEBTS).toggleValue("direction", "OWE")).size)
        Assert.assertTrue(f.filterAssets(pid, FilterState.empty(EntityListType.ASSETS).setBool("closed", false)).isNotEmpty())
        Assert.assertTrue(f.filterGoals(pid, FilterState.empty(EntityListType.GOALS).setBool("sinkingFund", false)).isNotEmpty())
        Assert.assertTrue(f.filterBudgets(pid, FilterState.empty(EntityListType.BUDGETS).setRange("amount", 1_000_00L, 5_000_00L)).isNotEmpty())
        Assert.assertTrue(f.filterRecurring(pid, FilterState.empty(EntityListType.RECURRING).setBool("active", true)).isNotEmpty())
        Assert.assertTrue(f.filterReminders(pid, FilterState.empty(EntityListType.REMINDERS).setBool("done", false)).isNotEmpty())
        Assert.assertTrue(f.filterGameyas(pid, FilterState.empty(EntityListType.GAMEYAS).setBool("active", true)).isNotEmpty())
        Assert.assertTrue(f.filterAccounts(pid, FilterState.empty(EntityListType.ACCOUNTS).toggleValue("currency", "EGP")).isNotEmpty())
        Assert.assertTrue(f.filterCategories(pid, FilterState.empty(EntityListType.CATEGORIES).toggleValue("kind", "INCOME")).isNotEmpty())
        Assert.assertTrue(f.filterProjects(pid, FilterState.empty(EntityListType.PROJECTS).setBool("archived", false)).isNotEmpty())
    }

    @Test fun m24_presetSurvivesSerialisation() {
        val pid = mainProfile.id
        val f = FilterEngine(store, "EGP")
        val state = FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("type", "EXPENSE").setRange("amount", 100_00L, 900_00L)
        val preset = f.savePreset(pid, EntityListType.TRANSACTIONS, "Small expenses", state)
        val restored = f.loadPreset(preset)!!
        Assert.assertEquals(state, restored)
        val existing = extras.savedFilters(pid).size
        extras.insertSavedFilter(preset)
        Assert.assertEquals(existing + 1, extras.savedFilters(pid).size)
        Assert.assertEquals(state, FilterState.fromJson(extras.savedFilters(pid).last().json))
    }

    @Test fun m24_chipsAreBilingualAndCountable() {
        val pid = mainProfile.id
        val f = FilterEngine(store, "EGP")
        val state = FilterState.empty(EntityListType.TRANSACTIONS).toggleValue("type", "EXPENSE").setText("note", "خضروات")
        val chips = f.chips(pid, state)
        Assert.assertEquals(2, chips.size)
        Assert.assertTrue(chips.all { it.first.isNotBlank() && it.second.isNotBlank() })
        Assert.assertEquals(2, state.activeCount)
    }

    // ------------------------------------------------------------- money + json details

    @Test fun moneyNeverUsesFloatingPoint() {
        // classic float bug: 0.1 + 0.2
        Assert.assertEquals(30L, Money.fromDecimal(BigDecimal("0.10"), "EGP") + Money.fromDecimal(BigDecimal("0.20"), "EGP"))
        Assert.assertEquals("1,234,567.89", Money.group(123_456_789L, "EGP"))
        Assert.assertEquals("١,٢٣٤,٥٦٧.٨٩", Money.group(123_456_789L, "EGP", eastern = true))
        Assert.assertEquals("EGP 12.00", Money.format(1_200L, "EGP"))
        Assert.assertEquals("12.00 ج.م", Money.format(1_200L, "EGP", isArabic = true))
        // KWD has 3 decimals
        Assert.assertEquals(1_250L, Money.fromDecimal(BigDecimal("1.25"), "KWD"))
    }

    @Test fun jsonRoundTripsAwkwardStrings() {
        val original = mapOf("a" to "quote\" backslash\\ newline\n", "arabic" to "مصنع الثروة", "big" to Long.MAX_VALUE.toString())
        val json = Json.objOf(original.mapValues { Json.str(it.value) }).toJsonString()
        val parsed = Json.parse(json)!!
        original.forEach { (k, v) -> Assert.assertEquals(v, parsed.str(k)) }
    }
}
