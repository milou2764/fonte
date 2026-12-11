package com.fonte.platform

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock as jvmWithLock

actual class Lock actual constructor() {
    private val lock = ReentrantLock()
    actual fun <T> withLock(block: () -> T): T = lock.jvmWithLock(block)
}

actual fun databasePath(name: String): String = AppContext.context.getDatabasePath(name).absolutePath

actual fun shareText(subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    AppContext.context.startActivity(
        Intent.createChooser(send, subject).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

actual fun openUrl(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    AppContext.context.startActivity(intent)
}

actual fun copyToClipboard(label: String, text: String) {
    val manager = AppContext.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

actual fun toast(text: String) {
    Toast.makeText(AppContext.context, text, Toast.LENGTH_SHORT).show()
}

actual fun scanBarcode(onResult: (String) -> Unit, onError: (String) -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
        .build()
    GmsBarcodeScanning.getClient(AppContext.context, options).startScan()
        .addOnSuccessListener { barcode -> barcode.rawValue?.let(onResult) }
        .addOnFailureListener { error ->
            val message = error.localizedMessage ?: ""
            onError(
                // Premier scan : Google Play télécharge le module de lecture en arrière-plan.
                if (message.contains("module", ignoreCase = true))
                    "Le lecteur de codes-barres se télécharge (Google Play). Réessaie dans quelques secondes."
                else "Lecture impossible : ${message.ifBlank { "scanner indisponible" }}."
            )
        }
}

private val client: HttpClient by lazy { HttpClient(OkHttp) }
actual fun httpClient(): HttpClient = client

@Composable
actual fun rememberNotificationPermissionRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return {
        if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else onResult(true)
    }
}

actual fun systemLanguage(): String = java.util.Locale.getDefault().language

actual val supportsDynamicColors: Boolean get() = android.os.Build.VERSION.SDK_INT >= 31

@androidx.compose.runtime.Composable
actual fun dynamicColorScheme(dark: Boolean): androidx.compose.material3.ColorScheme? {
    if (android.os.Build.VERSION.SDK_INT < 31) return null
    val context = androidx.compose.ui.platform.LocalContext.current
    return if (dark) androidx.compose.material3.dynamicDarkColorScheme(context)
    else androidx.compose.material3.dynamicLightColorScheme(context)
}

@androidx.compose.runtime.Composable
actual fun applySystemBars(dark: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.LaunchedEffect(dark) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}

actual fun refreshWidgets() {
    if (AppContext.ready) com.fonte.widget.SessionWidget.refresh(AppContext.context)
}

@Composable
actual fun KeepScreenOn(on: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}
