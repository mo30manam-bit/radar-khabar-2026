package ir.radarkhabar.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.app.AlertDialog
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContentValues
import android.provider.MediaStore
import android.net.Uri
import android.os.Environment
import android.widget.Button
import android.widget.FrameLayout
import android.view.Gravity
import android.view.ViewGroup
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import android.widget.EditText
import android.text.InputType
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.widget.TextView
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

class MainActivity : AppCompatActivity() {
    private val securityPrefs by lazy { getSharedPreferences("radar_security", Context.MODE_PRIVATE) }
    private var securityLockVisible = false
    private var securityBlurOverlay: View? = null
    private var lastActivityAt = 0L
    private val securityHandler = Handler(Looper.getMainLooper())
    private val idleLockCheck = object : Runnable {
        override fun run() {
            if (securityPrefs.getBoolean("enabled", false) && lastActivityAt > 0L &&
                SystemClock.elapsedRealtime() - lastActivityAt >= 15 * 60 * 1000L) showSecurityLock()
            else securityHandler.postDelayed(this, 30_000L)
        }
    }
    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private var lastBackPressedAt = 0L
    private var activeUpdateDownloadId = -1L
    private var pendingInstallerUri: Uri? = null
    private var downloadReceiverRegistered = false
    private val updateDownloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            handleCompletedUpdateDownload(completedId)
        }
    }
    private val updateEnforcementHandler = Handler(Looper.getMainLooper())
    private val updateEnforcementCheck = object : Runnable {
        override fun run() {
            checkForAppUpdate(showUpToDate = false, suppressOptionalPrompt = true)
            updateEnforcementHandler.postDelayed(this, 5 * 60 * 1000L)
        }
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.rgb(16, 24, 32)
        window.navigationBarColor = Color.rgb(16, 24, 32)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        setContentView(R.layout.activity_main)
        val downloadFilter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(updateDownloadReceiver, downloadFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(updateDownloadReceiver, downloadFilter)
        }
        downloadReceiverRegistered = true

        // Keep the WebView below the status bar and camera/display cutout.
        val appRoot = findViewById<FrameLayout>(R.id.app_root)
        ViewCompat.setOnApplyWindowInsetsListener(appRoot) { view, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            val cutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout())
            view.setPadding(
                maxOf(bars.left, cutout.left),
                maxOf(bars.top, cutout.top),
                maxOf(bars.right, cutout.right),
                maxOf(bars.bottom, cutout.bottom)
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(appRoot)

        swipeRefresh = findViewById(R.id.swipe_refresh)
        webView = findViewById(R.id.webview)
        swipeRefresh.setColorSchemeColors(Color.rgb(189, 48, 56), Color.rgb(189, 150, 84))
        swipeRefresh.setOnChildScrollUpCallback { _, _ -> webView.scrollY > 0 }
        swipeRefresh.setOnRefreshListener {
            webView.reload()
        }
        webView.settings.javaScriptEnabled = true
        webView.addJavascriptInterface(AppUpdateBridge(), "RadarAndroid")
        webView.settings.domStorageEnabled = true
        // Always fetch the latest GitHub Pages HTML/JS instead of showing a stale cached page.
        webView.settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
        webView.settings.databaseEnabled = true
        webView.settings.loadsImagesAutomatically = true
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                swipeRefresh.isRefreshing = false
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: android.webkit.WebResourceError
            ) {
                if (request.isForMainFrame) swipeRefresh.isRefreshing = false
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val host = uri.host ?: return true
                return if (host == "mo30manam-bit.github.io") {
                    false
                } else {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                    true
                }
            }
        }
        val target = intent.getStringExtra("target_url")
        webView.loadUrl(if (target?.startsWith(BuildConfig.SITE_URL) == true) target else BuildConfig.SITE_URL)

        askNotificationPermission()
        lastActivityAt = SystemClock.elapsedRealtime()
        securityHandler.postDelayed(idleLockCheck, 30_000L)
        if (securityPrefs.getBoolean("enabled", false)) webView.post { showSecurityLock() }
        // Silently check for a newer APK on every app launch; Android still asks the user to install it.
        checkForAppUpdate(showUpToDate = false)
        updateEnforcementHandler.postDelayed(updateEnforcementCheck, 5 * 60 * 1000L)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    // One Back press returns to the previous page/menu in WebView history.
                    lastBackPressedAt = 0L
                    webView.goBack()
                } else {
                    // At the home screen, require two Back presses within 2 seconds to exit.
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastBackPressedAt < 2000L) {
                        finish()
                    } else {
                        lastBackPressedAt = now
                        Toast.makeText(
                            this@MainActivity,
                            "برای خروج، دوباره دکمه بازگشت را بزنید",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        })
    }


    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_DOWN && !securityLockVisible) lastActivityAt = SystemClock.elapsedRealtime()
        return super.dispatchTouchEvent(event)
    }

    override fun onPause() {
        if (securityPrefs.getBoolean("enabled", false)) securityPrefs.edit().putBoolean("lock_on_resume", true).apply()
        super.onPause()
    }

    inner class AppUpdateBridge {
        @JavascriptInterface fun securityStatus(): String =
            JSONObject().put("enabled", securityPrefs.getBoolean("enabled", false))
                .put("biometric", securityPrefs.getBoolean("biometric", false))
                .put("biometricAvailable", biometricAvailable())
                .put("pattern", patternConfigured()).toString()
        @JavascriptInterface fun setupSecurityPattern() { runOnUiThread { promptPatternSetup() } }
        @JavascriptInterface fun removeSecurityPattern() {
            runOnUiThread {
                verifyPasswordDialog("برای حذف الگوی ذخیره‌شده، رمز اصلی برنامه را وارد کن.") {
                    securityPrefs.edit().remove("pattern_salt").remove("pattern_hash").apply()
                    Toast.makeText(this@MainActivity, "الگوی امنیتی حذف شد.", Toast.LENGTH_SHORT).show()
                    webView.post { webView.evaluateJavascript("window.dispatchEvent(new Event('radar-security-changed'))", null) }
                }
            }
        }
        @JavascriptInterface fun enableSecurity() { runOnUiThread { promptNewPassword() } }
        @JavascriptInterface fun disableSecurity() { runOnUiThread { verifyPasswordDialog("برای خاموش کردن امنیت، رمز فعلی را وارد کن.") {
            securityPrefs.edit().putBoolean("enabled", false).putBoolean("biometric", false).putBoolean("lock_on_resume", false).apply()
            Toast.makeText(this@MainActivity, "امنیت غیرفعال شد.", Toast.LENGTH_SHORT).show()
        } } }
        @JavascriptInterface fun changeSecurityPassword() { runOnUiThread { verifyPasswordDialog("رمز فعلی را وارد کن.") { promptNewPassword() } } }
        @JavascriptInterface fun setBiometricEnabled(enabled: Boolean): String {
            if (!securityPrefs.getBoolean("enabled", false)) return "security_disabled"
            if (enabled && !biometricAvailable()) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "ابتدا اثر انگشت یا تشخیص چهره را در تنظیمات گوشی ثبت کن.", Toast.LENGTH_LONG).show()
                }
                return "biometric_unavailable"
            }
            // SharedPreferences.apply() updates the in-memory value synchronously.
            // Do not defer this write to runOnUiThread: the WebView immediately reads
            // securityStatus() after the bridge call and would otherwise reset the checkbox.
            securityPrefs.edit().putBoolean("biometric", enabled).apply()
            runOnUiThread {
                Toast.makeText(this@MainActivity,
                    if (enabled) "ورود زیست‌سنجی فعال شد." else "ورود زیست‌سنجی غیرفعال شد.",
                    Toast.LENGTH_SHORT).show()
            }
            return "ok"
        }

        @JavascriptInterface
        fun checkForUpdate() {
            runOnUiThread { checkForAppUpdate() }
        }

        @JavascriptInterface
        fun installedAppVersion(): String = BuildConfig.VERSION_NAME

        @JavascriptInterface
        fun downloadTextFile(filename: String, content: String) {
            try {
                val safeName = filename.replace("/", "_").replace("\\", "_").ifBlank { "radar-khabar.txt" }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Radar Khabar")
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Cannot create download file")
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                        output.write(content.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Cannot write download file")
                    runOnUiThread { Toast.makeText(this@MainActivity, "خبر در پوشه Downloads/Radar Khabar ذخیره شد.", Toast.LENGTH_LONG).show() }
                } else {
                    val directory = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
                    val file = java.io.File(directory, safeName)
                    file.writeText(content, Charsets.UTF_8)
                    runOnUiThread { Toast.makeText(this@MainActivity, "خبر ذخیره شد: " + file.absolutePath, Toast.LENGTH_LONG).show() }
                }
            } catch (error: Exception) {
                runOnUiThread { Toast.makeText(this@MainActivity, "ذخیره خبر ناموفق بود؛ دوباره تلاش کن.", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun checkForAppUpdate(showUpToDate: Boolean = true, suppressOptionalPrompt: Boolean = false) {
        if (showUpToDate) Toast.makeText(this, "در حال بررسی نسخهٔ جدید…", Toast.LENGTH_SHORT).show()
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("https://mo30manam-bit.github.io/radar-khabar-2026/app-version.json").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000
                    readTimeout = 12000
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val data = connection.inputStream.bufferedReader().use { it.readText() }
                val latest = JSONObject(data)
                val latestCode = latest.getInt("versionCode")
                val latestName = latest.getString("versionName")
                val apkUrl = latest.getString("apkUrl")
                val assetId = latest.optLong("assetId", 0L)
            val publishedAt = latest.optString("publishedAt", "")
            val graceHours = latest.optInt("requiredUpdateAfterHours", 720).coerceIn(0, 720)
            val releaseMillis = try {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.parse(publishedAt)?.time
            } catch (_: Exception) { null }
            val mandatory = releaseMillis != null &&
                System.currentTimeMillis() - releaseMillis >= graceHours * 60L * 60L * 1000L
                val currentCode = if (Build.VERSION.SDK_INT >= 28) {
                    packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, 0).versionCode
                }
                runOnUiThread {
                    if (latestCode > currentCode) {
                        notifyAppUpdateAvailable(latestCode, latestName)
                    }
                    if (latestCode > currentCode && (mandatory || !suppressOptionalPrompt)) {
                        val builder = AlertDialog.Builder(this)
                            .setTitle(if (mandatory) "به‌روزرسانی اجباری رادار خبر" else "نسخهٔ جدید رادار خبر")
                            .setMessage(if (mandatory) "مهلت یک‌ماههٔ این نسخه تمام شده است. برای ادامهٔ استفاده باید نسخهٔ $latestName را دریافت و نصب کنی." else "نسخهٔ $latestName آمادهٔ دریافت است. تا پایان مهلت یک‌ماهه می‌توانی بعداً به‌روزرسانی کنی.")
                            .setPositiveButton("دانلود آپدیت") { _, _ -> downloadUpdate(apkUrl, latestName, assetId) }
                        if (!mandatory) builder.setNegativeButton("بعداً", null)
                        val updateDialog = builder.create()
                        updateDialog.setCancelable(!mandatory)
                        updateDialog.setCanceledOnTouchOutside(!mandatory)
                        updateDialog.show()
                        if (mandatory) updateDialog.setOnKeyListener { _, _, _ -> true }
                    } else if (showUpToDate) {
                        AlertDialog.Builder(this)
                            .setTitle("رادار خبر به‌روز است")
                            .setMessage("نسخهٔ نصب‌شده: " + BuildConfig.VERSION_NAME)
                            .setPositiveButton("باشه", null)
                            .show()
                    }
                }
            } catch (e: Exception) {
                if (showUpToDate) runOnUiThread {
                    AlertDialog.Builder(this)
                        .setTitle("بررسی به‌روزرسانی ناموفق بود")
                        .setMessage("اتصال به سرور نسخه‌ها برقرار نشد. اینترنت را بررسی و دوباره تلاش کن.")
                        .setPositiveButton("باشه", null)
                        .show()
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun notifyAppUpdateAvailable(versionCode: Int, versionName: String) {
        val prefs = getSharedPreferences("radar_app_updates", Context.MODE_PRIVATE)
        if (prefs.getInt("last_notified_version_code", 0) >= versionCode) return

        val channelId = "radar_app_updates"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "به‌روزرسانی‌های رادار خبر",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "اعلان انتشار نسخه‌های جدید اپلیکیشن"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 4102, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("نسخهٔ جدید رادار خبر منتشر شد")
            .setContentText("نسخهٔ $versionName آمادهٔ دریافت است؛ برای به‌روزرسانی اپ را باز کنید.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("نسخهٔ $versionName منتشر شده و آمادهٔ دریافت است. برای دانلود و نصب، رادار خبر را باز کنید."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(4102, notification)
            prefs.edit().putInt("last_notified_version_code", versionCode).apply()
        } catch (_: SecurityException) {
            // Notification permission may be denied by the user; the in-app update prompt still works.
        }
    }

    private fun downloadUpdate(apkUrl: String, versionName: String, assetId: Long) {
        try {
            val parsedFallback = Uri.parse(apkUrl)
            require(parsedFallback.scheme == "https" && parsedFallback.host == "github.com") {
                "آدرس جایگزین دانلود معتبر نیست."
            }
            val usesAssetApi = assetId > 0L
            val primaryUrl = if (usesAssetApi) {
                "https://api.github.com/repos/mo30manam-bit/radar-khabar-2026/releases/assets/$assetId"
            } else apkUrl
            val parsedPrimary = Uri.parse(primaryUrl)
            require(parsedPrimary.scheme == "https" &&
                parsedPrimary.host in setOf("api.github.com", "github.com")) {
                "آدرس دانلود معتبر نیست."
            }
            val prefs = getSharedPreferences("radar_app_updates", Context.MODE_PRIVATE)
            prefs.edit()
                .putString("fallback_apk_url", apkUrl)
                .putString("fallback_version_name", versionName)
                .putBoolean("fallback_attempted", false)
                .apply()
            enqueueUpdateDownload(primaryUrl, versionName, usesAssetApi)
        } catch (e: Exception) {
            android.util.Log.e("RadarUpdate", "Unable to prepare APK download", e)
            Toast.makeText(this, "شروع دانلود ناموفق بود. اینترنت و فضای خالی گوشی را بررسی کن و دوباره بزن.", Toast.LENGTH_LONG).show()
        }
    }

    private fun enqueueUpdateDownload(downloadUrl: String, versionName: String, usesAssetApi: Boolean) {
        val parsedUrl = Uri.parse(downloadUrl)
        val request = DownloadManager.Request(parsedUrl)
            .addRequestHeader("User-Agent", "RadarKhabar-Android")
            .addRequestHeader("Accept", if (usesAssetApi) "application/octet-stream" else "application/vnd.android.package-archive")
            .addRequestHeader("X-GitHub-Api-Version", "2022-11-28")
            .setTitle("رادار خبر $versionName")
            .setDescription(if (usesAssetApi) "در حال دریافت فایل نصب؛ مسیر امن انتشار" else "در حال دریافت فایل نصب از مسیر جایگزین")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
            .setVisibleInDownloadsUi(true)
            .setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS,
                "radar-khabar-$versionName.apk"
            )
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        activeUpdateDownloadId = manager.enqueue(request)
        getSharedPreferences("radar_app_updates", Context.MODE_PRIVATE).edit()
            .putLong("active_download_id", activeUpdateDownloadId)
            .remove("installer_prompted_download_id")
            .apply()
        val cursor = manager.query(DownloadManager.Query().setFilterById(activeUpdateDownloadId))
        val started = try {
            cursor.use {
                it.moveToFirst() &&
                    it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) in
                    listOf(DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED)
            }
        } catch (_: Exception) { false }
        Toast.makeText(
            this,
            if (started) "دانلود نسخهٔ $versionName شروع شد؛ پیشرفت را از اعلان‌ها ببین." else "درخواست دانلود ثبت شد؛ وضعیت آن را در اعلان‌ها بررسی کن.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun handleCompletedUpdateDownload(downloadId: Long) {
        val prefs = getSharedPreferences("radar_app_updates", Context.MODE_PRIVATE)
        if (downloadId <= 0L || downloadId != prefs.getLong("active_download_id", -1L)) return
        if (prefs.getLong("installer_prompted_download_id", -1L) == downloadId) return

        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
        val successful = try {
            cursor.use {
                it.moveToFirst() &&
                    it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL
            }
        } catch (_: Exception) {
            false
        }
        if (!successful) {
            val managerForReason = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val reason = try {
                managerForReason.query(DownloadManager.Query().setFilterById(downloadId)).use {
                    if (it.moveToFirst()) it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)) else 0
                }
            } catch (_: Exception) { 0 }
            val detail = when (reason) {
                DownloadManager.ERROR_CANNOT_RESUME -> "دریافت از سر گرفته نشد"
                DownloadManager.ERROR_DEVICE_NOT_FOUND -> "فضای ذخیره‌سازی در دسترس نیست"
                DownloadManager.ERROR_FILE_ERROR -> "خطای ذخیره فایل"
                DownloadManager.ERROR_HTTP_DATA_ERROR -> "خطای انتقال داده"
                DownloadManager.ERROR_INSUFFICIENT_SPACE -> "فضای خالی کافی نیست"
                DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "تغییرمسیر دانلود ناموفق بود"
                DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "سرور فایل را نپذیرفت"
                DownloadManager.ERROR_UNKNOWN -> "خطای نامشخص دانلود"
                else -> "اتصال یا دریافت فایل ناموفق بود"
            }
            val fallbackUrl = prefs.getString("fallback_apk_url", null)
            val fallbackVersion = prefs.getString("fallback_version_name", null) ?: BuildConfig.VERSION_NAME
            if (!prefs.getBoolean("fallback_attempted", false) && !fallbackUrl.isNullOrBlank()) {
                prefs.edit().putBoolean("fallback_attempted", true).apply()
                Toast.makeText(this, "مسیر اول دانلود ناموفق بود ($detail)؛ مسیر جایگزین را امتحان می‌کنم…", Toast.LENGTH_LONG).show()
                try {
                    enqueueUpdateDownload(fallbackUrl, fallbackVersion, false)
                } catch (fallbackError: Exception) {
                    android.util.Log.e("RadarUpdate", "Fallback APK download failed to start", fallbackError)
                    Toast.makeText(this, "دانلود از هر دو مسیر ناموفق بود. اینترنت و فضای خالی گوشی را بررسی کن.", Toast.LENGTH_LONG).show()
                }
            } else {
                Toast.makeText(this, "دانلود ناموفق بود: $detail. دوباره تلاش کن.", Toast.LENGTH_LONG).show()
            }
            return
        }

        val uri = manager.getUriForDownloadedFile(downloadId)
        if (uri == null) {
            Toast.makeText(this, "فایل دانلودشده پیدا نشد؛ از اعلان دانلود آن را باز کن.", Toast.LENGTH_LONG).show()
            return
        }
        pendingInstallerUri = uri
        if (!hasWindowFocus()) {
            showDownloadReadyNotification(downloadId)
            return
        }
        launchApkInstaller(uri, downloadId)
    }

    private fun showDownloadReadyNotification(downloadId: Long) {
        val channelId = "radar_app_updates"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "به‌روزرسانی‌های رادار خبر",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "اعلان آماده بودن فایل نصب رادار خبر" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("completed_update_download_id", downloadId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 4103, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("دانلود رادار خبر کامل شد")
            .setContentText("برای باز کردن صفحه نصب، این اعلان را لمس کن.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(4103, notification)
        } catch (_: SecurityException) {
            Toast.makeText(this, "دانلود کامل شد؛ اپ را باز کن تا صفحه نصب نمایش داده شود.", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchApkInstaller(uri: Uri, downloadId: Long? = null) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
                AlertDialog.Builder(this)
                    .setTitle("اجازهٔ نصب به‌روزرسانی")
                    .setMessage("فقط یک بار اجازهٔ «نصب برنامه‌های ناشناس» را برای رادار خبر فعال کن. بعد از برگشت، صفحهٔ نصب دوباره باز می‌شود.")
                    .setPositiveButton("رفتن به تنظیمات") { _, _ ->
                        pendingInstallerUri = uri
                        startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    }
                    .setNegativeButton("بعداً", null)
                    .show()
                return
            }
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(installIntent)
            if (downloadId != null) {
                getSharedPreferences("radar_app_updates", Context.MODE_PRIVATE).edit()
                    .putLong("installer_prompted_download_id", downloadId)
                    .apply()
            }
            NotificationManagerCompat.from(this).cancel(4103)
            pendingInstallerUri = null
        } catch (_: Exception) {
            Toast.makeText(this, "دانلود کامل شد، اما باز کردن نصب‌کننده ممکن نشد. مجوز نصب از این منبع را بررسی کن.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (securityPrefs.getBoolean("enabled", false) && securityPrefs.getBoolean("lock_on_resume", false)) {
            securityPrefs.edit().putBoolean("lock_on_resume", false).apply()
            window.decorView.post { showSecurityLock() }
        }
        if (pendingInstallerUri == null) {
            val savedDownloadId = getSharedPreferences("radar_app_updates", Context.MODE_PRIVATE)
                .getLong("active_download_id", -1L)
            if (savedDownloadId > 0L) handleCompletedUpdateDownload(savedDownloadId)
        }
        pendingInstallerUri?.let { uri ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
                val savedId = getSharedPreferences("radar_app_updates", Context.MODE_PRIVATE).getLong("active_download_id", -1L)
                launchApkInstaller(uri, if (savedId > 0L) savedId else null)
            }
        }
    }

    private fun biometricAvailable(): Boolean =
        BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    private inner class PatternLockView(context: Context, private val onPatternComplete: (List<Int>) -> Unit) : View(context) {
        private val selected = mutableListOf<Int>()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val centers = ArrayList<Pair<Float, Float>>(9)
        private var tracking = false
        init {
            minimumHeight = (340 * resources.displayMetrics.density).toInt()
            contentDescription = "الگوی امنیتی ۹ نقطه‌ای؛ حداقل چهار نقطه را به هم وصل کن"
            isFocusable = true
        }
        private fun buildCenters() {
            centers.clear()
            val side = minOf(width.toFloat(), height.toFloat()) * 0.90f
            val left = (width - side) / 2f
            val top = (height - side) / 2f
            for (row in 0..2) for (col in 0..2) centers.add(Pair(left + side * (col + 0.5f) / 3f, top + side * (row + 0.5f) / 3f))
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            buildCenters()
            val radius = minOf(width.toFloat(), height.toFloat()) * 0.90f * 0.055f
            if (selected.isNotEmpty()) {
                path.reset()
                selected.forEachIndexed { index, point ->
                    val (x, y) = centers[point]
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                paint.color = Color.rgb(189, 48, 56); paint.strokeWidth = radius * 0.55f
                paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
                canvas.drawPath(path, paint)
            }
            centers.forEachIndexed { index, point ->
                paint.style = Paint.Style.FILL
                paint.color = if (selected.contains(index)) Color.rgb(189, 48, 56) else Color.rgb(130, 140, 150)
                canvas.drawCircle(point.first, point.second, if (selected.contains(index)) radius * 1.18f else radius, paint)
                if (selected.contains(index)) { paint.color = Color.WHITE; canvas.drawCircle(point.first, point.second, radius * 0.34f, paint) }
            }
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { selected.clear(); tracking = true; addNearest(event.x, event.y); parent?.requestDisallowInterceptTouchEvent(true); invalidate(); return true }
                MotionEvent.ACTION_MOVE -> { if (tracking) { addNearest(event.x, event.y); invalidate() }; return true }
                MotionEvent.ACTION_UP -> {
                    if (tracking) {
                        addNearest(event.x, event.y); tracking = false
                        val result = selected.toList(); selected.clear(); invalidate()
                        if (result.size >= 4) onPatternComplete(result)
                        else Toast.makeText(context, "الگو باید حداقل ۴ نقطه داشته باشد.", Toast.LENGTH_SHORT).show()
                    }
                    parent?.requestDisallowInterceptTouchEvent(false); return true
                }
                MotionEvent.ACTION_CANCEL -> { tracking = false; selected.clear(); invalidate(); parent?.requestDisallowInterceptTouchEvent(false); return true }
            }
            return true
        }
        private fun addNearest(x: Float, y: Float) {
            if (centers.size != 9) buildCenters()
            val limit = minOf(width.toFloat(), height.toFloat()) * 0.90f * 0.17f
            val nearest = centers.indices.minByOrNull { i ->
                val dx = centers[i].first - x; val dy = centers[i].second - y; dx * dx + dy * dy
            } ?: return
            val dx = centers[nearest].first - x; val dy = centers[nearest].second - y
            if (dx * dx + dy * dy <= limit * limit && !selected.contains(nearest)) selected.add(nearest)
        }
    }

    private fun savePattern(pattern: List<Int>) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPassword(pattern.joinToString(","), salt)
        securityPrefs.edit().putString("pattern_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pattern_hash", Base64.encodeToString(hash, Base64.NO_WRAP)).apply()
    }
    private fun verifyPattern(pattern: List<Int>): Boolean = try {
        val salt = Base64.decode(securityPrefs.getString("pattern_salt", "") ?: "", Base64.NO_WRAP)
        val saved = Base64.decode(securityPrefs.getString("pattern_hash", "") ?: "", Base64.NO_WRAP)
        java.security.MessageDigest.isEqual(saved, hashPassword(pattern.joinToString(","), salt))
    } catch (_: Exception) { false }
    private fun patternConfigured(): Boolean = !securityPrefs.getString("pattern_hash", "").isNullOrBlank()

    private fun promptPatternSetup() {
        if (!securityPrefs.getBoolean("enabled", false)) {
            Toast.makeText(this, "ابتدا قفل امنیتی را فعال کن.", Toast.LENGTH_SHORT).show(); return
        }
        var first: List<Int>? = null
        lateinit var prompt: TextView
        lateinit var dialog: AlertDialog
        val patternView = PatternLockView(this) { current ->
            if (first == null) {
                first = current
                prompt.text = "حالا همان الگو را برای تأیید دوباره رسم کن."
                Toast.makeText(this, "الگو ثبت شد؛ دوباره رسمش کن.", Toast.LENGTH_SHORT).show()
            } else if (first == current) {
                savePattern(current)
                Toast.makeText(this, "الگوی امنیتی ذخیره شد.", Toast.LENGTH_SHORT).show()
                webView.post { webView.evaluateJavascript("window.dispatchEvent(new Event('radar-security-changed'))", null) }
                dialog.dismiss()
            } else {
                first = null
                prompt.text = "الگوها یکسان نبودند. از ابتدا رسم کن."
                Toast.makeText(this, "الگوها یکسان نیستند؛ دوباره تلاش کن.", Toast.LENGTH_SHORT).show()
            }
        }
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, (8 * resources.displayMetrics.density).toInt())
            prompt = TextView(this@MainActivity).apply {
                text = "یک الگوی حداقل ۴ نقطه‌ای رسم کن."
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, pad)
            }
            addView(prompt, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(patternView, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (360 * resources.displayMetrics.density).toInt()))
        }
        dialog = AlertDialog.Builder(this).setTitle("تنظیم الگوی امنیتی").setView(layout).setNegativeButton("انصراف", null).create()
        dialog.show()
        val density = resources.displayMetrics.density
        val dialogWidth = (resources.displayMetrics.widthPixels - (32 * density).toInt())
            .coerceAtLeast((280 * density).toInt())
        dialog.window?.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun hashPassword(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun verifyPassword(password: String): Boolean = try {
        val salt = Base64.decode(securityPrefs.getString("salt", "") ?: "", Base64.NO_WRAP)
        val saved = Base64.decode(securityPrefs.getString("hash", "") ?: "", Base64.NO_WRAP)
        java.security.MessageDigest.isEqual(saved, hashPassword(password, salt))
    } catch (_: Exception) { false }

    private fun promptNewPassword() {
        val one = EditText(this).apply { hint = "رمز جدید (حداقل ۶ نویسه)"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val two = EditText(this).apply { hint = "تکرار رمز"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val box = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(48, 8, 48, 0); addView(one); addView(two) }
        val dialog = AlertDialog.Builder(this).setTitle("تنظیم رمز رادار").setView(box).setNegativeButton("انصراف", null).setPositiveButton("ذخیره", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (one.text.length < 6 || one.text.toString() != two.text.toString()) Toast.makeText(this, "رمزها یکسان نیستند یا کمتر از ۶ نویسه‌اند.", Toast.LENGTH_SHORT).show()
                else {
                    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    val hash = hashPassword(one.text.toString(), salt)
                    securityPrefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                        .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
                        .putBoolean("enabled", true).putBoolean("lock_on_resume", false).apply()
                    lastActivityAt = SystemClock.elapsedRealtime()
                    Toast.makeText(this, "قفل امنیتی فعال شد.", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }

    private fun verifyPasswordDialog(message: String, success: () -> Unit) {
        val field = EditText(this).apply { hint = "رمز فعلی"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        AlertDialog.Builder(this).setTitle("تأیید هویت").setMessage(message).setView(field)
            .setNegativeButton("انصراف", null).setPositiveButton("تأیید") { _, _ ->
                if (verifyPassword(field.text.toString())) success()
                else Toast.makeText(this, "رمز اشتباه است.", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun setSecurityBackgroundBlur(blurred: Boolean) {
        if (!::webView.isInitialized) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            webView.setRenderEffect(
                if (blurred) RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP) else null
            )
        }
        val root = findViewById<FrameLayout>(R.id.app_root)
        if (blurred) {
            if (securityBlurOverlay == null) {
                securityBlurOverlay = View(this).apply {
                    setBackgroundColor(Color.argb(105, 0, 0, 0))
                    isClickable = true
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    contentDescription = "محتوای برنامه تا باز شدن قفل پنهان است"
                }
                root.addView(
                    securityBlurOverlay,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        } else {
            securityBlurOverlay?.let { root.removeView(it) }
            securityBlurOverlay = null
        }
    }

    private fun showSecurityLock() {
        if (securityLockVisible || !securityPrefs.getBoolean("enabled", false) || isFinishing) return
        securityLockVisible = true
        setSecurityBackgroundBlur(true)
        val field = EditText(this).apply { hint = "رمز برنامه"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        lateinit var dialog: AlertDialog
        val lockContent = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL; setPadding(32, 8, 32, 0)
            addView(TextView(this@MainActivity).apply { text = "برای ورود، رمز برنامه یا الگوی ثبت‌شده را وارد کن."; textSize = 14f })
            addView(field, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (patternConfigured()) {
                addView(TextView(this@MainActivity).apply { text = "یا الگوی امنیتی را رسم کن:"; textSize = 14f; gravity = Gravity.CENTER; setPadding(0, 14, 0, 0) })
                addView(PatternLockView(this@MainActivity) { pattern ->
                    if (verifyPattern(pattern)) {
                        securityLockVisible = false; setSecurityBackgroundBlur(false); lastActivityAt = SystemClock.elapsedRealtime(); dialog.dismiss()
                    } else Toast.makeText(this@MainActivity, "الگو صحیح نیست؛ دوباره تلاش کن.", Toast.LENGTH_SHORT).show()
                }, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (230 * resources.displayMetrics.density).toInt()))
            }
        }
        dialog = AlertDialog.Builder(this).setTitle("قفل امنیتی رادار")
            .setView(lockContent).setCancelable(false).setPositiveButton("باز کردن با رمز", null)
            .apply { if (securityPrefs.getBoolean("biometric", false) && biometricAvailable()) setNeutralButton("اثر انگشت / چهره", null) }.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (verifyPassword(field.text.toString())) {
                    securityLockVisible = false; setSecurityBackgroundBlur(false); lastActivityAt = SystemClock.elapsedRealtime(); dialog.dismiss()
                } else Toast.makeText(this, "رمز صحیح نیست.", Toast.LENGTH_SHORT).show()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
                val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        securityLockVisible = false; setSecurityBackgroundBlur(false); lastActivityAt = SystemClock.elapsedRealtime(); dialog.dismiss()
                    }
                })
                val info = BiometricPrompt.PromptInfo.Builder().setTitle("باز کردن قفل رادار")
                    .setSubtitle("روش زیست‌سنجی ثبت‌شده در گوشی").setNegativeButtonText("استفاده از رمز برنامه").build()
                prompt.authenticate(info)
            }
        }
        dialog.show()
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onDestroy() {
        updateEnforcementHandler.removeCallbacks(updateEnforcementCheck)
        securityHandler.removeCallbacks(idleLockCheck)
        if (downloadReceiverRegistered) unregisterReceiver(updateDownloadReceiver)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val target = intent.getStringExtra("target_url")
        if (target?.startsWith(BuildConfig.SITE_URL) == true) webView.loadUrl(target)
    }
}
