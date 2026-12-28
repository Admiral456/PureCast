package com.admiral456.purecast

import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Persists the last uncaught app-process exception before Android terminates
 * the process. The report is only stored in app-private storage and is added
 * to diagnostics only when the user explicitly copies them.
 */
internal object PureCastCrashReport {
    private const val REPORT_FILE = "purecast_last_crash.txt"
    private val installed = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val file = File(appContext.filesDir, REPORT_FILE)
                FileOutputStream(file, false).use { stream ->
                    OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                        PrintWriter(writer).use { out ->
                            out.println("PureCast uncaught exception")
                            out.println("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ssZ", Locale.US).format(Date())}")
                            out.println("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                            out.println("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                            out.println("Android SDK: ${Build.VERSION.SDK_INT}")
                            out.println("Thread: ${thread.name}")
                            out.println()
                            error.printStackTrace(out)
                            out.flush()
                        }
                    }
                }
            }

            if (previous != null) {
                try {
                    previous.uncaughtException(thread, error)
                } catch (_: Throwable) {
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                }
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    fun read(context: Context): String? = runCatching {
        File(context.applicationContext.filesDir, REPORT_FILE)
            .takeIf { it.isFile && it.length() in 1..MAX_REPORT_BYTES }
            ?.readText(Charsets.UTF_8)
            ?.replace(
                Regex("""/dlna/media/[^/\s]+/"""),
                "/dlna/media/[skryto]/"
            )
            ?.take(MAX_REPORT_BYTES.toInt())
    }.getOrNull()

    private const val MAX_REPORT_BYTES = 48L * 1024L
}
