import com.abulkhair.wealthlab.domain.export.*
import com.abulkhair.wealthlab.domain.tracker.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** M30 — scheduled local exports: naming, frequencies, retention, honesty text, CSV safety. */
class ExportScheduleTest {

    private class FakeWriter : ExportWriter {
        val files = linkedMapOf<String, ByteArray>()
        var failNext = false
        var folder = "/tmp/exports"
        override fun write(folderUri: String, fileName: String, bytes: ByteArray): Long {
            if (failNext) throw IllegalStateException("disk full")
            files[fileName] = bytes
            return bytes.size.toLong()
        }
        override fun list(folderUri: String): List<String> = files.keys.toList()
        override fun delete(folderUri: String, fileName: String) { files.remove(fileName) }
    }

    private lateinit var writer: FakeWriter
    private lateinit var audit: InMemoryAuditStore
    private lateinit var scheduler: ExportScheduler
    private val fixedNow = 1_751_000_000_000L // 2025-06-28ish

    @Before fun setUp() {
        writer = FakeWriter()
        audit = InMemoryAuditStore()
        scheduler = ExportScheduler(writer, audit) { fixedNow }
    }

    private fun schedule(
        kind: ExportKind = ExportKind.BACKUP,
        freq: ExportFrequency = ExportFrequency.DAILY,
        period: ExportPeriod = ExportPeriod.MONTH,
        keep: Int = 3,
        folder: String = "/tmp/exports",
        encrypt: Boolean = false
    ) = ExportSchedule(id = 1, profileId = 7, kind = kind, frequency = freq, period = period,
        folderUri = folder, keepCount = keep, encrypt = encrypt)

    @Test
    fun fileNamesFollowTheSpecifiedShape() {
        val name = scheduler.fileName("Personal", schedule(), fixedNow)
        Assert.assertTrue("name was $name", name.matches(Regex("""wealthlab-Personal-all-\d{8}-\d{4}\.enc""")))
        // a backup is always everything, whatever period is selected
        val backup = scheduler.fileName("Personal", schedule(kind = ExportKind.BACKUP, period = ExportPeriod.DAY), fixedNow)
        Assert.assertTrue(backup.contains("-all-"))
        // readable kinds carry their period
        Assert.assertTrue(scheduler.fileName("Personal", schedule(kind = ExportKind.CSV, period = ExportPeriod.YTD), fixedNow).contains("-ytd-"))
        Assert.assertTrue(scheduler.fileName("Personal", schedule(kind = ExportKind.PDF), fixedNow).endsWith(".pdf"))
        Assert.assertTrue(scheduler.fileName("Personal", schedule(kind = ExportKind.MARKDOWN), fixedNow).endsWith(".md"))
        // the stamp is the local-time yyyyMMdd-HHmm of the run instant, in the device's zone
        val expectedStamp = java.time.LocalDateTime
            .ofInstant(java.time.Instant.ofEpochMilli(fixedNow), java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
        Assert.assertEquals(expectedStamp, ExportScheduler.fileStamp(fixedNow))
        Assert.assertTrue(ExportScheduler.fileStamp(fixedNow).matches(Regex("[0-9]{8}-[0-9]{4}")))
    }

    @Test
    fun profileNamesAreSanitisedForTheFileSystem() {
        Assert.assertEquals("Abulkhair-Group", scheduler.sanitize(" Abulkhair / Group "))
        Assert.assertEquals("profile", scheduler.sanitize("///").ifBlank { "profile" })
        Assert.assertFalse(scheduler.fileName("../etc/passwd", schedule(), fixedNow).contains("/"))
        Assert.assertTrue(scheduler.fileName("ab".repeat(40), schedule(), fixedNow).length < 80)
    }

    @Test
    fun everyFrequencyIsSupportedAndMonthlyIsCalendarAware() {
        ExportFrequency.entries.forEach { f ->
            val n = scheduler.nextRunAfter(schedule(freq = f), fixedNow)
            Assert.assertTrue("$f must move forward", n > fixedNow)
        }
        Assert.assertEquals(fixedNow + 60 * 60_000L, scheduler.nextRunAfter(schedule(freq = ExportFrequency.HOUR_1), fixedNow))
        Assert.assertEquals(fixedNow + 12 * 60 * 60_000L, scheduler.nextRunAfter(schedule(freq = ExportFrequency.HOUR_12), fixedNow))
        // monthly advances the calendar month: 31 Jan -> 28 Feb (not 3 March)
        val jan31 = LocalDate.of(2025, 1, 31).atTime(9, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val after = scheduler.nextRunAfter(schedule(freq = ExportFrequency.MONTHLY), jan31)
        val local = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(after), ZoneOffset.UTC)
        Assert.assertEquals(2, local.monthValue)
        Assert.assertEquals(28, local.dayOfMonth)
        Assert.assertEquals(9, local.hour)
        // Android's floor is 15 minutes and nothing below it is ever promised
        Assert.assertEquals(15L, scheduler.clampFrequency(1))
        Assert.assertEquals(15L, ExportScheduler.MIN_PERIODIC_MINUTES)
    }

    @Test
    fun retentionKeepsTheNewestNPerScheduleOnly() {
        val s = schedule(kind = ExportKind.CSV, keep = 3)
        val existing = listOf(
            "wealthlab-Personal-month-20250101-0900.csv",
            "wealthlab-Personal-month-20250201-0900.csv",
            "wealthlab-Personal-month-20250301-0900.csv",
            "wealthlab-Personal-week-20250301-0900.csv",   // different period: untouched
            "wealthlab-Other-month-20250301-0900.csv",     // different profile: untouched
            "notes.txt"
        )
        Assert.assertEquals(3, scheduler.filesFor(s, "Personal", existing).size)
        val incoming = "wealthlab-Personal-month-20250401-0900.csv"
        val rotate = scheduler.rotationCandidates(s, "Personal", existing, incoming)
        // 3 kept (Feb, Mar, Apr) => only January goes
        Assert.assertEquals(listOf("wealthlab-Personal-month-20250101-0900.csv"), rotate)
    }

    @Test
    fun runningAScheduleWritesRotatesAndRecordsInTheTracker() {
        val s = schedule(kind = ExportKind.CSV, keep = 2)
        repeat(4) { i ->
            scheduler.run(s, "Personal", { "row,$i\n".toByteArray() }, fixedNow + i * 3_600_000L)
        }
        Assert.assertEquals(2, writer.files.size)
        // the tracker saw every run, including the rotations
        val events = audit.events(7)
        Assert.assertEquals(4, events.size)
        Assert.assertTrue(events.all { it.module == AuditModule.EXPORT_SCHEDULE.key })
        Assert.assertTrue(events.all { it.actorKind == ActorKind.SYSTEM })
        Assert.assertTrue(events.first { it.createdAt == fixedNow + 3 * 3_600_000L }.changes.any { it.field == "rotated" })
    }

    @Test
    fun failuresAreRunsWithReasonsNotExceptions() {
        val s = schedule()
        // no folder chosen
        val noFolder = scheduler.run(s.copy(folderUri = ""), "Personal", { ByteArray(0) })
        Assert.assertFalse(noFolder.success)
        Assert.assertEquals("export_err_no_folder", noFolder.failureKey)
        Assert.assertTrue(noFolder.retry)
        // a writer that fails mid-flight
        writer.failNext = true
        val failed = scheduler.run(s, "Personal", { ByteArray(10) })
        Assert.assertEquals("export_err_write", failed.failureKey)
        // a content provider that throws
        writer.failNext = false
        val badContent = scheduler.run(s, "Personal", { error("boom") })
        Assert.assertEquals("export_err_content", badContent.failureKey)
        // all three landed in the tracker, so the user can see why nothing arrived
        Assert.assertEquals(3, audit.events(7).size)
    }

    @Test
    fun restorableAndReadableKindsAreNeverConfused() {
        Assert.assertTrue(ExportKind.BACKUP.restorable)
        Assert.assertFalse(ExportKind.BACKUP.readableOnly)
        listOf(ExportKind.PDF, ExportKind.CSV, ExportKind.MARKDOWN).forEach {
            Assert.assertFalse("$it must not claim restorability", it.restorable)
            Assert.assertTrue(it.readableOnly)
        }
        Assert.assertEquals("export_kind_backup", scheduler.kindExplanationKey(ExportKind.BACKUP))
        Assert.assertEquals("export_kind_readable", scheduler.kindExplanationKey(ExportKind.CSV))
        // the Doze sentence exists as a key, so the UI cannot quietly drop the caveat
        Assert.assertEquals("export_doze_disclaimer", scheduler.dozeDisclaimerKey())
    }

    @Test
    fun sizeEstimateGrowsWithData() {
        val small = scheduler.estimateBytes("Personal", ExportKind.CSV, 10, 0)
        val big = scheduler.estimateBytes("Personal", ExportKind.CSV, 1_000, 0)
        Assert.assertTrue(big > small)
        ExportKind.entries.forEach {
            Assert.assertTrue(scheduler.estimateBytes("Personal", it, 100, 5) > 0)
        }
    }

    @Test
    fun csvIsExcelSafeAndCorrectlyEscaped() {
        val rows = listOf(
            ExportContent.Row("2025-03-01", "expense", "طعام، بقالة", "125.50", "EGP", "note, with comma"),
            ExportContent.Row("2025-03-02", "income", "راتب", "9000.00", "EGP", "say \"hi\"")
        )
        val bytes = ExportContent.csv(rows, "للقراءة مش للاسترجاع / readable export, not restorable")
        // Files.write-style bodies start with the BOM bytes EF BB BF; decoding .toString(UTF_8)
        // strips it, so assert on the raw bytes (that is also what Excel sees).
        Assert.assertTrue("BOM required for Excel",
            bytes.size > 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        Assert.assertTrue("quoted Arabic category", text.contains("\"طعام"))
        Assert.assertTrue(text.contains("\"note, with comma\""))
        Assert.assertTrue(text.contains("\"say \"\"hi\"\"\""))
        Assert.assertTrue(text.contains("date,type,category,amount,currency,note"))
        // and the warning is the first line, so nobody mistakes the file for a backup
        Assert.assertTrue(text.lines().first().contains("not restorable"))
    }

    @Test
    fun markdownAndPeriodsCoverTheWholeCalendar() {
        val anchor = LocalDate.of(2025, 3, 15)
        Assert.assertEquals(LocalDate.of(2025, 3, 15) to LocalDate.of(2025, 3, 15), ExportContent.periodRange(ExportPeriod.DAY, anchor))
        Assert.assertEquals(LocalDate.of(2025, 3, 10) to LocalDate.of(2025, 3, 16), ExportContent.periodRange(ExportPeriod.WEEK, anchor))
        Assert.assertEquals(LocalDate.of(2025, 1, 1) to LocalDate.of(2025, 3, 31), ExportContent.periodRange(ExportPeriod.QUARTER, anchor))
        Assert.assertEquals(LocalDate.of(2025, 1, 1) to LocalDate.of(2025, 3, 15), ExportContent.periodRange(ExportPeriod.YTD, anchor))
        Assert.assertEquals(LocalDate.of(2025, 1, 1) to LocalDate.of(2025, 12, 31), ExportContent.periodRange(ExportPeriod.YEAR, anchor))
        val md = String(ExportContent.markdown(
            "WealthLab — March", "readable, not restorable",
            listOf("Income" to listOf("salary 9000.00"), "Expense" to listOf("food 125.50")),
            listOf("Net cashflow" to "8874.50")
        ), Charsets.UTF_8)
        Assert.assertTrue(md.startsWith("# WealthLab"))
        Assert.assertTrue(md.contains("> readable, not restorable"))
        Assert.assertTrue(md.contains("| Net cashflow | 8874.50 |"))
        Assert.assertTrue(md.contains("## Expense"))
    }
}
