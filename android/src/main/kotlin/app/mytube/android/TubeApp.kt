package app.mytube.android

import app.mytube.ui.Quiet
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import coil3.request.allowHardware
import app.mytube.engine.JsSabr
import app.mytube.engine.Fallback
import app.mytube.engine.YouTube
import app.mytube.cast.Lan as NearLan
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import android.app.UiModeManager
import android.content.res.Configuration
import android.content.pm.PackageManager
import app.mytube.engine.Cipher
import app.mytube.engine.Sabr
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import app.mytube.data.Store
import app.mytube.ui.AppState
import app.mytube.ui.Platform
import app.mytube.ui.VideoPlayer
import app.mytube.ui.Caster
import app.mytube.cast.GoogleCast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import okio.Path
import okio.Path.Companion.toOkioPath
import kotlin.math.roundToInt

class TubeApp : Application() {
    lateinit var platform: AndroidPlatform
        private set
    val state: AppState by lazy { AppState(platform, Store(platform.dataDir)) }

    override fun onCreate() {
        super.onCreate()
        platform = AndroidPlatform(this)
        // an error that ends the app: written down first, and offered to copy the next time it opens (CrashDialog)
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val dir = File(filesDir, "mytube").apply { mkdirs() }
                File(dir, "crash.txt").writeText(
                    "MYtube ${app.mytube.ui.VERSION} · Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                        "thread ${t.name}\n" + e.stackTraceToString().take(12_000),
                )
            }
            before?.uncaughtException(t, e)
        }
        // new video notifications, also while MYtube is closed (not on a TV)
        if (!platform.tv) runCatching { UploadAlerts.schedule(this) }
    }
}

val Context.tube: TubeApp get() = applicationContext as TubeApp

class AndroidPlatform(private val app: Application) : Platform {
    override val name = "android"
    override val notifiesUploads: Boolean get() = !tv
    override fun readableImage(b: coil3.request.ImageRequest.Builder) = b.allowHardware(false)

    // the TV client's locked links (videos made for kids...): opened by yt-dlp's solver in a hidden WebView
    init {
        Cipher.solver = WebSolver(app)
        // what nothing else plays: SABR (BotGuard and the n solver in a hidden page), its formats kept in the cache while they play
        Sabr.dir = java.io.File(app.cacheDir, "sabr").apply { deleteRecursively() }
        // V8 with its JIT where the app carries it (arm64): no WebView, and faster than one; else the hidden WebView
        // (QuickJS only interprets, many times slower on a phone); QuickJS where neither is there
        val load = { name: String -> runCatching { app.assets.open(name).use { it.readBytes().decodeToString() } }.getOrNull() }
        val cache = java.io.File(app.cacheDir, "sabr-js")
        val web = runCatching { android.webkit.WebView.getCurrentWebViewPackage() != null }.getOrDefault(false)
        val lite = runCatching { app.assets.open("sabr-lite.js").close() }.isSuccess
        Sabr.host = when {
            lite && V8Runtime.available -> Fallback(JsSabr(load, cache) { V8Runtime(it, 512) }) { if (web) WebSabr(app) else JsSabr(load, cache) }
            web || !lite -> WebSabr(app)
            else -> JsSabr(load, cache)
        }
        YouTube.prewarm(4_000)
        Sabr.only = runCatching {
            app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA).metaData?.get("mytube.sabrOnly")?.toString() == "true"
        }.getOrDefault(false)
    }

    override val dataDir: Path = File(app.filesDir, "mytube").toOkioPath()
    override val cacheDir: Path = app.cacheDir.toOkioPath()
    /** the app logo picture (common/resources/logo.png, an asset): the play triangles on their black tile */
    override val appLogo: androidx.compose.ui.graphics.ImageBitmap? by lazy {
        runCatching {
            app.assets.open("logo.png").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap()
        }.getOrNull()
    }
    /** the Downloads page's Change opens Android's folder picker (an SD card too) */
    override val canChooseDownloads: Boolean get() = !isTv
    override fun mediaChanged(path: String) {
        runCatching { android.media.MediaScannerConnection.scanFile(app, arrayOf(path), null, null) }
    }
    override fun pickFolder(start: String, done: (String?) -> Unit) { activity?.pickFolder(done) ?: done(null) }
    /** a TV says so by its UI mode (Android TV, Google TV) or the leanback feature */
    private val isTv: Boolean by lazy {
        (app.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
    // Android's developer or accessibility setting that turns animations off (the animator scale at 0)
    override val stillScreen: Boolean
        get() = runCatching { android.provider.Settings.Global.getFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    override val weak: Boolean by lazy {
        val am = app.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        // TV sticks with 1.5 to 2 GB (Chromecast HD, Fire TV Stick 4K Max) may give an app a large heap and still
        // have a slow GPU: count them as small too (#142)
        val total = runCatching { android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem }.getOrDefault(0L)
        Runtime.getRuntime().maxMemory() <= 300L * 1024 * 1024 || am.isLowRamDevice ||
            (isTv && total in 1L..(2560L * 1024 * 1024))
    }
    // Settings → TV mode can force it either way (a TV box that doesn't say it is one)
    override val tv: Boolean
        get() = when (runCatching { (app as TubeApp).state.store.settings.value.tvMode }.getOrDefault(0)) {
            1 -> true
            2 -> false
            else -> isTv
        }
    // a TV has a remote, not a touch screen: it gets the wide layout and the keyboard player
    override val touch: Boolean get() = !tv
    private val playerLazy = lazy {
        AndroidPlayer.longBuffer = runCatching { (app as TubeApp).state.store.settings.value.longBuffer }.getOrDefault(false)
        AndroidPlayer(app).also { it.onScreen(appOnScreen) }
    }
    val androidPlayer by playerLazy
    /** the app is on the phone's screen (#129: the picture with Android Auto connected); never makes the player itself */
    var appOnScreen = true
        set(v) { field = v; if (playerLazy.isInitialized()) androidPlayer.onScreen(v) }
    override val player: VideoPlayer get() = androidPlayer

    /** lets multicast packets in while looking for Cast devices (Android drops them otherwise) */
    private val multicastLock by lazy {
        (app.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager)
            .createMulticastLock("mytube-cast").apply { setReferenceCounted(false) }
    }
    override val caster: Caster by lazy {
        GoogleCast(
            CoroutineScope(SupervisorJob() + Dispatchers.Main + Quiet),
            awake = { d -> CastService.set(app, d) },
            multicast = { on -> runCatching { if (on) multicastLock.acquire() else multicastLock.release() } },
        )
    }

    /** nearby devices: lets the other devices' hellos in, as for Cast */
    private val nearLock by lazy {
        (app.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager)
            .createMulticastLock("mytube-near").apply { setReferenceCounted(false) }
    }
    override val nearby: app.mytube.ui.Nearby by lazy {
        NearLan { on -> runCatching { if (on) nearLock.acquire() else nearLock.release() } }
    }

    /** set by the activity: runs file pickers and full screen, which need an Activity */
    var activity: MainActivity? = null

    override fun share(title: String, url: String): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, url)
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { app.startActivity(chooser); true } catch (e: ActivityNotFoundException) { false }
    }

    override val canVpnSettings get() = true
    override fun openVpnSettings() {
        try { app.startActivity(Intent(android.provider.Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { try { app.startActivity(Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    }

    override fun openExternal(url: String) {
        try {
            app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {}
    }

    override fun saveFile(name: String, mime: String, bytes: ByteArray, done: (Boolean) -> Unit) {
        activity?.saveFile(name, mime, bytes, done) ?: done(false)
    }

    override fun openTextFile(done: (String?) -> Unit) {
        activity?.openTextFile(done) ?: done(null)
    }

    override val canOpenFolderFiles: Boolean get() = !isTv
    override fun openFolderFiles(done: (List<Pair<String, String>>) -> Unit) { activity?.openFolderFiles(done) ?: done(emptyList()) }
    override fun openTextFiles(done: (List<Pair<String, String>>) -> Unit) {
        activity?.openTextFiles(done) ?: done(emptyList())
    }

    override fun setImmersive(on: Boolean) {
        activity?.setHideBars(on)
    }

    override val canPip: Boolean
        get() = !tv && android.os.Build.VERSION.SDK_INT >= 26 &&
            app.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
    override fun startPip() { activity?.startPip() }

    /** the Screenshot button: into Pictures/MYtube with MediaStore (no permission needed on Android 10+), and the clipboard */
    override fun saveScreenshot(png: String, name: String): String? = runCatching {
        if (Build.VERSION.SDK_INT < 29) return null
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/MYtube")
        }
        val r = app.contentResolver
        val uri = r.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        r.openOutputStream(uri)?.use { out -> java.io.File(png).inputStream().use { it.copyTo(out) } } ?: return null
        java.io.File(png).delete()
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newUri(r, name, uri))
        }
        uri.toString()
    }.getOrNull()
    override fun openScreenshot(at: String) {
        runCatching {
            app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(at), "image/png")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }
    override val screenshotOpen: String get() = "Open"
    override val linkSettings: Boolean get() = !tv && android.os.Build.VERSION.SDK_INT >= 31
    override fun openLinkSettings() {
        runCatching {
            app.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                android.net.Uri.parse("package:" + app.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    override fun fullscreenPortrait(portrait: Boolean) { activity?.fullPortrait = portrait }

    // the app's theme, not the phone's, behind and in the status and navigation bars: a dark theme on a phone in
    // light mode had a white strip with dark icons at the top (#280)
    override fun titleBar(background: androidx.compose.ui.graphics.Color) {
        val w = activity?.window ?: return
        w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(background.toArgb()))
        val light = background.luminance() > 0.5f
        androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    override fun setFullscreen(on: Boolean) {
        activity?.setFullscreen(on)
        // brightness set by the gesture lasts while in full screen; out of it the system's applies again
        if (!on) activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
    }

    private val audio by lazy { app.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    /** this window's brightness; until the gesture sets one it follows the system setting */
    private val haptics by lazy { Haptics(app) }
    override fun vibrate(type: androidx.compose.ui.hapticfeedback.HapticFeedbackType) = haptics.play(type)

    override fun brightness(): Float? {
        val w = activity?.window ?: return null
        val own = w.attributes.screenBrightness
        if (own >= 0) return own
        return runCatching { Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
    }

    override fun setBrightness(v: Float) {
        val w = activity?.window ?: return
        w.attributes = w.attributes.apply { screenBrightness = v.coerceIn(0.01f, 1f) }
    }

    override fun mediaVolume(): Float {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    override fun setMediaVolume(v: Float) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v.coerceIn(0f, 1f) * max).roundToInt(), 0)
    }

    /** Pretendard, one variable font file for every weight (assets: common/fonts) */
    override val font: androidx.compose.ui.text.font.FontFamily? by lazy {
        runCatching {
            androidx.compose.ui.text.font.FontFamily(listOf(400, 500, 600, 700, 800).map { w ->
                androidx.compose.ui.text.font.Font("PretendardVariable.ttf", app.assets, androidx.compose.ui.text.font.FontWeight(w),
                    variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w)))
            })
        }.getOrNull()
    }

    override fun wallpaperColors(dark: Boolean): ColorScheme? =
        if (Build.VERSION.SDK_INT < 31) null else if (dark) dynamicDarkColorScheme(app) else dynamicLightColorScheme(app)

    /** YTDLnis and Seal take a shared link and download it; the first one installed gets it */
    override fun externalDownload(url: String): Boolean {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        val pm = app.packageManager
        for (pkg in listOf("com.deniscerri.ytdl", "com.junkfood.seal", "com.junkfood.seal.foss")) {
            val target = Intent(send).setPackage(pkg)
            if (pm.queryIntentActivities(target, 0).isEmpty()) continue
            return try { app.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: ActivityNotFoundException) { false }
        }
        return false
    }

    override fun metered(): Boolean =
        (app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
    override fun charging(): Boolean =
        (app.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager).isCharging
}
