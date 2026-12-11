package com.choicky.app.platform

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.choicky.app.ui.UpdateState
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * In-app updates for an app installed from the website rather than a store (Google Play's
 * in-app update API only works for apps installed from Play). It asks GitHub for the latest
 * release; if that build is newer, it downloads the APK inside the app with progress, checks
 * it's Choicky signed with the same key as this copy, and opens Android's installer, which asks
 * the person to confirm. Android only installs an update over an app signed with the same key,
 * so a copy signed with a temporary CI key is told to reinstall once from the website.
 */
class Updater(
    private val context: Context,
    /** "owner/name" on GitHub. */
    private val repo: String,
    private val currentBuild: Int,
    private val versionName: String,
    /** Where to send people when an update can't go over this copy. */
    private val getPage: String,
) {
    var state by mutableStateOf<UpdateState>(UpdateState.None)
        private set
    val version: String get() = "$versionName (build $currentBuild)"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var release: Release? = null
    private var apk: File? = null
    private var dismissed = false

    private data class Release(val build: Int, val version: String, val url: String, val size: Long, val notes: String)

    fun check(manual: Boolean) {
        if (state is UpdateState.Downloading || state is UpdateState.Installing) return
        if (manual) {
            dismissed = false
            state = UpdateState.Checking
        }
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { latest() }.getOrNull() }
            release = found
            state = when {
                found != null && found.build > currentBuild && !dismissed -> UpdateState.Available(found.version, found.size / 1_048_576f, found.notes)
                found == null && manual -> UpdateState.Failed("Couldn't check for updates. Check your connection and try again.")
                manual -> UpdateState.UpToDate
                else -> UpdateState.None
            }
        }
    }

    fun dismiss() {
        dismissed = true
        if (state !is UpdateState.Downloading) state = UpdateState.None
    }

    fun start(activity: Activity) {
        val r = release ?: return
        val ready = apk
        if (ready != null && ready.exists()) return install(activity, r, ready)
        state = UpdateState.Downloading(r.version, 0f)
        scope.launch {
            val file = File(File(context.cacheDir, "updates").apply { mkdirs() }, "choicky-${r.build}.apk")
            val ok = withContext(Dispatchers.IO) {
                runCatching { download(r.url, file) { p -> scope.launch { state = UpdateState.Downloading(r.version, p) } } }.isSuccess
            }
            if (!ok) {
                state = UpdateState.Failed("The download didn't finish. Try again on a steadier connection.")
                return@launch
            }
            val problem = withContext(Dispatchers.IO) { verify(file) }
            if (problem != null) {
                file.delete()
                state = UpdateState.Failed(problem, reinstall = getPage)
                return@launch
            }
            apk = file
            install(activity, r, file)
        }
    }

    /**
     * Back in the app. From "Install unknown apps": carry on if installing is allowed now. From
     * the installer: had it gone through, Android would have restarted the app, so the person
     * backed out; offer the update again (the download is kept, so it's one tap).
     */
    fun resume(activity: Activity) {
        val s = state
        val r = release ?: return
        val file = apk
        when {
            s is UpdateState.NeedsPermission && file != null && canInstall() -> install(activity, r, file)
            s is UpdateState.Installing -> state = UpdateState.Available(r.version, r.size / 1_048_576f, r.notes)
        }
    }

    private fun canInstall(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    private fun install(activity: Activity, r: Release, file: File) {
        if (!canInstall()) {
            state = UpdateState.NeedsPermission(r.version)
            runCatching {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            }
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        state = runCatching { activity.startActivity(intent) }.fold(
            onSuccess = { UpdateState.Installing(r.version) },
            onFailure = { UpdateState.Failed("This phone has no installer for the update.", reinstall = getPage) },
        )
    }

    // ------------------------------------------------------------------ network

    private fun latest(): Release? {
        val c = URI("https://api.github.com/repos/$repo/releases/latest").toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Choicky-Android")
        try {
            if (c.responseCode != 200) return null
            val json = Json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
            val tag = json["tag_name"]?.jsonPrimitive?.content ?: return null
            val build = Regex("""build\.(\d+)""").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return null
            val asset = json["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull { (it["name"]?.jsonPrimitive?.content ?: "").endsWith(".apk") } ?: return null
            val notes = (json["body"]?.jsonPrimitive?.content ?: "").lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
            return Release(
                build = build,
                version = tag.removePrefix("v").substringBefore("-build") + " (build $build)",
                url = asset.string("browser_download_url") ?: return null,
                size = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                notes = notes,
            )
        } finally {
            c.disconnect()
        }
    }

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.content

    private fun download(url: String, to: File, onProgress: (Float) -> Unit) {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "Choicky-Android")
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 }
            val part = File(to.path + ".part")
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total != null) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != shown) {
                                shown = pct
                                onProgress(pct / 100f)
                            }
                        }
                    }
                }
            }
            if (!part.renameTo(to)) error("couldn't keep the download")
        } finally {
            c.disconnect()
        }
    }

    // ----------------------------------------------------------------- checking

    /** Why this file can't update this copy, or null if it can. */
    private fun verify(file: File): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val theirs = pm.getPackageArchiveInfo(file.path, flags) ?: return "The download isn't a working app. Try again."
        if (theirs.packageName != context.packageName) return "The download isn't Choicky."
        val ours = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
        val a = signers(theirs)
        val b = signers(ours)
        // If either can't be read, let Android's installer make the call.
        if (a.isNotEmpty() && b.isNotEmpty() && a != b) {
            return "This copy and the update are signed with different keys, so Android can't put one over the other. " +
                "Uninstall Choicky once and get it from the website: from then on, updates install here."
        }
        return null
    }

    private fun signers(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val s = info.signingInfo ?: return emptySet()
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION") info.signatures
        } ?: return emptySet()
        val sha = MessageDigest.getInstance("SHA-256")
        return raw.map { sig -> sha.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }
}
