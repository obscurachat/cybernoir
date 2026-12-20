package chat.simplex.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chat.simplex.common.model.*
import chat.simplex.common.model.ChatController.appPrefs
import chat.simplex.common.platform.*
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.usersettings.cyberNoirToggleTor
import kotlinx.coroutines.delay

/**
 * Thin status strip above the bottom bar: shows whether Tor is off, starting or on, and explains
 * the privacy benefit on tap. "Lock Tor on" stops the Tor proxy from being switched off by accident.
 */
@Composable
fun CyberNoirTorBadge() {
  val proxyOn = remember { appPrefs.networkUseSocksProxy.state }
  val lock = remember { appPrefs.cyberNoirTorLock.state }
  var portUp by remember { mutableStateOf(false) }
  LaunchedEffect(proxyOn.value) {
    while (true) {
      portUp = proxyOn.value && cyberNoirTorPortUp()
      delay(5000)
    }
  }
  val label: String
  val color: Color
  when {
    !proxyOn.value -> { label = "TOR OFF"; color = Color(0xFF8A9199) }
    portUp -> { label = "TOR ON"; color = Color(0xFF3DDBC4) }
    else -> { label = "TOR STARTING"; color = Color(0xFFE0A030) }
  }
  Row(
    Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colors.surface)
      .clickable { showTorInfo(proxyOn.value, portUp, lock.value) }
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      "\u25CF $label" + (if (lock.value) " \u00B7 LOCKED" else "") + "  \u00B7  tap for info",
      fontSize = 9.sp, letterSpacing = 1.5.sp, fontFamily = FontFamily.Monospace, color = color
    )
  }
}

private fun showTorInfo(proxyOn: Boolean, portUp: Boolean, locked: Boolean) {
  when {
    proxyOn && portUp -> AlertManager.shared.showAlertDialog(
      title = "Tor is on: more privacy",
      text = "Your real IP address is hidden from the message servers, they only see a Tor exit. Your internet provider can see that you use Tor, but not who you talk to. Voice and video calls are not sent through Tor." +
        (if (locked) "\n\nTor lock is on: the Tor proxy cannot be switched off until you unlock it." else "\n\nLock Tor on to stop it from being switched off by accident."),
      confirmText = if (locked) "Unlock Tor" else "Lock Tor on",
      onConfirm = { appPrefs.cyberNoirTorLock.set(!locked) }
    )
    proxyOn -> AlertManager.shared.showAlertDialog(
      title = "Tor is starting",
      text = "The Tor proxy is on but Tor is not connected yet, so messages wait until it is. Cyber Noir Veil runs Tor. Tap Start to open Veil and connect.",
      confirmText = "Start Tor",
      onConfirm = { withBGApi { cyberNoirVeilKickAndReport() } }
    )
    else -> AlertManager.shared.showAlertDialog(
      title = "Tor is off",
      text = "Message servers can see your IP address. Turn Tor on for more privacy: your IP address is hidden from the servers. This needs Cyber Noir Veil.",
      confirmText = "Turn on Tor",
      onConfirm = { cyberNoirToggleTor(true) }
    )
  }
}

/** New profiles only: delete chat messages after one week by default (existing chats keep their setting). */
@Composable
fun CyberNoirDefaultTtl() {
  val userId = chatModel.currentUser.value?.userId
  LaunchedEffect(userId) {
    if (appPrefs.cyberNoirTtlApplied.get()) return@LaunchedEffect
    val user = chatModel.currentUser.value ?: return@LaunchedEffect
    if (chatModel.chatRunning.value != true) return@LaunchedEffect
    appPrefs.cyberNoirTtlApplied.set(true)
    if (chatModel.chats.value.isNotEmpty()) return@LaunchedEffect // existing chats: do not change
    try {
      if (chatModel.controller.getChatItemTTL(user.remoteHostId) is ChatItemTTL.None) {
        chatModel.controller.setChatItemTTL(user.remoteHostId, ChatItemTTL.Week)
        chatModel.chatItemTTL.value = ChatItemTTL.Week
      }
    } catch (e: Exception) { }
  }
}
