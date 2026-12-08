package app.kreda.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import app.kreda.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Release(val version: String, val notes: String, val apkUrl: String, val size: Long)

/** Self-update from the latest GitHub release. Android itself rejects an APK signed with a different key. */
class Updater(private val context: Context) {

    /** The latest release if it is newer than the installed app, otherwise null. */
    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        val c = open("https://api.github.com/repos/$REPO/releases/latest")
        try {
            c.setRequestProperty("Accept", "application/vnd.github+json")
            when (val code = c.responseCode) {
                200 -> parse(c.inputStream.bufferedReader().readText())?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
                404 -> null // no release published yet
                else -> throw IOException("GitHub odpowiedział błędem $code")
            }
        } finally {
            c.disconnect()
        }
    }

    suspend fun download(release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates")
        dir.deleteRecursively()
        dir.mkdirs()
        val file = File(dir, "kreda-${release.version}.apk")
        val c = open(release.apkUrl)
        try {
            if (c.responseCode != 200) throw IOException("Pobieranie nie powiodło się (${c.responseCode})")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: release.size
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(32 * 1024)
                    var done = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceAtMost(1f))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        verify(file, release)
        file
    }

    private fun verify(file: File, release: Release) {
        if (release.size > 0 && file.length() != release.size) throw IOException("Pobrany plik jest niekompletny")
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0)
            ?: throw IOException("Pobrany plik nie jest poprawną aplikacją")
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        if (info.packageName != context.packageName || code <= BuildConfig.VERSION_CODE) {
            throw IOException("Plik z wydania nie jest nowszą wersją Kredy")
        }
    }

    /** Opens the system installer. The first time, Android asks to allow installs from Kreda. */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Kreda")
    }

    companion object {
        const val REPO = "Nelmez/Kreda"

        fun parse(raw: String): Release? {
            val o = JSONObject(raw)
            val version = o.str("tag_name")?.removePrefix("v") ?: return null
            val apk = o.arr("assets").objects().firstOrNull { it.str("name")?.endsWith(".apk") == true } ?: return null
            val url = apk.str("browser_download_url")?.takeIf { it.startsWith("https://github.com/$REPO/") } ?: return null
            return Release(version, o.str("body")?.trim().orEmpty(), url, apk.long("size") ?: 0)
        }

        /** Numeric comparison of dotted versions: 1.0.10 is newer than 1.0.9. */
        fun isNewer(candidate: String, current: String): Boolean {
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val a = parts(candidate)
            val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val d = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
                if (d != 0) return d > 0
            }
            return false
        }
    }
}
