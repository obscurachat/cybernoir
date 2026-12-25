package chat.simplex.common

import SectionItemView
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import chat.simplex.common.model.*
import chat.simplex.common.model.ChatController.appPrefs
import chat.simplex.common.platform.*
import chat.simplex.common.views.database.*
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.localauth.reinitChatController
import chat.simplex.common.views.onboarding.OnboardingStage
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Cyber Noir inactivity self-destruct.
 * If the app is not opened/unlocked for N days (default 7) everything is wiped silently.
 * Wrong unlock codes do not count as activity. Wall clock is used; a clock that moved backwards restarts the window.
 */
object Inactivity {
  private const val DAY_MS = 24L * 60 * 60 * 1000

  fun touch() {
    appPrefs.cyberNoirLastActiveMs.set(System.currentTimeMillis())
  }

  fun isDue(): Boolean {
    val days = appPrefs.cyberNoirInactivityDays.get()
    if (days <= 0) return false
    val last = appPrefs.cyberNoirLastActiveMs.get()
    val now = System.currentTimeMillis()
    if (last <= 0L || now < last) {
      touch()
      return false
    }
    return now - last > days * DAY_MS
  }

  /** Wipes when due. [inBackground] = called from the worker (no UI): the process is ended afterwards. */
  suspend fun wipeIfDue(inBackground: Boolean = false): Boolean {
    if (!isDue()) return false
    wipe(inBackground)
    return true
  }

  private suspend fun wipe(inBackground: Boolean) {
    val m = ChatModel
    try {
      while (m.ctrlInitInProgress.value) delay(50)
      if (m.chatRunning.value == true) stopChatAsync(m)
      val ctrl = m.controller.getChatCtrl()
      if (ctrl != null && ctrl != -1L) chatCloseStore(ctrl)
      deleteChatDatabaseFilesAndState()
      DatabaseUtils.ksAppPassword.remove()
      DatabaseUtils.ksSelfDestructPassword.remove()
      ntfManager.cancelAllNotifications()
      with(appPrefs) {
        performLA.set(false)
        selfDestruct.set(false)
        selfDestructDisplayName.set(null)
        cyberNoirDecoyActive.set(false)
        cyberNoirLockForced.set(false)
        cyberNoirDefaultsApplied.set(false)
        cyberNoirDisguise.set(null)
        cyberNoirInactivityNoticeShown.set(false)
        cyberNoirFailCount.set(0)
        cyberNoirLockoutUntilMs.set(0L)
        onboardingStage.set(OnboardingStage.Step1_SimpleXInfo)
      }
      platform.androidSetDisguise(false)
      m.showAuthScreen.value = false
      touch()
      if (inBackground) {
        platform.androidServiceSafeStop()
        platform.androidExitProcess()
      } else {
        reinitChatController()
        ModalManager.closeAllModalsEverywhere()
        AlertManager.shared.hideAllAlerts()
      }
    } catch (e: Exception) {
      Log.e(TAG, "Inactivity wipe failed: ${e.stackTraceToString()}")
    }
  }
}

/** Runs the inactivity check when the app is opened and shows the one-time 7-day notice. */
@Composable
fun CyberNoirInactivityGuard() {
  LaunchedEffect(Unit) {
    if (Inactivity.wipeIfDue()) return@LaunchedEffect
    if (!appPrefs.performLA.get()) Inactivity.touch()
  }
  val userId = chatModel.currentUser.value?.userId
  LaunchedEffect(userId) {
    if (userId == null) return@LaunchedEffect
    if (appPrefs.cyberNoirInactivityNoticeShown.get()) return@LaunchedEffect
    if (appPrefs.onboardingStage.get() != OnboardingStage.OnboardingComplete) return@LaunchedEffect
    appPrefs.cyberNoirInactivityNoticeShown.set(true)
    val days = appPrefs.cyberNoirInactivityDays.get()
    if (days > 0) {
      AlertManager.shared.showAlertMsg(
        title = "Inactivity self-destruct is on",
        text = "If you do not open Cyber Noir for $days days, all data on this device is wiped automatically. You can change this in Settings > App Lock."
      )
    }
  }
}

/** True once the person was asked about Tor in this app launch, so the question never comes back by itself. */
private var torAsked = false

/** Asks Veil to start Tor and returns the result code (0 ok, 1 no remote-start support, 2 refused, 3 launch error, -1 no answer). Call on the main thread. */
suspend fun cyberNoirStartVeil(): Int {
  var code = -1
  platform.androidStartVeil { code = it }
  var t = 0
  while (code == -1 && t < 20) { delay(250); t++ }
  return code
}

suspend fun cyberNoirTorPortUp(): Boolean = withContext(kotlinx.coroutines.Dispatchers.IO) {
  try {
    java.net.Socket().use { it.connect(java.net.InetSocketAddress("127.0.0.1", 9050), 500); true }
  } catch (e: Exception) { false }
}

/** Used right after the Tor proxy is switched on: starts Veil and always reports what happened (diagnostic). */
suspend fun cyberNoirVeilKickAndReport() {
  torAsked = true
  val installed = try { platform.androidIsVeilInstalled() } catch (e: Throwable) { false }
  if (!installed) {
    AlertManager.shared.showAlertMsg("Cyber Noir Veil is not installed", "The Tor proxy is on, but Veil is not installed. Install Veil, or turn the Tor proxy off.")
    return
  }
  val before = cyberNoirTorPortUp()
  var code = -2
  var err = ""
  if (!before) {
    try {
      code = withContext(kotlinx.coroutines.Dispatchers.Main) { cyberNoirStartVeil() }
    } catch (e: Throwable) { err = e.toString().take(120) }
    var t = 0
    while (t < 12 && !cyberNoirTorPortUp()) { delay(2500); t++ }
  }
  val after = cyberNoirTorPortUp()
  if (before || after) {
    if (before) AlertManager.shared.showAlertMsg("Tor check", "Something is already listening on port 9050 (Tor is running).")
    return
  }
  AlertManager.shared.showAlertMsg(
    "Veil did not start Tor",
    "Open Cyber Noir Veil once, answer its questions and press Connect. Then come back here. (" + (if (err.isNotEmpty()) "error $err" else "code $code") + ")"
  )
}

// SimpleX stores the default proxy as ":9050" (host omitted = localhost), optionally "user:pass@host:port".
private fun isLocalTorProxy(proxy: String): Boolean {
  val hp = proxy.substringAfterLast('@')
  val host = hp.substringBeforeLast(':', "").trim('[', ']', ' ')
  val port = hp.substringAfterLast(':', "")
  return port == "9050" && (host.isEmpty() || host == "localhost" || host == "127.0.0.1" || host == "::1")
}

private fun cyberNoirTurnTorOff() {
  if (appPrefs.cyberNoirTorLock.get()) {
    AlertManager.shared.showAlertMsg("Tor lock is on", "Unlock Tor first: tap the TOR label at the bottom of the screen.")
    return
  }
  withBGApi {
    val conf = chatModel.controller.getNetCfg().copy(socksProxy = null)
    chatModel.controller.apiSetNetworkConfig(conf)
    chatModel.controller.setNetCfg(conf)
  }
}

/** The one question about Tor. Veil only opens when the person taps the button. */
internal fun cyberNoirAskTor() {
  torAsked = true
  val installed = try { platform.androidIsVeilInstalled() } catch (e: Throwable) { false }
  AlertManager.shared.showAlertDialogButtonsColumn(
    title = "Tor is on but not connected",
    text = if (installed) "Messages wait until Tor is connected. Open Cyber Noir Veil to connect, or turn Tor off to connect directly. Without Tor, message servers can see your IP address."
      else "Messages wait until Tor is connected, but Cyber Noir Veil is not installed. Install Veil, or turn Tor off to connect directly. Without Tor, message servers can see your IP address.",
    buttons = {
      Column {
        if (installed) SectionItemView({
          AlertManager.shared.hideAlert()
          withBGApi { cyberNoirVeilKickAndReport() }
        }) { Text("Open Veil", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colors.primary) }
        SectionItemView({
          AlertManager.shared.hideAlert()
          cyberNoirTurnTorOff()
        }) { Text("Turn Tor off", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colors.primary) }
        SectionItemView({ AlertManager.shared.hideAlert() }) { Text("Later", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colors.secondary) }
      }
    }
  )
}

/**
 * Tor is on but nothing answers on Veil's port: ask once per app launch. Never opens Veil by itself:
 * the old version did that every 30 seconds, which threw people out of the app when Veil was not set up yet.
 */
@Composable
fun CyberNoirVeilAutoStart() {
  LaunchedEffect(Unit) {
    var misses = 0
    while (!torAsked) {
      delay(4000)
      val proxy = chatModel.controller.getNetCfg().socksProxy
      val ready = AppLock.userAuthorized.value == true && chatModel.chatRunning.value == true
      if (!ready || proxy == null || !isLocalTorProxy(proxy) || cyberNoirTorPortUp()) misses = 0
      else if (++misses >= 3 && !torAsked) cyberNoirAskTor()
    }
  }
}
