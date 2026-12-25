package com.galeria.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import com.galeria.app.data.Media
import com.galeria.app.ui.root.AppViewModel
import com.galeria.app.ui.root.Bridge
import com.galeria.app.ui.root.LocalBridge
import com.galeria.app.ui.root.PhotosRoot
import com.galeria.app.ui.root.PickerState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class MainActivity : AppCompatActivity(), Bridge {
    private val vm: AppViewModel by viewModels()
    private var senderCallback: ((Boolean) -> Unit)? = null
    private var lastDark: Boolean? = null

    private val senderLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val cb = senderCallback
        senderCallback = null
        cb?.invoke(r.resultCode == RESULT_OK)
    }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        checkPermission()
        if (vm.permissionGranted) vm.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        checkPermission()
        if (vm.permissionGranted) vm.start()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            CompositionLocalProvider(LocalBridge provides this) { PhotosRoot(vm) }
        }
        requestHighRefreshRate()
    }

    /**
     * Runs at the screen's full refresh rate (120 Hz on the phone), like iPhone ProMotion.
     * Many Xiaomi/HyperOS builds keep apps they don't know at 60 Hz unless the app asks; the user's own
     * refresh-rate setting still wins, so with the phone set to 60 Hz the app simply runs at 60.
     */
    private fun requestHighRefreshRate() = runCatching {
        val d = display ?: return@runCatching
        val cur = d.mode
        val best = d.supportedModes
            .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return@runCatching
        val a = window.attributes
        if (a.preferredDisplayModeId != best.modeId || a.preferredRefreshRate != best.refreshRate) {
            window.attributes = a.apply { preferredDisplayModeId = best.modeId; preferredRefreshRate = best.refreshRate }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        requestHighRefreshRate()
        val before = vm.permissionGranted
        checkPermission()
        if (vm.permissionGranted) {
            if (!before) vm.start() else vm.refresh()
            startModelDownload()
        }
    }

    /** The AI models download once in the background, with a progress notification (asked for once). */
    private fun startModelDownload() {
        if (com.galeria.app.data.Models.missing(this).isEmpty()) return
        val prefs = getSharedPreferences("models", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS) && !prefs.getBoolean("asked_notify", false)) {
            prefs.edit().putBoolean("asked_notify", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
        ModelDownloadService.startIfNeeded(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.lockAll()
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun checkPermission() {
        val full: Boolean
        var partial = false
        if (Build.VERSION.SDK_INT >= 33) {
            full = granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(Manifest.permission.READ_MEDIA_VIDEO)
            if (Build.VERSION.SDK_INT >= 34) partial = granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else {
            full = granted(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        vm.permissionGranted = full || partial
        vm.limitedAccess = !full && partial
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        when (i.action) {
            Intent.ACTION_VIEW, "android.provider.action.REVIEW", "android.provider.action.REVIEW_SECURE", "com.android.camera.action.REVIEW" -> {
                val uri = i.data ?: return
                lifecycleScope.launch {
                    if (vm.permissionGranted) withTimeoutOrNull(2500) { vm.loaded.first { it } }
                    val m = vm.describe(uri, i.type)
                    if (m != null) vm.openExternal(m)
                }
            }
            // The app's own settings: from the icon's long-press menu, or Android's App info › ⚙.
            "com.galeria.app.SETTINGS", Intent.ACTION_APPLICATION_PREFERENCES -> {
                vm.profileOpen = false
                if (vm.pages.lastOrNull() != com.galeria.app.ui.root.Page.Settings) vm.push(com.galeria.app.ui.root.Page.Settings)
            }
            Intent.ACTION_PICK, Intent.ACTION_GET_CONTENT -> {
                val type = i.type ?: ""
                vm.picker = PickerState(
                    multiple = i.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false),
                    videoOnly = type.startsWith("video") || type.endsWith("/video"),
                    imageOnly = type.startsWith("image") || type.endsWith("/image"),
                )
                vm.selecting = true
            }
        }
    }

    // ------------------------------- Bridge -------------------------------

    override fun launch(sender: IntentSender?, onResult: (Boolean) -> Unit) {
        if (sender == null) {
            onResult(false); return
        }
        senderCallback = onResult
        runCatching { senderLauncher.launch(IntentSenderRequest.Builder(sender).build()) }.onFailure {
            senderCallback = null; onResult(false)
        }
    }

    private fun shareUri(m: Media): Uri =
        if (m.hiddenFile != null) FileProvider.getUriForFile(this, "$packageName.files", File(vm.repo.hidden.dir, m.hiddenFile)) else m.uri

    override fun share(items: List<Media>) {
        if (items.isEmpty()) return
        val uris = ArrayList(items.map { shareUri(it) })
        val type = when {
            items.all { it.isVideo } -> "video/*"
            items.none { it.isVideo } -> "image/*"
            else -> "*/*"
        }
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        send.type = type
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newUri(contentResolver, "media", uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    private fun sendIntent(uris: ArrayList<Uri>, type: String): Intent {
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        send.type = type
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newUri(contentResolver, "media", uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
        return send
    }
    private fun typeOf(items: List<Media>) = when { items.all { it.isVideo } -> "video/*"; items.none { it.isVideo } -> "image/*"; else -> "*/*" }

    override fun shareTargets(items: List<Media>): List<com.galeria.app.ui.root.ShareTarget> = runCatching {
        if (items.isEmpty()) return emptyList()
        val probe = Intent(if (items.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).setType(typeOf(items))
        val used = getSharedPreferences("share_targets", MODE_PRIVATE)
        @Suppress("DEPRECATION") packageManager.queryIntentActivities(probe, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { r -> com.galeria.app.ui.root.ShareTarget(r.activityInfo.packageName, r.activityInfo.name, r.loadLabel(packageManager).toString(), runCatching { r.loadIcon(packageManager) }.getOrNull()) }
            .distinctBy { it.pkg + "/" + it.cls }
            .sortedByDescending { used.getInt(it.pkg + "/" + it.cls, 0) }
    }.getOrDefault(emptyList())

    override fun shareTo(items: List<Media>, target: com.galeria.app.ui.root.ShareTarget?, withLocation: Boolean) {
        if (items.isEmpty()) return
        lifecycleScope.launch {
            val uris = ArrayList(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                items.map { m -> if (withLocation || m.isVideo) shareUri(m) else withoutLocation(m) ?: shareUri(m) }
            })
            val send = sendIntent(uris, typeOf(items))
            if (target == null) { runCatching { startActivity(Intent.createChooser(send, null)) }; return@launch }
            send.component = android.content.ComponentName(target.pkg, target.cls)
            val used = getSharedPreferences("share_targets", MODE_PRIVATE)
            val k = target.pkg + "/" + target.cls
            used.edit().putInt(k, used.getInt(k, 0) + 1).apply()
            runCatching { startActivity(send) }.onFailure { runCatching { startActivity(Intent.createChooser(send.setComponent(null), null)) } }
        }
    }

    /** A copy of the photo without its GPS position ("Location" off in the share sheet's Options). */
    private fun withoutLocation(m: Media): Uri? = runCatching {
        val dir = File(cacheDir, "share").apply { mkdirs() }
        val out = File(dir, m.displayName.ifBlank { "photo.jpg" })
        contentResolver.openInputStream(m.uri)?.use { i -> out.outputStream().use { o -> i.copyTo(o) } } ?: return null
        if (m.mime.contains("jpeg", true) || m.mime.contains("png", true) || m.mime.contains("webp", true) || m.mime.contains("heic", true) || m.mime.contains("heif", true)) {
            val e = androidx.exifinterface.media.ExifInterface(out)
            listOf(
                androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE, androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE_REF,
                androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE, androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE_REF,
                androidx.exifinterface.media.ExifInterface.TAG_GPS_ALTITUDE, androidx.exifinterface.media.ExifInterface.TAG_GPS_ALTITUDE_REF,
                androidx.exifinterface.media.ExifInterface.TAG_GPS_TIMESTAMP, androidx.exifinterface.media.ExifInterface.TAG_GPS_DATESTAMP,
            ).forEach { e.setAttribute(it, null) }
            runCatching { e.saveAttributes() }
        }
        androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", out)
    }.getOrNull()

    override fun authenticate(title: String, subtitle: String, onOk: () -> Unit) {
        val auth = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
            // No fingerprint and no screen lock on this phone: nothing to unlock with.
            onOk(); return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
        })
        runCatching {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setAllowedAuthenticators(auth)
                    .build()
            )
        }
    }

    override fun setWallpaper(m: Media) {
        val uri = shareUri(m)
        val i = Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri, m.mime).putExtra("mimeType", m.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { startActivity(Intent.createChooser(i, null)) }
    }

    override fun copy(m: Media) {
        val cm = getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newUri(contentResolver, m.displayName.ifBlank { "Photo" }, shareUri(m)))
    }

    override fun copyImage(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newUri(contentResolver, file.name, uri))
    }

    override fun shareImage(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newUri(contentResolver, file.name, uri)
        runCatching { startActivity(Intent.createChooser(send, null)) }
    }

    override fun copyText(text: String) {
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Photos", text))
    }

    override fun shareText(text: String) {
        runCatching {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        }
    }

    override fun openMaps(lat: Double, lon: Double) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon"))) }
    }

    override fun requestPermissions() {
        val perms = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED, Manifest.permission.ACCESS_MEDIA_LOCATION,
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.ACCESS_MEDIA_LOCATION,
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.ACCESS_MEDIA_LOCATION)
        }
        permLauncher.launch(perms)
    }

    override fun openAppSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
    }

    override fun requestManageMedia() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:$packageName")))
            } catch (_: ActivityNotFoundException) {
                openAppSettings()
            }
        } else openAppSettings()
    }

    override fun openDefaultApps() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: Exception) {
            openAppSettings()
        }
    }

    override fun setLanguage(tag: String?) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isNullOrBlank()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        )
    }

    override fun currentLanguage(): String = AppCompatDelegate.getApplicationLocales().toLanguageTags()

    override fun finishPick(items: List<Media>) {
        if (items.isEmpty()) return cancelPick()
        val data = Intent()
        data.data = items[0].uri
        val clip = ClipData.newUri(contentResolver, "media", items[0].uri)
        items.drop(1).forEach { clip.addItem(ClipData.Item(it.uri)) }
        data.clipData = clip
        data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setResult(RESULT_OK, data)
        finish()
    }

    override fun cancelPick() {
        setResult(RESULT_CANCELED)
        finish()
    }

    override fun canManageMedia(): Boolean = vm.repo.canManageMedia()

    override fun setSystemBars(darkContent: Boolean) {
        if (lastDark == darkContent) return
        lastDark = darkContent
        val style = if (darkContent) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        window.setBackgroundDrawable(ColorDrawable(if (darkContent) Color.BLACK else Color.WHITE))
    }

    override fun hasLocationAccess(): Boolean = granted(Manifest.permission.ACCESS_MEDIA_LOCATION)
}
