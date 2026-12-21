package chat.simplex.common

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import chat.simplex.common.model.*
import chat.simplex.common.model.ChatController.appPrefs
import chat.simplex.common.platform.*
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.usersettings.SettingsActionItem
import chat.simplex.common.views.usersettings.LAMode
import SectionTextFooter
import SectionView
import chat.simplex.res.*
import dev.icerock.moko.resources.compose.painterResource

/** Top-level Settings shortcuts (Cyber Noir): the things people look for most, no digging through sub-menus. */

@Composable
fun CyberNoirQuickSection(stopped: Boolean) {
  val dnd = remember { appPrefs.cyberNoirDnd.state }
  SectionView("QUICK") {
    SettingsActionItem(
      painterResource(MR.images.ic_bolt_off),
      "DO NOT DISTURB  \u00B7  " + (if (dnd.value) "ON" else "OFF"),
      { appPrefs.cyberNoirDnd.set(!dnd.value) },
      textColor = if (dnd.value) MaterialTheme.colors.primary else Color.Unspecified
    )
    SectionTextFooter(if (dnd.value) "No message notifications are shown. Messages still arrive." else "Turn on to silence all message notifications.")
  }
}

fun cyberNoirSetDisguise(on: Boolean) {
  appPrefs.cyberNoirDisguise.set(if (on) "clock" else null)
  platform.androidSetDisguise(on)
  if (on) {
    AlertManager.shared.showAlertMsg(
      title = "Clock disguise on",
      text = "The app now appears as a Clock app. The home screen icon and name change within a few seconds. To unlock, open the Timer tab, type your passcode digits and press Start. A wrong code simply starts a normal countdown."
    )
  }
}

@Composable
fun CyberNoirSecurityExtras() {
  val disguise = remember { appPrefs.cyberNoirDisguise.state }
  val lockDelay = remember { appPrefs.laLockDelay.state }
  val inactDays = remember { appPrefs.cyberNoirInactivityDays.state }
  SettingsActionItem(
    painterResource(MR.images.ic_lock),
    "CLOCK DISGUISE  \u00B7  " + (if (disguise.value == "clock") "ON" else "OFF"),
    {
      val hasPasscode = appPrefs.performLA.get() && appPrefs.laMode.get() == LAMode.PASSCODE
      if (disguise.value == "clock") cyberNoirSetDisguise(false)
      else if (hasPasscode) cyberNoirSetDisguise(true)
      else AlertManager.shared.showAlertMsg("Set a passcode first", "The Clock disguise unlocks with your passcode. Go to Your privacy > App lock, choose Passcode and set one, then come back here.")
    },
    textColor = if (disguise.value == "clock") MaterialTheme.colors.primary else Color.Unspecified
  )
  val delays = remember { listOf(0 to "Immediately", 30 to "30 seconds", 60 to "1 minute", 600 to "10 minutes", 43200 to "12 hours", 86400 to "24 hours", 604800 to "7 days") }
  val shown = remember(lockDelay.value) { if (delays.any { it.first == lockDelay.value }) delays else listOf(lockDelay.value to "${lockDelay.value} seconds") + delays }
  ExposedDropDownSettingRow("Ask passcode after", shown, lockDelay, icon = null, enabled = remember { mutableStateOf(true) }, onSelected = { appPrefs.laLockDelay.set(it) })
  val inact = remember { listOf(7 to "7 days (default)", 14 to "14 days", 30 to "30 days", 0 to "Off") }
  ExposedDropDownSettingRow("Self-destruct after no use", inact, inactDays, icon = null, enabled = remember { mutableStateOf(true) }, onSelected = { appPrefs.cyberNoirInactivityDays.set(it); Inactivity.touch() })
}

@Composable
fun CyberNoirPrivacySection(stopped: Boolean) {
  val ttl = remember { mutableStateOf<ChatItemTTL>(ChatItemTTL.None) }
  LaunchedEffect(chatModel.currentUser.value?.userId) {
    val u = chatModel.currentUser.value ?: return@LaunchedEffect
    try { ttl.value = chatModel.controller.getChatItemTTL(u.remoteHostId) } catch (e: Exception) { }
  }
  SectionView("PRIVACY") {
    val values = remember { listOf<Pair<ChatItemTTL, String>>(ChatItemTTL.Day to "1 day", ChatItemTTL.Week to "1 week", ChatItemTTL.Month to "1 month", ChatItemTTL.None to "Never") }
    ExposedDropDownSettingRow(
      "Auto-delete messages",
      values, ttl, icon = null, enabled = remember { mutableStateOf(!stopped) },
      onSelected = { v ->
        val u = chatModel.currentUser.value ?: return@ExposedDropDownSettingRow
        ttl.value = v
        withBGApi { chatModel.controller.setChatItemTTL(u.remoteHostId, v); chatModel.chatItemTTL.value = v }
      }
    )
    SettingsActionItem(
      painterResource(MR.images.ic_delete),
      "PURGE ALL MESSAGES",
      {
        AlertManager.shared.showAlertDialog(
          title = "Purge all messages?",
          text = "Deletes the message history of every chat on this device. Your contacts stay. This cannot be undone.",
          confirmText = "Purge",
          destructive = true,
          onConfirm = { chatModel.chats.value.toList().forEach { chatModel.controller.clearChat(it) } }
        )
      },
      textColor = MaterialTheme.colors.error,
      disabled = stopped
    )
  }
}
