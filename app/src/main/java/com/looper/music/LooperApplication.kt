package com.looper.music

import android.app.Application
import android.os.SystemClock
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

@HiltAndroidApp
class LooperApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        val bootStartMs = SystemClock.elapsedRealtime()
        super.onCreate()

        MemoryManager.install(this)
        ActivityLog.install(this)

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val stack = throwable.stackTraceToString()
            LoggerHelper.writeLocal(
                "Uncaught exception on ${thread.name}: ${throwable.message}",
                throwable,
                stack,
            )
            LoggerHelper.saveCrashLogBlocking(
                this,
                throwable.toString(),
                stack,
            )
            previousHandler?.uncaughtException(thread, throwable)
        }

        appScope.launch {
            val stageMs = LinkedHashMap<String, Long>()
            suspend fun timed(stage: String, block: suspend () -> Unit) {
                val began = SystemClock.elapsedRealtime()
                try {
                    block()
                } finally {
                    stageMs[stage] = SystemClock.elapsedRealtime() - began
                }
            }

            val logsJob = async {
                timed("logs") {
                    LoggerHelper.init(this@LooperApplication)
                    LoggerHelper.write("=======================================")
                    LoggerHelper.write("Application starting...")
                }
            }
            val reporterJob = async {
                timed("reporter") {
                    runCatching { AppAmbitReporter.start() }
                        .onFailure { LoggerHelper.writeLocal("AppAmbitReporter start error: $it", it) }
                }
            }

            awaitAll(logsJob, reporterJob)
            val totalMs = SystemClock.elapsedRealtime() - bootStartMs
            LoggerHelper.write(
                "Startup timing (ms): " +
                    stageMs.entries.joinToString(", ") { "${it.key}=${it.value}" } +
                    ", application.onCreate total=$totalMs",
            )
        }
    }
}
