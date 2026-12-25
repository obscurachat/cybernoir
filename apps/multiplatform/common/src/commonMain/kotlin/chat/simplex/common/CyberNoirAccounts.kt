package chat.simplex.common

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chat.simplex.common.model.*
import chat.simplex.common.platform.*
import chat.simplex.common.ui.theme.*
import chat.simplex.common.views.CreateProfile
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.newchat.NewChatOption
import chat.simplex.common.views.newchat.NewChatView
import chat.simplex.common.views.usersettings.cyberNoirDeleteAccount
import chat.simplex.res.*
import dev.icerock.moko.resources.ImageResource
import dev.icerock.moko.resources.compose.painterResource

/** Cyber Noir: "Switch account" pop-up. Hidden profiles are never listed here. */
val cyberNoirSwitcherOpen = mutableStateOf(false)

@Composable
fun CyberNoirAccountSwitcher() {
  val open = cyberNoirSwitcherOpen
  val close = { open.value = false }
  BackHandler(open.value) { close() }
  AnimatedVisibility(open.value, enter = fadeIn(), exit = fadeOut()) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(remember { MutableInteractionSource() }, null) { close() })
  }
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
    AnimatedVisibility(open.value, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
      Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(MaterialTheme.colors.background)
          .clickable(remember { MutableInteractionSource() }, null) {}
          .navigationBarsPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Box(Modifier.padding(top = 12.dp).size(width = 44.dp, height = 4.dp).clip(CircleShape).background(MaterialTheme.colors.secondary.copy(alpha = 0.5f)))
        Text("Switch account", Modifier.padding(vertical = 18.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
        Column(Modifier.weight(1f, fill = false).heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
          chatModel.users.filter { !it.user.hidden }.sortedByDescending { it.user.activeUser }.forEach { info ->
            val user = info.user
            CnAccountRow(
              leading = { ProfileImage(46.dp, user.image) },
              title = user.displayName,
              detail = if (user.activeUser) "In use now" else if (info.unreadCount > 0) "${info.unreadCount} unread" else null,
              trailing = if (user.activeUser) MR.images.ic_check_circle_filled else null,
              onDelete = { close(); cyberNoirDeleteAccount(chatModel, user) }
            ) {
              close()
              if (!user.activeUser) withBGApi { chatModel.controller.changeActiveUser(user.remoteHostId, user.userId, null) }
            }
            Spacer(Modifier.height(10.dp))
          }
        }
        CnAccountRow(
          leading = {
            Box(Modifier.size(46.dp).border(1.dp, MaterialTheme.colors.secondary, CircleShape), contentAlignment = Alignment.Center) {
              Icon(painterResource(MR.images.ic_add), null, tint = MaterialTheme.colors.onBackground)
            }
          },
          title = "Add another account", detail = null, trailing = MR.images.ic_chevron_right
        ) {
          close()
          ModalManager.start.showModalCloseable { closeModal -> CreateProfile(chatModel, closeModal) }
        }
        Spacer(Modifier.height(14.dp))
        CnButton("Close", filled = false) { close() }
        Spacer(Modifier.height(18.dp))
      }
    }
  }
}

@Composable
private fun CnAccountRow(leading: @Composable () -> Unit, title: String, detail: String?, trailing: ImageResource?, onDelete: (() -> Unit)? = null, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(sectionCardColor()).clickable(onClick = onClick).padding(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    leading()
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(title, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colors.onBackground)
      if (detail != null) Text(detail, fontSize = 13.sp, color = MaterialTheme.colors.secondary)
    }
    if (trailing != null) Icon(painterResource(trailing), null, tint = MaterialTheme.colors.primary)
    if (onDelete != null) IconButton(onClick = onDelete) { Icon(painterResource(MR.images.ic_delete), "Delete account $title", Modifier.size(22.dp), tint = MaterialTheme.colors.secondary) }
  }
}

/** Contacts, while the list is still empty: the three ways to add someone. */
@Composable
fun CyberNoirFirstContact(modifier: Modifier = Modifier) {
  fun open(option: NewChatOption, scan: Boolean) {
    ModalManager.start.showModalCloseable { close ->
      NewChatView(chatModel.currentRemoteHost.value, option, showQRCodeScanner = scan, close = close)
    }
  }
  Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    Spacer(Modifier.height(24.dp))
    Text("Add your first contact", fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
    Text(
      "There is no ID that others can search for. You connect with a private link or QR code.",
      Modifier.padding(top = 10.dp, start = 12.dp, end = 12.dp), fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, color = MaterialTheme.colors.secondary
    )
    Spacer(Modifier.height(30.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
      CnRoundAction(MR.images.ic_qr_code_scanner, "Scan QR code", false) { open(NewChatOption.CONNECT, true) }
      CnRoundAction(MR.images.ic_add_link, "Send invite link", true) { open(NewChatOption.INVITE, false) }
      CnRoundAction(MR.images.ic_content_paste, "Paste a link", false) { open(NewChatOption.CONNECT, false) }
    }
    Spacer(Modifier.height(24.dp))
  }
}

@Composable
private fun CnRoundAction(icon: ImageResource, label: String, main: Boolean, onClick: () -> Unit) {
  Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
      Modifier.size(if (main) 84.dp else 72.dp).clip(CircleShape).background(if (main) MaterialTheme.colors.primary else sectionCardColor()).clickable(onClick = onClick),
      contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), label, Modifier.size(30.dp), tint = if (main) Color.White else MaterialTheme.colors.onBackground) }
    Text(label, Modifier.padding(top = 10.dp), fontSize = 13.5.sp, textAlign = TextAlign.Center, color = MaterialTheme.colors.onBackground)
  }
}
