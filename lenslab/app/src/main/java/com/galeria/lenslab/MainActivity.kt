package com.galeria.lenslab

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val cfg = LabConfig()
    private val photos = mutableStateOf<List<Uri>>(emptyList())
    private lateinit var stats: FrameStats
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { reload() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        cfg.load(this)
        // Test hooks (adb): --ef timescale 0.05, --es lang he|en, --ei tab 0|1, --ez panel true, --ez stats false
        cfg.timeScale = intent.getFloatExtra("timescale", 1f).coerceIn(.01f, 1f)
        if (intent.hasExtra("stats")) cfg.showStats = intent.getBooleanExtra("stats", true)
        val lang = intent.getStringExtra("lang") ?: Locale.getDefault().language
        val he = lang == "he" || lang == "iw"
        val tab = intent.getIntExtra("tab", 0)
        val panel = intent.getBooleanExtra("panel", false)
        stats = FrameStats(this)
        applyRefresh(this, cfg.force120)
        setContent { LabApp(this, cfg, photos.value, he, tab, panel, stats) }
        if (hasPhotos()) reload() else ask.launch(photoPermissions())
    }

    private fun photoPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun hasPhotos() = photoPermissions().any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun reload() {
        if (!hasPhotos()) return
        lifecycleScope.launch {
            photos.value = withContext(Dispatchers.IO) {
                val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val out = ArrayList<Uri>()
                runCatching {
                    contentResolver.query(base, arrayOf(MediaStore.Images.Media._ID), null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
                        val id = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                        while (c.moveToNext() && out.size < 600) out += ContentUris.withAppendedId(base, c.getLong(id))
                    }
                }
                out
            }
        }
    }
}

@Composable
fun LabApp(activity: MainActivity, cfg: LabConfig, photos: List<Uri>, he: Boolean, startTab: Int, openPanel: Boolean, stats: FrameStats) {
    val pal = if (isSystemInDarkTheme()) DarkPal else LightPal
    val words = remember(he) { Words(he) }
    val motion = remember { LensMotion(cfg).also { it.jumpTo(startTab) } }
    val backdrop = remember { Backdrop() }
    var panel by remember { mutableStateOf(openPanel) }

    CompositionLocalProvider(LocalLayoutDirection provides if (he) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().background(pal.page)) {
            val bg = if (motion.selected == 1) pal.grouped else pal.page
            Box(Modifier.fillMaxSize().backdropSource(backdrop).background(bg)) {
                if (motion.selected == 0) LibraryPage(photos, pal, words) else CollectionsPage(photos, pal, words)
            }
            LensTabBar(backdrop, motion, cfg, pal, words)

            // The lab's own controls stay left-to-right and are not part of what the glass sees.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(Modifier.fillMaxSize()) {
                    if (cfg.showStats) {
                        DisposableEffect(Unit) {
                            stats.start()
                            onDispose { stats.stop() }
                        }
                        LaunchedEffect(Unit) { stats.run() }
                        val t = stats.text.value
                        if (t.isNotEmpty()) {
                            BasicText(
                                t,
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                                    .padding(top = 54.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(pal.cell.copy(alpha = .85f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                style = Type.small.copy(color = pal.label),
                            )
                        }
                    }
                    LabButton(
                        pal, { panel = !panel },
                        Modifier
                            .align(if (he) Alignment.TopStart else Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(10.dp),
                    )
                    if (panel) LabPanel(cfg, pal, activity) { panel = false }
                }
            }
        }
    }
}
