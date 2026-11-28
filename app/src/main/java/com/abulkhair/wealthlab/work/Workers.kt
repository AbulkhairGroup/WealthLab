package com.abulkhair.wealthlab.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.abulkhair.wealthlab.MainActivity
import com.abulkhair.wealthlab.R
import com.abulkhair.wealthlab.WealthLabApp
import com.abulkhair.wealthlab.data.backup.BackupCodec
import com.abulkhair.wealthlab.data.backup.BackupCrypto
import com.abulkhair.wealthlab.data.backup.BackupRepository
import com.abulkhair.wealthlab.domain.model.LinkedType
import com.abulkhair.wealthlab.domain.recurring.RecurringEngine
import com.abulkhair.wealthlab.widget.WidgetRefresh
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fires a single reminder notification right away (used when the user saves a reminder). */
object ReminderScheduler {
    fun schedule(context: Context, title: String, body: String, triggerMillis: Long) {
        // WorkManager is authoritative; this only makes a due-today reminder visible immediately.
        if (triggerMillis <= System.currentTimeMillis() + 1_000L) {
            notify(context, ("rem-" + title.hashCode()).hashCode() and 0x7FFFFFFF, title, body, "reminders")
        }
    }
}

/** Shared helpers for the three local background jobs. */
internal fun appContainer(context: Context) = (context.applicationContext as WealthLabApp).container

/**
 * Recurring engine (M11 / Step 9): generates every due transaction for every profile of every user.
 * WorkManager may run this late, so the engine catches up all missed periods exactly once.
 */
class RecurringWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val container = appContainer(applicationContext)
            val now = System.currentTimeMillis()
            val users = container.store.users()
            val settings = container.store.settings()
            users.forEach { u ->
                container.store.profilesOf(u.id).forEach { p ->
                    container.accounting.setBaseCurrency(p.id, settings["baseCurrency"] ?: container.baseCurrency)
                    RecurringEngine.runDueForProfile(container.store, container.accounting, p.id, now)
                }
            }
            WidgetRefresh.refreshAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
    companion object { const val NAME = "wealthlab-recurring" }
}

/**
 * Reminders (M12): local notifications for bills, installments, debt dues, goal check-ins and
 * gameya rounds. Each reminder deep-links to the exact entity it belongs to (B6).
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        ensureChannel(applicationContext)
        val container = appContainer(applicationContext)
        val now = System.currentTimeMillis()
        val users = container.store.users()
        users.forEach { u ->
            container.store.profilesOf(u.id).forEach { p ->
                val due = container.store.reminders(p.id).filter { !it.done && !it.fired && it.triggerMillis <= now }
                due.forEach { r ->
                    if (canNotify(applicationContext)) {
                        notify(applicationContext, r.id.toInt(), r.title, r.body.ifBlank { p.name },
                            routeFor(r.linkedType, r.linkedId))
                    }
                    container.store.updateReminder(r.copy(fired = true))
                }
                // gameya round reminders (2 days before each round, F11)
                container.store.gameyas(p.id).filter { it.active }.forEach { g ->
                    container.store.rounds(g.id).filter { !it.contributionPaid }.forEach { round ->
                        val trigger = round.monthMillis - 2L * 86_400_000L
                        val already = container.store.reminders(p.id).any { it.linkedType == LinkedType.GAMEYA && it.linkedId == g.id && it.triggerMillis == trigger }
                        if (!already && trigger > now) {
                            container.store.insertReminder(com.abulkhair.wealthlab.domain.model.Reminder(
                                profileId = p.id, title = g.name, body = "Round ${round.index} in 2 days",
                                triggerMillis = trigger, linkedType = LinkedType.GAMEYA, linkedId = g.id
                            ))
                        }
                    }
                }
            }
        }
        Result.success()
    }

    private fun routeFor(type: LinkedType?, id: Long?): String = when (type) {
        LinkedType.DEBT -> "details/debt/$id"
        LinkedType.GOAL -> "details/goal/$id"
        LinkedType.BUDGET -> "details/budget/$id"
        LinkedType.PROJECT -> "details/project/$id"
        LinkedType.GAMEYA -> "details/gameya/$id"
        LinkedType.TRANSACTION -> "details/transaction/$id"
        else -> "home"
    }

    companion object { const val NAME = "wealthlab-reminders" }
}

/**
 * Auto backup (M18 / Step 9): writes an encrypted copy into the user-chosen SAF folder and keeps the
 * newest N copies. Requires the passphrase to be cached for the session; without it the worker
 * skips silently (we never store the passphrase itself on disk).
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val container = appContainer(applicationContext)
        val prefs = container.prefs.flow.first()
        if (!prefs.autoBackupEnabled || prefs.autoBackupFolderUri.isBlank()) return@withContext Result.success()
        val passphrase = com.abulkhair.wealthlab.security.SessionSecrets.backupPassphrase
            ?: return@withContext Result.success()
        try {
            val bundle = container.backup.collect()
            val plain = BackupCodec.encode(bundle).toByteArray(Charsets.UTF_8)
            val encrypted = BackupCrypto.encrypt(plain, passphrase.toCharArray())
            val name = BackupRepository.fileName()
            val tree = Uri.parse(prefs.autoBackupFolderUri)
            val docUri = androidx.documentfile.provider.DocumentFile.fromTreeUri(applicationContext, tree)
                ?.createFile("application/octet-stream", name)?.uri
            docUri?.let { uri ->
                applicationContext.contentResolver.openOutputStream(uri)?.use { it.write(encrypted) }
            }
            pruneOldBackups(applicationContext, tree, prefs.autoBackupKeepCount)
            runCatching { container.prefs.markBackupNow(System.currentTimeMillis()) }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
    companion object { const val NAME = "wealthlab-autobackup" }
}

// ---------------------------------------------------------------- notification plumbing

internal fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL, "WealthLab", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Reminders for bills, installments, goals and gameya rounds"
        }
        manager.createNotificationChannel(channel)
    }
}

internal const val CHANNEL = "wealthlab_reminders"

internal fun canNotify(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    else true

internal fun notify(context: Context, id: Int, title: String, body: String, route: String) {
    ensureChannel(context)
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        data = Uri.parse("wealthlab://$route")
    }
    val pending = PendingIntent.getActivity(context, id, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val notification = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentText(body)
        .setAutoCancel(true)
        .setContentIntent(pending)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()
    runCatching {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, notification)
    }
}

/** Keeps only the newest [keep] backup files in the chosen folder (oldest deleted first). */
internal fun pruneOldBackups(context: Context, tree: Uri, keep: Int) {
    runCatching {
        val dir = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, tree) ?: return
        val backups = (dir.listFiles()).filter { it.name?.endsWith(".wlbak") == true }
            .sortedByDescending { it.name }
        backups.drop(keep.coerceAtLeast(1)).forEach { it.delete() }
    }
}
