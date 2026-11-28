@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.work

import android.content.Context
import java.util.concurrent.TimeUnit

/** WorkManager surface used by the app: unique periodic/local work only, no network required. */
abstract class ListenableWorker(val appContext: Context, val workerParams: WorkerParameters)
abstract class Worker(appContext: Context, workerParams: WorkerParameters) :
    ListenableWorker(appContext, workerParams) {
    val applicationContext: Context get() = appContext
    abstract fun doWork(): Result
    class Result {
        companion object {
            @JvmStatic fun success(): Result = Result()
            @JvmStatic fun retry(): Result = Result()
            @JvmStatic fun failure(): Result = Result()
        }
    }
}
class WorkerParameters
/** the app's workers extend CoroutineWorker (doWork is a suspend function) */
abstract class CoroutineWorker(appContext: Context, workerParams: WorkerParameters) :
    ListenableWorker(appContext, workerParams) {
    /** the Context a worker can use without leaking an Activity */
    val applicationContext: Context get() = appContext
    abstract suspend fun doWork(): Result
    class Result {
        companion object {
            @JvmStatic fun success(): Result = Result()
            @JvmStatic fun retry(): Result = Result()
            @JvmStatic fun failure(): Result = Result()
        }
    }
}
enum class NetworkType { NOT_REQUIRED, CONNECTED, UNMETERED, NOT_ROAMING, METERED, TEMPORARILY_UNMETERED }
enum class ExistingPeriodicWorkPolicy { KEEP, UPDATE, CANCEL_AND_REENQUEUE }
enum class ExistingWorkPolicy { KEEP, REPLACE, APPEND }

class Constraints {
    class Builder {
        fun setRequiredNetworkType(type: NetworkType): Builder = this
        fun setRequiresBatteryNotLow(required: Boolean): Builder = this
        fun setRequiresCharging(required: Boolean): Builder = this
        fun build(): Constraints = Constraints()
    }
}

class PeriodicWorkRequest internal constructor()
class OneTimeWorkRequest internal constructor()

class PeriodicWorkRequestBuilder<W : ListenableWorker>(
    repeatInterval: Long,
    repeatIntervalTimeUnit: TimeUnit
) {
    fun setConstraints(constraints: Constraints): PeriodicWorkRequestBuilder<W> = this
    fun setInitialDelay(duration: Long, timeUnit: TimeUnit): PeriodicWorkRequestBuilder<W> = this
    fun build(): PeriodicWorkRequest = PeriodicWorkRequest()
}

class OneTimeWorkRequestBuilder<W : ListenableWorker> {
    fun setConstraints(constraints: Constraints): OneTimeWorkRequestBuilder<W> = this
    fun setInitialDelay(duration: Long, timeUnit: TimeUnit): OneTimeWorkRequestBuilder<W> = this
    fun build(): OneTimeWorkRequest = OneTimeWorkRequest()
}

abstract class WorkManager {
    abstract fun enqueueUniquePeriodicWork(name: String, policy: ExistingPeriodicWorkPolicy, request: PeriodicWorkRequest)
    abstract fun enqueueUniqueWork(name: String, policy: ExistingWorkPolicy, request: Any)
    abstract fun cancelUniqueWork(name: String)
    abstract fun cancelAllWork()
    companion object {
        @JvmStatic fun getInstance(context: Context): WorkManager = object : WorkManager() {
            override fun enqueueUniquePeriodicWork(name: String, policy: ExistingPeriodicWorkPolicy, request: PeriodicWorkRequest) {}
            override fun enqueueUniqueWork(name: String, policy: ExistingWorkPolicy, request: Any) {}
            override fun cancelUniqueWork(name: String) {}
            override fun cancelAllWork() {}
        }
    }
}
