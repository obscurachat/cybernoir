package chat.simplex.common

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chat.simplex.common.model.*
import chat.simplex.common.model.ChatController.appPrefs
import chat.simplex.common.platform.*
import chat.simplex.common.ui.theme.*
import chat.simplex.common.views.ProfileNameField
import chat.simplex.common.views.createProfileOnboarding
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.migration.MigrateToDeviceView
import chat.simplex.common.views.migration.MigrationToState
import chat.simplex.common.views.mkValidName
import chat.simplex.common.views.onboarding.*
import chat.simplex.common.views.randomCyberNoirName
import chat.simplex.common.views.usersettings.LAMode
import chat.simplex.common.views.usersettings.changeNotificationsMode
import chat.simplex.common.views.usersettings.networkAndServers.ConditionsLinkButton
import chat.simplex.common.views.usersettings.networkAndServers.SimpleConditionsView
import chat.simplex.res.*
import dev.icerock.moko.resources.compose.painterResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URI

/*
 * Cyber Noir setup: Welcome, then three steps (Name, PIN, Picture), then straight to Contacts.
 * Which step is shown follows from what is already stored, so closing the app halfway continues at the same place.
 */

@Composable
fun CyberNoirWelcomeView(chatModel: ChatModel) {
  Column(
    Modifier.fillMaxSize().background(MaterialTheme.colors.background).systemBarsPadding().padding(horizontal = 28.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Spacer(Modifier.weight(1f))
    Box(Modifier.widthIn(max = 230.dp)) { SimpleXLogo() }
    Spacer(Modifier.height(22.dp))
    Text(
      "End-to-end encrypted messages, voice and video calls.",
      fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center, color = MaterialTheme.colors.onBackground
    )
    Spacer(Modifier.weight(1.4f))
    Text("No phone number, no email, no personal information.", fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, color = MaterialTheme.colors.secondary)
    Spacer(Modifier.height(14.dp))
    CnButton("Create new account") {
      appPrefs.onboardingStage.set(if (chatModel.currentUser.value == null) OnboardingStage.Step2_CreateProfile else OnboardingStage.Step3_ChooseServerOperators)
    }
    Spacer(Modifier.height(26.dp))
    Text("Already have an account?", fontSize = 14.sp, color = MaterialTheme.colors.secondary)
    Spacer(Modifier.height(10.dp))
    CnButton("Move it from my other phone", filled = false) {
      if (chatModel.migrationState.value == null) chatModel.migrationState.value = MigrationToState.PasteOrScanLink
      ModalManager.fullscreen.showCustomModal(animated = false) { close -> MigrateToDeviceView(close) }
    }
    Spacer(Modifier.height(36.dp))
  }
}

@Composable
fun CyberNoirSetupView(chatModel: ChatModel, naming: Boolean) {
  val performLA = remember { appPrefs.performLA.state }
  val panicSet = remember { appPrefs.selfDestruct.state }
  if (!naming) LaunchedEffect(Unit) { prepareChatBeforeFinishingOnboarding() }
  // key: each page starts with its own empty state
  when {
    naming -> CnNamePage(chatModel)
    !performLA.value -> key("pin") {
      CnPinPage(
        title = "Choose your PIN",
        text = "You enter this PIN every time you open Cyber Noir.",
        keychain = DatabaseUtils.ksAppPassword,
        other = DatabaseUtils.ksSelfDestructPassword
      ) {
        appPrefs.laNoticeShown.set(true)
        appPrefs.laMode.set(LAMode.PASSCODE)
        appPrefs.laLockDelay.set(30)
        appPrefs.performLA.set(true)
      }
    }
    !panicSet.value -> key("panic") {
      CnPinPage(
        title = "Choose a panic PIN",
        text = "A second, different PIN for emergencies. Entering it wipes everything and opens an empty profile.",
        keychain = DatabaseUtils.ksSelfDestructPassword,
        other = DatabaseUtils.ksAppPassword
      ) {
        appPrefs.selfDestruct.set(true)
        appPrefs.cyberNoirLockForced.set(true)
      }
    }
    else -> CnPicturePage(chatModel)
  }
}

@Composable
private fun CnNamePage(chatModel: ChatModel) {
  val name = rememberSaveable { mutableStateOf(randomCyberNoirName()) }
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }
  val clean = name.value.trim()
  val valid = clean.isNotEmpty() && mkValidName(clean) == clean
  BackHandler { appPrefs.onboardingStage.set(OnboardingStage.Step1_SimpleXInfo) }
  LaunchedEffect(Unit) { setLastVersionDefault(chatModel) }
  CnSetupPage(step = 1, back = { appPrefs.onboardingStage.set(OnboardingStage.Step1_SimpleXInfo) }) {
    Spacer(Modifier.height(34.dp))
    CnTitle("Choose a name", "Your contacts see this name. We picked a random one, so nothing points to you. You can change it now or later.")
    Spacer(Modifier.height(30.dp))
    ProfileNameField(name, "Name", { it.trim() == mkValidName(it) })
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
      TextButton({ name.value = randomCyberNoirName() }) { Text("Another random name", color = MaterialTheme.colors.primary) }
    }
    Spacer(Modifier.weight(1f))
    CnButton("Next", enabled = valid && !busy) {
      busy = true
      createProfileOnboarding(chatModel, clean) {}
      scope.launch { delay(4000); busy = false } // if it failed, the button works again
    }
    Spacer(Modifier.height(28.dp))
  }
}

@Composable
private fun CnPinPage(title: String, text: String, keychain: DatabaseUtils.KeyStoreItem, other: DatabaseUtils.KeyStoreItem, done: () -> Unit) {
  var length by rememberSaveable { mutableStateOf(6) }
  var entered by remember { mutableStateOf("") }
  var first by remember { mutableStateOf<String?>(null) }
  var error by remember { mutableStateOf<String?>(null) }

  fun digit(d: String) {
    if (entered.length >= length) return
    error = null
    entered += d
    if (entered.length < length) return
    val pin = entered
    val chosen = first
    entered = ""
    when {
      chosen == null && pin == other.get() -> error = "Choose a different PIN than the first one."
      chosen == null -> first = pin
      chosen == pin -> { keychain.set(pin); done() }
      else -> { first = null; error = "The PINs were not the same. Try again." }
    }
  }

  BackHandler { if (first != null) { first = null; entered = "" } }
  CnSetupPage(step = 2, back = if (first == null) null else ({ first = null; entered = ""; error = null })) {
    Spacer(Modifier.height(26.dp))
    CnTitle(if (first == null) title else "Enter it once more", text)
    Spacer(Modifier.height(26.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
      repeat(length) { i ->
        val on = i < entered.length
        Box(
          Modifier.size(18.dp).clip(CircleShape)
            .background(if (on) MaterialTheme.colors.primary else Color.Transparent)
            .border(1.5.dp, if (on) MaterialTheme.colors.primary else MaterialTheme.colors.secondary, CircleShape)
        )
      }
    }
    Text(error ?: "", Modifier.padding(top = 14.dp).heightIn(min = 22.dp), fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colors.error)
    Spacer(Modifier.weight(1f))
    if (first == null) {
      TextButton({ length = if (length == 6) 4 else 6; entered = "" }) {
        Text(if (length == 6) "Use a 4-digit PIN" else "Use a 6-digit PIN (safer)", color = MaterialTheme.colors.primary)
      }
    }
    Spacer(Modifier.height(8.dp))
    CnKeypad(::digit) { entered = entered.dropLast(1) }
    Spacer(Modifier.height(20.dp))
  }
}

@Composable
private fun CnKeypad(digit: (String) -> Unit, delete: () -> Unit) {
  Column(
    Modifier.fillMaxWidth().widthIn(max = 420.dp).clip(RoundedCornerShape(20.dp)).background(sectionCardColor()).padding(vertical = 8.dp)
  ) {
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "<")).forEach { row ->
      Row(Modifier.fillMaxWidth()) {
        row.forEach { k ->
          Box(
            Modifier.weight(1f).height(64.dp).then(
              if (k.isEmpty()) Modifier else Modifier.clip(RoundedCornerShape(14.dp)).clickable { if (k == "<") delete() else digit(k) }
            ),
            contentAlignment = Alignment.Center
          ) {
            if (k == "<") Icon(painterResource(MR.images.ic_backspace), "Delete", tint = MaterialTheme.colors.onBackground)
            else Text(k, fontSize = 28.sp, color = MaterialTheme.colors.onBackground)
          }
        }
      }
    }
  }
}

@Composable
private fun CnPicturePage(chatModel: ChatModel) {
  val scope = rememberCoroutineScope()
  val sheet = rememberModalBottomSheetState(initialValue = ModalBottomSheetValue.Hidden)
  val chosenUri = rememberSaveable { mutableStateOf<URI?>(null) }
  val picture = rememberSaveable { mutableStateOf<String?>(null) }
  val selected = rememberSaveable { mutableStateOf(-1) }
  val pictures = remember { cyberNoirAvatars.map { it.draw(192) } }
  var busy by remember { mutableStateOf(false) }
  val user = chatModel.currentUser.value
  val operators = chatModel.conditions.value.serverOperators.filter { it.enabled }.map { it.operatorId }.toSet()
  val ready = user != null && chatModel.chatRunning.value == true && operators.isNotEmpty()

  fun finish() {
    if (busy || user == null) return
    busy = true
    withBGApi {
      try {
        val image = picture.value
        if (image != null) {
          val updated = chatModel.controller.apiUpdateProfile(user.remoteHostId, user.profile.toProfile().copy(image = image))
          if (updated != null) chatModel.updateCurrentUser(user.remoteHostId, updated.first)
        }
        changeNotificationsMode(NotificationsMode.default, chatModel)
        cyberNoirTab.value = CyberNoirTab.CONTACTS
        acceptConditionsAndFinish(operators)
      } finally {
        busy = false
      }
    }
  }

  BackHandler {}
  ModalBottomSheetLayout(
    scrimColor = Color.Black.copy(alpha = 0.4f),
    sheetContent = {
      GetImageBottomSheet(
        chosenUri,
        onImageChange = { picture.value = resizeImageToStrSize(cropToSquare(it), maxDataSize = 12500); selected.value = -1 },
        hideBottomSheet = { scope.launch { sheet.hide() } }
      )
    },
    sheetState = sheet,
    sheetShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
  ) {
    CnSetupPage(step = 3, back = null) {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        CnTitle("Choose a picture", "Optional. Your contacts see it.")
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          ProfileImage(96.dp, picture.value)
          Spacer(Modifier.width(18.dp))
          Column {
            CnSmallButton(MR.images.ic_photo_camera, "Camera or photos") { scope.launch { sheet.show() } }
            if (picture.value != null) {
              Spacer(Modifier.height(8.dp))
              CnSmallButton(MR.images.ic_close, "No picture") { picture.value = null; selected.value = -1 }
            }
          }
        }
        Spacer(Modifier.height(20.dp))
        pictures.chunked(4).forEachIndexed { r, row ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            row.forEachIndexed { c, bitmap ->
              val i = r * 4 + c
              Image(
                bitmap, "Picture ${i + 1}",
                Modifier.padding(vertical = 7.dp).size(66.dp).clip(CircleShape)
                  .border(if (selected.value == i) 3.dp else 0.dp, if (selected.value == i) MaterialTheme.colors.primary else Color.Transparent, CircleShape)
                  .clickable { selected.value = i; picture.value = resizeImageToStrSize(bitmap, maxDataSize = 12500) }
              )
            }
          }
        }
      }
      Spacer(Modifier.height(10.dp))
      Text("By continuing you agree to the", fontSize = 12.5.sp, color = MaterialTheme.colors.secondary)
      Text(
        "Privacy Policy and Conditions of Use",
        Modifier.clickable(remember { MutableInteractionSource() }, null) {
          ModalManager.fullscreen.showModal(endButtons = { ConditionsLinkButton() }) {
            SimpleConditionsView(rhId = null) { ModalManager.fullscreen.closeModal(); finish() }
          }
        }.padding(vertical = 5.dp),
        fontSize = 12.5.sp, textDecoration = TextDecoration.Underline, color = MaterialTheme.colors.primary
      )
      Spacer(Modifier.height(6.dp))
      CnButton(if (ready) "Finish" else "One moment...", enabled = ready && !busy) { finish() }
      Spacer(Modifier.height(24.dp))
    }
  }
}

// ---------- shared pieces

@Composable
private fun CnSetupPage(step: Int, back: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
  Column(
    Modifier.fillMaxSize().background(MaterialTheme.colors.background).systemBarsPadding().imePadding().padding(horizontal = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
      if (back != null) {
        IconButton(back, Modifier.offset(x = (-12).dp)) { Icon(painterResource(MR.images.ic_arrow_back_ios_new), "Back", tint = MaterialTheme.colors.onBackground) }
      }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
      listOf("Name", "PIN", "Picture").forEachIndexed { i, label ->
        if (i > 0) Box(Modifier.weight(1f).padding(top = 16.dp).height(2.dp).background(if (i < step) MaterialTheme.colors.primary else MaterialTheme.colors.secondary.copy(alpha = 0.35f)))
        CnStep(i + 1, label, step)
      }
    }
    content()
  }
}

@Composable
private fun CnStep(number: Int, label: String, current: Int) {
  val reached = number <= current
  Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
      Modifier.size(34.dp).clip(CircleShape).background(if (reached) MaterialTheme.colors.primary else MaterialTheme.colors.secondary.copy(alpha = 0.35f)),
      contentAlignment = Alignment.Center
    ) {
      if (number < current) Icon(painterResource(MR.images.ic_check_filled), "Done", Modifier.size(20.dp), tint = Color.White)
      else Text("$number", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
    Text(label, Modifier.padding(top = 7.dp), fontSize = 13.sp, color = if (reached) MaterialTheme.colors.onBackground else MaterialTheme.colors.secondary)
  }
}

@Composable
private fun CnTitle(title: String, text: String) {
  Text(title, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = MaterialTheme.colors.onBackground)
  Text(text, Modifier.padding(top = 10.dp), fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, color = MaterialTheme.colors.secondary)
}

@Composable
fun CnButton(text: String, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
  val shape = CircleShape
  Box(
    Modifier.fillMaxWidth().widthIn(max = 420.dp).height(56.dp).clip(shape)
      .background(if (!filled) Color.Transparent else if (enabled) MaterialTheme.colors.primary else MaterialTheme.colors.secondary.copy(alpha = 0.4f))
      .then(if (filled) Modifier else Modifier.border(1.dp, MaterialTheme.colors.secondary.copy(alpha = 0.6f), shape))
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (filled) Color.White else MaterialTheme.colors.onBackground)
  }
}

@Composable
private fun CnSmallButton(icon: dev.icerock.moko.resources.ImageResource, text: String, onClick: () -> Unit) {
  Row(
    Modifier.clip(RoundedCornerShape(14.dp)).background(sectionCardColor()).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colors.primary)
    Spacer(Modifier.width(10.dp))
    Text(text, fontSize = 14.sp, color = MaterialTheme.colors.onBackground)
  }
}
