package com.packlist.app.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.google.gson.JsonParser
import com.packlist.app.BuildConfig
import com.packlist.app.data.PackLogic
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val versionCode: Int, val downloadUrl: String, val size: Long)

/**
 * Self-updater: reads the "latest" GitHub release that CI publishes, downloads the APK and hands
 * it to Android's installer. Android only accepts it if it's signed with the same key as the
 * installed app, and all packs and trips are kept. Blocking; call from a background thread.
 */
object Updater {
    private fun open(url: String, accept: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "PackList")
        }

    /** The newer build if one exists, or null when this copy is already current. */
    fun check(): UpdateInfo? {
        val conn = open(
            "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/tags/latest",
            "application/vnd.github+json",
        )
        val json = try {
            when (val code = conn.responseCode) {
                200 -> conn.inputStream.bufferedReader().use { it.readText() }
                404 -> throw IOException("No release found. The GitHub repo must be public for updates to work.")
                403, 429 -> throw IOException("GitHub is limiting requests. Try again in an hour.")
                else -> throw IOException("GitHub returned error $code")
            }
        } finally {
            conn.disconnect()
        }
        val release = JsonParser.parseString(json).asJsonObject
        val notes = release.get("body")?.takeIf { !it.isJsonNull }?.asString
        val version = PackLogic.releaseVersion(notes) ?: throw IOException("Latest release has no version number")
        val apk = release.getAsJsonArray("assets")?.map { it.asJsonObject }
            ?.firstOrNull { it.get("name").asString.endsWith(".apk") }
            ?: throw IOException("Latest release has no APK attached")
        if (version <= BuildConfig.VERSION_CODE) return null
        return UpdateInfo(version, apk.get("browser_download_url").asString, apk.get("size").asLong)
    }

    /** Downloads the APK into the app's cache, reporting progress from 0 to 1. */
    fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "PackList-${info.versionCode}.apk")
        val conn = open(info.downloadUrl, "application/octet-stream")
        try {
            if (conn.responseCode != 200) throw IOException("Download failed (error ${conn.responseCode})")
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (info.size > 0) onProgress((done.toFloat() / info.size).coerceAtMost(1f))
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (info.size > 0 && out.length() != info.size) throw IOException("Download was cut off. Try again.")
        return out
    }

    /** True if Android lets this app install updates; otherwise the user must allow it once. */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Hands the APK to Android's package installer, which may show its own prompt. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val intent = Intent(context, InstallReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, sessionId, intent, flags).intentSender)
        }
    }
}
