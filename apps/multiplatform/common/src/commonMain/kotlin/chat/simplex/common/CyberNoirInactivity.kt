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
@Composable
fun CyberNoirVeilAutoStart() {
  LaunchedEffect(Unit) {
    if (veilAutoStarted) return@LaunchedEffect
    veilAutoStarted = true
    delay(2000)
    val proxy = chatModel.controller.getNetCfg().socksProxy
    if (proxy == null || !proxy.startsWith("127.0.0.1:9050")) return@LaunchedEffect
    fun offerProxyOff(title: String, text: String) {
      AlertManager.shared.showAlertDialog(
        title = title,
        text = text,
        confirmText = "Turn off Tor proxy",
        onConfirm = {
          withBGApi {
            val conf = chatModel.controller.getNetCfg().copy(socksProxy = null)
            chatModel.controller.apiSetNetworkConfig(conf)
            chatModel.controller.setNetCfg(conf)
          }
        }
      )
    }
    if (!platform.androidIsVeilInstalled()) {
      offerProxyOff("Cyber Noir Veil is not installed", "The Tor proxy is on, but Veil is not installed, so messages cannot connect. Install Veil, or turn the Tor proxy off.")
      return@LaunchedEffect
    }
    platform.androidStartVeil { }
    var up = false
    var tries = 0
    while (!up && tries < 10) {
      up = withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
          java.net.Socket().use { it.connect(java.net.InetSocketAddress("127.0.0.1", 9050), 500); true }
        } catch (e: Exception) { false }
      }
      if (!up) { tries++; delay(2500) }
    }
    if (!up) {
      offerProxyOff("Tor is not running", "Veil could not start Tor. Open Cyber Noir Veil and press Connect, or turn the Tor proxy off.")
    }
  }
}
