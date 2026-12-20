package chat.simplex.common

import androidx.compose.runtime.*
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
 * If the app is not opened/unlocked for N days (default 14) everything is wiped silently.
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

/** Runs the inactivity check when the app is opened and shows the one-time 14-day notice. */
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

private var veilAutoStarted = false

/**
 * When the SOCKS proxy points at the local Cyber Noir Veil (127.0.0.1:9050), start Veil once per app launch
 * so Tor is up without extra taps. Silent when Veil is missing or refuses.
 */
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
    "Veil installed: yes. Port 9050 before: no. Start result: " + (if (err.isNotEmpty()) "error $err" else "code $code") + ". Port 9050 after 30 s: no. (0 ok, 1 too old, 2 refused, 3 blocked, -1 no answer.) Open Cyber Noir Veil and press Connect."
  )
}

// SimpleX stores the default proxy as ":9050" (host omitted = localhost), optionally "user:pass@host:port".
private fun isLocalTorProxy(proxy: String): Boolean {
  val hp = proxy.substringAfterLast('@')
  val host = hp.substringBeforeLast(':', "").trim('[', ']', ' ')
  val port = hp.substringAfterLast(':', "")
  return port == "9050" && (host.isEmpty() || host == "localhost" || host == "127.0.0.1" || host == "::1")
}

@Composable
fun CyberNoirVeilAutoStart() {
  LaunchedEffect(Unit) {
    veilAutoStarted = true
    delay(2000)
    var lastTry = 0L
    var failures = 0
    var alerted = false
    fun offerProxyOff(title: String, text: String) {
      AlertManager.shared.showAlertDialog(
        title = title,
        text = text,
        confirmText = "Turn off Tor proxy",
        onConfirm = {
          if (appPrefs.cyberNoirTorLock.get()) {
            AlertManager.shared.showAlertMsg("Tor lock is on", "Unlock Tor first: tap the TOR label at the bottom of the screen.")
            return@showAlertDialog
          }
          withBGApi {
            val conf = chatModel.controller.getNetCfg().copy(socksProxy = null)
            chatModel.controller.apiSetNetworkConfig(conf)
            chatModel.controller.setNetCfg(conf)
          }
        }
      )
    }
    // Watches the Tor proxy setting continuously: whenever the proxy points at Veil's port
    // (127.0.0.1:9050) and nothing is listening, ask Veil to start Tor (retry every 30 s).
    while (true) {
      val proxy = chatModel.controller.getNetCfg().socksProxy
      if (proxy != null && isLocalTorProxy(proxy)) {
        val up = withContext(kotlinx.coroutines.Dispatchers.IO) {
          try {
            java.net.Socket().use { it.connect(java.net.InetSocketAddress("127.0.0.1", 9050), 500); true }
          } catch (e: Exception) { false }
        }
        if (up) {
          failures = 0
        } else if (System.currentTimeMillis() - lastTry > 30_000) {
          lastTry = System.currentTimeMillis()
          if (!platform.androidIsVeilInstalled()) {
            if (!alerted) {
              alerted = true
              offerProxyOff("Cyber Noir Veil is not installed", "The Tor proxy is on, but Veil is not installed, so messages cannot connect. Install Veil, or turn the Tor proxy off.")
            }
          } else {
            var code = -1
            platform.androidStartVeil { code = it }
            delay(2500)
            failures++
            if (code == 1 && !alerted) {
              alerted = true
              offerProxyOff("Veil cannot be started", "Veil is installed but has no remote-start support (code 1). Update Cyber Noir Veil to the newest version, or open it and press Connect.")
            } else if (code == 2 && !alerted) {
              alerted = true
              offerProxyOff("Veil refused to start", "Veil answered but refused the request (code 2). Update Veil to the newest version, or open it and press Connect.")
            } else if (code == 3 && !alerted) {
              alerted = true
              offerProxyOff("Could not open Veil", "Android did not let Cyber Noir open Veil (code 3). Open Cyber Noir Veil and press Connect.")
            } else if (failures >= 3 && !alerted) {
              alerted = true
              offerProxyOff("Tor is not running", "Veil was asked to start Tor but nothing is listening yet. Open Cyber Noir Veil and press Connect, or turn the Tor proxy off.")
            }
          }
        }
      } else {
        failures = 0
        alerted = false
      }
      delay(4000)
    }
  }
}
