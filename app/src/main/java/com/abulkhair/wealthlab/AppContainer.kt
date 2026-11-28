package com.abulkhair.wealthlab

import android.content.Context
import com.abulkhair.wealthlab.data.backup.BackupRepository
import com.abulkhair.wealthlab.data.db.RoomAccountingStore
import com.abulkhair.wealthlab.data.db.WealthLabDb
import com.abulkhair.wealthlab.data.prefs.AppPreferences
import com.abulkhair.wealthlab.domain.assistant.AssistantEngine
import com.abulkhair.wealthlab.domain.engine.AccountingEngine
import com.abulkhair.wealthlab.domain.engine.DemoSeeder
import com.abulkhair.wealthlab.domain.engine.Gold
import com.abulkhair.wealthlab.domain.engine.InsightsEngine
import com.abulkhair.wealthlab.domain.engine.ReportEngine
import com.abulkhair.wealthlab.domain.filter.FilterEngine
import com.abulkhair.wealthlab.security.EncryptedPrefs

/**
 * The whole dependency graph, hand-written and visible in one screen (Section 4: no Hilt/Koin so a
 * beginner can follow it). One instance lives in the Application class.
 *
 * Repositories are deliberately thin: everything that touches money goes through
 * [AccountingEngine], and everything that displays money goes through [InsightsEngine] /
 * [ReportEngine] so numbers can never disagree between screens.
 */
class AppContainer(val context: Context) {

    val db: WealthLabDb by lazy { WealthLabDb.build(context) }
    val store: RoomAccountingStore by lazy { RoomAccountingStore(db) }
    val prefs: AppPreferences by lazy { AppPreferences(context) }
    val securePrefs: EncryptedPrefs by lazy { EncryptedPrefs(context) }

    var baseCurrency: String = "EGP"

    /** M26 — the append-only trail every write goes through. */
    val auditor: com.abulkhair.wealthlab.data.db.RoomAuditStore by lazy {
        com.abulkhair.wealthlab.data.db.RoomAuditStore(db)
    }

    /**
     * The acting user for the trail is read on every write (not captured once), so switching the
     * active space immediately attributes new events to the right person.
     */
    val accounting: AccountingEngine by lazy {
        AccountingEngine(store, auditor, { uiStateUserId() })
    }

    /** set by the view-model whenever the active user changes */
    @Volatile private var currentUserId: Long = 0
    fun setActingUser(userId: Long) { currentUserId = userId }
    private fun uiStateUserId(): Long = currentUserId

    val tracker: com.abulkhair.wealthlab.domain.tracker.TrackerEngine by lazy {
        com.abulkhair.wealthlab.domain.tracker.TrackerEngine(auditor)
    }
    val reports: ReportEngine by lazy { ReportEngine(store, baseCurrency) }
    val insights: InsightsEngine by lazy { InsightsEngine(store, accounting, baseCurrency) }
    val filters: FilterEngine by lazy { FilterEngine(store, baseCurrency) }

    /** Manual gold prices live in settings; no network, ever. */
    fun goldPrices(): Map<Int, Long> = Gold.pricesOf(store.settings())

    val assistant: AssistantEngine by lazy {
        AssistantEngine(store, accounting, baseCurrency, { goldPrices() }, tracker)
    }

    val backup: BackupRepository by lazy {
        BackupRepository(store, object : BackupRepository.Extras {
            override fun attachments() = store.allAttachments()
            override fun attachmentsFor(transactionId: Long) = store.attachmentsFor(transactionId)
            override fun savedFilters(profileId: Long) = store.savedFilters(profileId)
            override fun insertSavedFilter(f: com.abulkhair.wealthlab.domain.model.SavedFilter) = store.insertSavedFilter(f)
            override fun settings() = store.settings()
            override fun putSettings(rows: Map<String, String>) = store.putSettings(rows)
            override fun users() = store.users()
            override fun profilesOf(userId: Long) = store.profilesOf(userId)
            override fun wipeAll() = store.wipeAll()
            override fun insertAttachment(a: com.abulkhair.wealthlab.domain.model.Attachment) = store.insertAttachment(a)
        }, appVersion = BuildConfig.VERSION_NAME)
    }

    fun seedDemoData(): DemoSeeder.Seeded {
        val seeded = DemoSeeder(store, accounting).seed()
        accounting.setBaseCurrency(seeded.profileId, baseCurrency)
        return seeded
    }
}
