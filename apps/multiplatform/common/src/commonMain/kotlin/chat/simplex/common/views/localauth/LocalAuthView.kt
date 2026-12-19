package chat.simplex.common.views.localauth

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import chat.simplex.common.model.*
import chat.simplex.common.model.ChatModel.controller
import dev.icerock.moko.resources.compose.stringResource
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.helpers.DatabaseUtils.ksSelfDestructPassword
import chat.simplex.common.views.helpers.DatabaseUtils.ksAppPassword
import chat.simplex.common.views.onboarding.OnboardingStage
import chat.simplex.common.platform.*
import chat.simplex.common.views.database.*
import chat.simplex.res.*
import kotlinx.coroutines.delay

@Composable
fun LocalAuthView(m: ChatModel, authRequest: LocalAuthRequest) {
  val passcode = rememberSaveable { mutableStateOf("") }
  val allowToReact = rememberSaveable { mutableStateOf(true) }
  val prefs = m.controller.appPrefs
  // Cyber Noir: the Clock disguise replaces the passcode screen, but only for the unlock gate (not for in-app confirmations)
  val disguised = remember { prefs.cyberNoirDisguise.get() == "clock" && chat.simplex.common.AppLock.userAuthorized.value == false }
  if (!allowToReact.value) {
    BackHandler {
      // do nothing until submit action finishes to prevent concurrent removing of storage
    }
  }

  // Cyber Noir: growing delay after repeated wrong codes (the panic code is always checked first and never delayed)
  fun lockoutSecondsLeft(): Long = maxOf(0L, (prefs.cyberNoirLockoutUntilMs.get() - System.currentTimeMillis() + 999) / 1000)
  fun registerWrongCode() {
    val n = prefs.cyberNoirFailCount.get() + 1
    prefs.cyberNoirFailCount.set(n)
    if (n >= 5) {
      val waitSec = minOf(900L, 30L shl minOf(n - 5, 5))
      prefs.cyberNoirLockoutUntilMs.set(System.currentTimeMillis() + waitSec * 1000)
    }
  }

  fun attempt(code: String) {
    val sdPassword = ksSelfDestructPassword.get()
    if (sdPassword == code && authRequest.selfDestruct) {
      allowToReact.value = false
      deleteStorageAndRestart(m, sdPassword) { r ->
        authRequest.completed(r)
      }
      return
    }
    val left = lockoutSecondsLeft()
    if (left > 0) {
      if (!disguised) {
        AlertManager.shared.showAlertMsg(
          title = "Too many attempts",
          text = "Try again in $left seconds."
        )
      }
      return
    }
    if (code == authRequest.password) {
      prefs.cyberNoirFailCount.set(0)
      prefs.cyberNoirLockoutUntilMs.set(0L)
      if (authRequest.selfDestruct && sdPassword != null && controller.getChatCtrl() == -1L) {
        initChatControllerOnStart()
      }
      authRequest.completed(LAResult.Success)
    } else {
      registerWrongCode()
      // In the disguise a wrong code just behaves like a normal timer: no error, no alert
      if (!disguised) {
        authRequest.completed(LAResult.Error(generalGetString(MR.strings.incorrect_passcode)))
      }
    }
  }

  if (disguised) {
    ClockDisguiseView { code -> attempt(code) }
  } else {
    PasscodeView(passcode, authRequest.title ?: stringResource(MR.strings.la_enter_app_passcode), authRequest.reason, stringResource(MR.strings.submit_passcode), buttonsEnabled = allowToReact,
      submit = { attempt(passcode.value) },
      cancel = {
        authRequest.completed(LAResult.Error(generalGetString(MR.strings.authentication_cancelled)))
      })
  }
}

private fun deleteStorageAndRestart(m: ChatModel, password: String, completed: (LAResult) -> Unit) {
  withLongRunningApi {
    try {
      /** Waiting until [initChatController] finishes */
      while (m.ctrlInitInProgress.value) {
        delay(50)
      }
      if (m.chatRunning.value == true) {
        stopChatAsync(m)
      }
      val ctrl = m.controller.getChatCtrl()
      if (ctrl != null && ctrl != -1L) {
        /**
         * The following sequence can bring a user here:
         * the user opened the app, entered app passcode, went to background, returned back, entered self-destruct code.
         * In this case database should be closed to prevent possible situation when OS can deny database removal command
         * */
        chatCloseStore(ctrl)
      }
      deleteChatDatabaseFilesAndState()
      ksAppPassword.set(password)
      ksSelfDestructPassword.remove()
      ntfManager.cancelAllNotifications()
      val selfDestructPref = m.controller.appPrefs.selfDestruct
      val displayNamePref = m.controller.appPrefs.selfDestructDisplayName
      val displayName = displayNamePref.get()
      selfDestructPref.set(false)
      displayNamePref.set(null)
      reinitChatController()
      if (m.currentUser.value != null) {
        return@withLongRunningApi
      }
      var profile: Profile? = null
      if (!displayName.isNullOrEmpty()) {
        profile = Profile(displayName = displayName, fullName = "", shortDescr = null)
      }
      val createdUser = m.controller.apiCreateActiveUser(null, profile, pastTimestamp = true)
      m.currentUser.value = createdUser
      m.controller.appPrefs.onboardingStage.set(OnboardingStage.OnboardingComplete)
      if (createdUser != null) {
        m.controller.startChat(createdUser)
      }
      // Cyber Noir: real data is wiped — activate the decoy so the panic profile shows believable
      // random mock contacts + conversations instead of an obviously-empty account.
      m.controller.appPrefs.cyberNoirDecoySeed.set(kotlin.random.Random.nextLong().toString())
      m.controller.appPrefs.cyberNoirDecoyActive.set(true)
      m.controller.appPrefs.cyberNoirLockForced.set(true)
      ModalManager.closeAllModalsEverywhere()
      AlertManager.shared.hideAllAlerts()
      AlertManager.privacySensitive.hideAllAlerts()
      completed(LAResult.Success)
    } catch (e: Exception) {
      Log.e(TAG, "Unable to delete storage: ${e.stackTraceToString()}")
      completed(LAResult.Error(generalGetString(MR.strings.incorrect_passcode)))
    }
  }
}

suspend fun reinitChatController() {
  chatModel.chatDbChanged.value = true
  chatModel.chatDbStatus.value = null
  try {
    initChatController()
  } catch (e: Exception) {
    Log.d(TAG, "initializeChat ${e.stackTraceToString()}")
  }
  chatModel.chatDbChanged.value = false
}
