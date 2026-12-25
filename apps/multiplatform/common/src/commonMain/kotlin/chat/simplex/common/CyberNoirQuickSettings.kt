package chat.simplex.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chat.simplex.common.model.*
import chat.simplex.common.model.ChatController.appPrefs
import chat.simplex.common.platform.*
import chat.simplex.common.ui.theme.*
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.localauth.SetAppPasscodeView
import chat.simplex.common.views.usersettings.*
import SectionView
import chat.simplex.res.*
import dev.icerock.moko.resources.compose.painterResource

/** Cyber Noir: the parts of the Settings page that are ours. One page, grouped, a switch for everything that is on or off. */

@Composable
fun CyberNoirProfileCard(stopped: Boolean, edit: () -> Unit) {
  val user = chatModel.currentUser.value
  Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(20.dp)).background(sectionCardColor())) {
    Row(Modifier.fillMaxWidth().clickable(enabled = !stopped && user != null, onClick = edit).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
      ProfileImage(62.dp, user?.image)
      Spacer(Modifier.width(16.dp))
      Column(Modifier.weight(1f)) {
        Text(user?.displayName ?: "", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colors.onBackground)
        Text("Edit name and picture", Modifier.padding(top = 3.dp), fontSize = 14.sp, color = MaterialTheme.colors.secondary)
      }
      Icon(painterResource(MR.images.ic_chevron_right), null, tint = MaterialTheme.colors.secondary)
    }
    Divider(color = MaterialTheme.colors.secondary.copy(alpha = 0.2f))
    Row(Modifier.fillMaxWidth().clickable(enabled = !stopped) { cyberNoirSwitcherOpen.value = true }.padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(painterResource(MR.images.ic_arrows_left_right), null, Modifier.size(22.dp), tint = MaterialTheme.colors.primary)
      Spacer(Modifier.width(14.dp))
      Text("Switch or add account", Modifier.weight(1f), fontSize = 16.sp, color = MaterialTheme.colors.primary)
    }
  }
}

@Composable
fun CyberNoirQuickSection(stopped: Boolean) {
  val dnd = remember { appPrefs.cyberNoirDnd.state }
  val tor = remember { appPrefs.networkUseSocksProxy.state }
  SectionView {
    PreferenceToggleWithIcon("Do not disturb", painterResource(MR.images.ic_bedtime_moon), checked = dnd.value) { appPrefs.cyberNoirDnd.set(it) }
    PreferenceToggleWithIcon("Use Tor", painterResource(MR.images.ic_security), disabled = stopped, checked = tor.value) { cyberNoirToggleTor(it) }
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

/** Asks for the current PIN, then for the new one. Used for the normal PIN and for the panic PIN. */
private fun cyberNoirChangePin(panic: Boolean) {
  authenticate("Enter your current PIN", if (panic) "Change panic PIN" else "Change PIN", oneTime = true) { result ->
    when (result) {
      LAResult.Success -> ModalManager.fullscreen.showCustomModal { close ->
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colors.background.copy(1f), contentColor = LocalContentColor.current) {
          SetAppPasscodeView(
            passcodeKeychain = if (panic) DatabaseUtils.ksSelfDestructPassword else DatabaseUtils.ksAppPassword,
            prohibitedPasscodeKeychain = if (panic) DatabaseUtils.ksAppPassword else DatabaseUtils.ksSelfDestructPassword,
            title = if (panic) "New panic PIN" else "New PIN",
            reason = if (panic) "Entering it wipes everything and opens an empty profile." else null,
            submit = {
              if (panic) appPrefs.selfDestruct.set(true)
              AlertManager.shared.showAlertMsg(title = if (panic) "Panic PIN changed" else "PIN changed")
            },
            cancel = {},
            close = close
          )
        }
      }
      is LAResult.Error -> laFailedAlert()
      is LAResult.Failed -> {}
      is LAResult.Unavailable -> laFailedAlert()
    }
  }
}

@Composable
fun CyberNoirSecuritySection(openLockSettings: () -> Unit) {
  val performLA = remember { appPrefs.performLA.state }
  val laMode = remember { appPrefs.laMode.state }
  val panicSet = remember { appPrefs.selfDestruct.state }
  val disguise = remember { appPrefs.cyberNoirDisguise.state }
  val lockDelay = remember { appPrefs.laLockDelay.state }
  val inactDays = remember { appPrefs.cyberNoirInactivityDays.state }
  // After the panic PIN was used, nothing here may show that such a PIN exists.
  val decoy = remember { appPrefs.cyberNoirDecoyActive.state }
  val pin = performLA.value && laMode.value == LAMode.PASSCODE
  SectionView("Security") {
    if (pin) SettingsActionItem(painterResource(MR.images.ic_lock), "Change PIN", { cyberNoirChangePin(panic = false) })
    if (performLA.value) {
      val delays = remember { listOf(0 to "Immediately", 30 to "30 seconds", 60 to "1 minute", 600 to "10 minutes", 43200 to "12 hours", 86400 to "24 hours", 604800 to "7 days") }
      val shown = remember(lockDelay.value) { if (delays.any { it.first == lockDelay.value }) delays else listOf(lockDelay.value to "${lockDelay.value} seconds") + delays }
      ExposedDropDownSettingRow("Ask for PIN after", shown, lockDelay, icon = painterResource(MR.images.ic_timer), enabled = remember { mutableStateOf(true) }, onSelected = { appPrefs.laLockDelay.set(it) })
    }
    if (pin && !decoy.value) {
      SettingsActionItem(painterResource(MR.images.ic_warning), if (panicSet.value) "Change panic PIN" else "Set a panic PIN", { cyberNoirChangePin(panic = true) })
      PreferenceToggleWithIcon("Clock disguise", painterResource(MR.images.ic_schedule), checked = disguise.value == "clock") { cyberNoirSetDisguise(it) }
    }
    if (!decoy.value) {
      val inact = remember { listOf(7 to "7 days", 14 to "14 days", 30 to "30 days", 0 to "Off") }
      ExposedDropDownSettingRow("Wipe if not used for", inact, inactDays, icon = painterResource(MR.images.ic_delete_forever), enabled = remember { mutableStateOf(true) }, onSelected = { appPrefs.cyberNoirInactivityDays.set(it); Inactivity.touch() })
      SettingsActionItem(painterResource(MR.images.ic_settings), if (performLA.value) "More lock options" else "Turn on app lock", openLockSettings)
    }
  }
}

@Composable
fun CyberNoirPrivacySection(stopped: Boolean, openPermissions: () -> Unit, openMore: () -> Unit) {
  val screenGuard = remember { appPrefs.privacyProtectScreen.state }
  val ttl = remember { mutableStateOf<ChatItemTTL>(ChatItemTTL.None) }
  LaunchedEffect(chatModel.currentUser.value?.userId) {
    val u = chatModel.currentUser.value ?: return@LaunchedEffect
    try { ttl.value = chatModel.controller.getChatItemTTL(u.remoteHostId) } catch (e: Exception) { }
  }
  SectionView("Privacy") {
    PreferenceToggleWithIcon("Block screenshots", painterResource(MR.images.ic_visibility_off), checked = screenGuard.value) { appPrefs.privacyProtectScreen.set(it) }
    val values = remember { listOf<Pair<ChatItemTTL, String>>(ChatItemTTL.Day to "1 day", ChatItemTTL.Week to "1 week", ChatItemTTL.Month to "1 month", ChatItemTTL.None to "Never") }
    ExposedDropDownSettingRow(
      "Auto-delete messages",
      values, ttl, icon = painterResource(MR.images.ic_history), enabled = rememberUpdatedState(!stopped),
      onSelected = { v ->
        val u = chatModel.currentUser.value ?: return@ExposedDropDownSettingRow
        ttl.value = v
        withBGApi { chatModel.controller.setChatItemTTL(u.remoteHostId, v); chatModel.chatItemTTL.value = v }
      }
    )
    SettingsActionItem(painterResource(MR.images.ic_toggle_on), "What contacts can do", openPermissions, disabled = stopped)
    SettingsActionItem(painterResource(MR.images.ic_more_horiz), "More privacy options", openMore, disabled = stopped)
    SettingsActionItem(
      painterResource(MR.images.ic_delete),
      "Delete all messages",
      {
        AlertManager.shared.showAlertDialog(
          title = "Delete all messages?",
          text = "Deletes the message history of every chat on this device. Your contacts stay. This cannot be undone.",
          confirmText = "Delete",
          destructive = true,
          onConfirm = { chatModel.chats.value.toList().forEach { chatModel.controller.clearChat(it) } }
        )
      },
      textColor = MaterialTheme.colors.error,
      iconColor = MaterialTheme.colors.error,
      disabled = stopped
    )
  }
}
