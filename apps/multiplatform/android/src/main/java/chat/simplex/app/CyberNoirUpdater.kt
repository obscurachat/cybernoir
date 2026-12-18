package chat.simplex.app

import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chat.simplex.common.model.ChatController
import chat.simplex.common.platform.Log
import chat.simplex.common.views.usersettings.cyberNoirUpdateBannerContent
import chat.simplex.common.views.usersettings.cyberNoirUpdateSectionContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

// ========================= Cyber Noir in-app updater =========================
// Fetches a small JSON manifest from the Obscura host, compares versionCode to this
// build, and (if newer) offers a one-tap download + install of the signed APK.
// Android refuses any update not signed with the same key, so a spoofed APK cannot
// replace the app. When Tor (SOCKS) is enabled the check/download go through it.
//
// >>> EDIT THIS to your Obscura host once chosen (clearnet host recommended; a .onion
//     host needs Orbot and may not resolve through Java's stack — use Obtainium there).
private const val UPDATE_MANIFEST_URL = "https://REPLACE-WITH-YOUR-HOST/fdroid/repo/latest.json"

private const val TAG = "CyberNoirUpdater"

data class CnUpdateInfo(val versionCode: Int, val versionName: String, val url: String, val notes: String)

private val cnChecking = mutableStateOf(false)
private val cnDownloading = mutableStateOf(-1)      // -1 = idle, 0..100 = progress
private val cnLatest = mutableStateOf<CnUpdateInfo?>(null)
private val cnError = mutableStateOf<String?>(null)

fun initCyberNoirUpdater() {
  cyberNoirUpdateSectionContent = { CyberNoirUpdateSectionImpl() }
  cyberNoirUpdateBannerContent = { CyberNoirUpdateBannerImpl() }
}

private fun socksProxy(): Proxy =
  if (ChatController.appPrefs.networkUseSocksProxy.get())
    Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", 9050))
  else Proxy.NO_PROXY

private fun openConn(urlStr: String): HttpURLConnection {
  val c = URL(urlStr).openConnection(socksProxy()) as HttpURLConnection
  c.connectTimeout = 15000
  c.readTimeout = 30000
  c.instanceFollowRedirects = true
  return c
}

private suspend fun fetchLatest(): CnUpdateInfo? = withContext(Dispatchers.IO) {
  val c = openConn(UPDATE_MANIFEST_URL)
  try {
    val text = c.inputStream.bufferedReader().use { it.readText() }
    val o = JSONObject(text)
    CnUpdateInfo(
      versionCode = o.getInt("versionCode"),
      versionName = o.optString("versionName", ""),
      url = o.getString("url"),
      notes = o.optString("notes", "")
    )
  } finally {
    c.disconnect()
  }
}

fun cnCheckForUpdate(scope: CoroutineScope, manual: Boolean) {
  if (cnChecking.value) return
  cnChecking.value = true
  cnError.value = null
  scope.launch {
    try {
      val info = fetchLatest()
      ChatController.appPrefs.cyberNoirLastUpdateCheck.set(System.currentTimeMillis().toString())
      cnLatest.value = if (info != null && info.versionCode > BuildConfig.VERSION_CODE) info else null
      if (manual && cnLatest.value == null) cnError.value = "You're on the latest version."
    } catch (e: Exception) {
      Log.e(TAG, "update check failed: ${e.stackTraceToString()}")
      if (manual) cnError.value = "Couldn't reach the update server."
    } finally {
      cnChecking.value = false
    }
  }
}

private fun cnInstall(scope: CoroutineScope, info: CnUpdateInfo) {
  if (cnDownloading.value >= 0) return
  cnDownloading.value = 0
  cnError.value = null
  scope.launch {
    try {
      val ctx = SimplexApp.context
      val dir = File(ctx.filesDir, "updates").apply { mkdirs() }
      val apk = File(dir, "cybernoir-update.apk")
      withContext(Dispatchers.IO) {
        val c = openConn(info.url)
        try {
          val total = c.contentLength
          var read = 0L
          c.inputStream.use { input ->
            apk.outputStream().use { out ->
              val buf = ByteArray(64 * 1024)
              while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                read += n
                if (total > 0) cnDownloading.value = ((read * 100) / total).toInt().coerceIn(0, 100)
              }
            }
          }
        } finally {
          c.disconnect()
        }
      }
      val uri = FileProvider.getUriForFile(ctx, "${BuildConfig.APPLICATION_ID}.provider", apk)
      val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      (mainActivity.get() ?: ctx).startActivity(intent)
    } catch (e: Exception) {
      Log.e(TAG, "update install failed: ${e.stackTraceToString()}")
      cnError.value = "Download failed. Try again."
    } finally {
      cnDownloading.value = -1
    }
  }
}

@Composable
private fun CyberNoirUpdateSectionImpl() {
  val scope = rememberCoroutineScope()
  val checking = cnChecking.value
  val downloading = cnDownloading.value
  val latest = cnLatest.value
  val err = cnError.value
  Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
    Text("SOFTWARE UPDATE", fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, fontSize = 11.sp, color = MaterialTheme.colors.secondary)
    Spacer(Modifier.height(10.dp))
    Text("Installed: v${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = MaterialTheme.colors.onBackground)
    if (latest != null) {
      Spacer(Modifier.height(4.dp))
      Text("Available: v${latest.versionName}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.primary)
    }
    if (err != null) {
      Spacer(Modifier.height(4.dp))
      Text(err, fontSize = 12.sp, color = MaterialTheme.colors.secondary)
    }
    Spacer(Modifier.height(12.dp))
    val label = when {
      downloading in 0..100 -> "DOWNLOADING $downloading%"
      checking -> "CHECKING…"
      latest != null -> "DOWNLOAD & INSTALL v${latest.versionName}"
      else -> "CHECK FOR UPDATES"
    }
    val enabled = !checking && downloading < 0
    Box(
      Modifier
        .clip(RoundedCornerShape(10.dp))
        .border(1.dp, MaterialTheme.colors.primary.copy(alpha = if (enabled) 0.5f else 0.2f), RoundedCornerShape(10.dp))
        .then(if (enabled) Modifier.clickable {
          if (latest != null) cnInstall(scope, latest) else cnCheckForUpdate(scope, manual = true)
        } else Modifier)
        .padding(horizontal = 18.dp, vertical = 11.dp)
    ) {
      Text(label, fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp, fontSize = 11.sp, color = MaterialTheme.colors.primary.copy(alpha = if (enabled) 1f else 0.4f))
    }
  }
}

@Composable
private fun CyberNoirUpdateBannerImpl() {
  val scope = rememberCoroutineScope()
  // Auto-check once per launch, throttled to 6h, when the Messages screen first shows.
  LaunchedEffect(Unit) {
    val last = ChatController.appPrefs.cyberNoirLastUpdateCheck.get()?.toLongOrNull() ?: 0L
    if (System.currentTimeMillis() - last > 6 * 60 * 60 * 1000L) cnCheckForUpdate(scope, manual = false)
  }
  val latest = cnLatest.value ?: return
  val dismissed = ChatController.appPrefs.cyberNoirUpdateDismissed.get()
  if (dismissed == latest.versionName) return
  val downloading = cnDownloading.value
  Row(
    Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colors.surface)
      .clickable { if (downloading < 0) cnInstall(scope, latest) }
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(Modifier.weight(1f)) {
      Text(
        if (downloading in 0..100) "Downloading update  ·  $downloading%" else "Update available  ·  v${latest.versionName}",
        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.primary
      )
      Text("Tap to download and install", fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, letterSpacing = 0.4.sp, color = MaterialTheme.colors.secondary)
    }
    Text(
      "DISMISS",
      fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp, color = MaterialTheme.colors.secondary,
      modifier = Modifier.clickable { ChatController.appPrefs.cyberNoirUpdateDismissed.set(latest.versionName) }.padding(start = 12.dp)
    )
  }
}
