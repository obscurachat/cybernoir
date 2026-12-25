package chat.simplex.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import dev.icerock.moko.resources.ImageResource
import chat.simplex.common.views.contacts.ContactListNavLinkView
import chat.simplex.common.views.chatlist.showNewChatSheet
import chat.simplex.common.views.localauth.SetAppPasscodeView
import chat.simplex.common.views.usersettings.SetDeliveryReceiptsView
import chat.simplex.common.model.*
import chat.simplex.common.model.ChatController.appPrefs
import chat.simplex.common.platform.*
import chat.simplex.common.ui.theme.*
import chat.simplex.common.views.CreateFirstProfile
import chat.simplex.common.views.helpers.SimpleButton
import chat.simplex.common.views.SplashView
import chat.simplex.common.views.call.*
import chat.simplex.common.views.chat.ChatView
import chat.simplex.common.views.chatlist.*
import chat.simplex.common.views.database.DatabaseErrorView
import chat.simplex.common.views.helpers.*
import chat.simplex.common.views.helpers.ModalManager.Companion.fromEndToStartTransition
import chat.simplex.common.views.helpers.ModalManager.Companion.fromStartToEndTransition
import chat.simplex.common.views.localauth.VerticalDivider
import chat.simplex.common.views.newchat.*
import chat.simplex.common.views.onboarding.*
import chat.simplex.common.views.usersettings.*
import chat.simplex.res.*
import dev.icerock.moko.resources.compose.painterResource
import dev.icerock.moko.resources.compose.stringResource
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

// Spec: spec/client/navigation.md#AppScreen
@Composable
fun AppScreen() {
  AppBarHandler.appBarMaxHeightPx = with(LocalDensity.current) { AppBarHeight.roundToPx() }
  SimpleXTheme {
    Surface(color = MaterialTheme.colors.background, contentColor = LocalContentColor.current) {
      // This padding applies to landscape view only taking care of navigation bar and holes in screen in status bar area
      // (because nav bar and holes located on vertical sides of screen in landscape view)
      val direction = LocalLayoutDirection.current
      val safePadding = WindowInsets.safeDrawing.asPaddingValues()
      val cutout = WindowInsets.displayCutout.asPaddingValues()
      val cutoutStart = cutout.calculateStartPadding(direction)
      val cutoutEnd = cutout.calculateEndPadding(direction)
      val cutoutMax = maxOf(cutoutStart, cutoutEnd)
      val paddingStartUntouched = safePadding.calculateStartPadding(direction)
      val paddingStart = paddingStartUntouched - cutoutStart
      val paddingEndUntouched = safePadding.calculateEndPadding(direction)
      val paddingEnd = paddingEndUntouched - cutoutEnd
      // Such a strange layout is needed because the main content should be covered by solid color in order to hide overflow
      // of some elements that may have negative offset (so, can't use Row {}).
      // To check: go to developer settings of Android, choose Display cutout -> Punch hole, and rotate the phone to landscape, open any chat
      Box {
        val fullscreenGallery = remember { chatModel.fullscreenGalleryVisible }
        Box(Modifier.padding(start = paddingStart + cutoutMax, end = paddingEnd + cutoutMax).consumeWindowInsets(PaddingValues(start = paddingStartUntouched, end = paddingEndUntouched))) {
          Box(Modifier.drawBehind {
            if (fullscreenGallery.value) {
              drawRect(Color.Black,  topLeft = Offset(-(paddingStart + cutoutMax).toPx(), 0f), Size(size.width + (paddingStart + cutoutMax).toPx() + (paddingEnd + cutoutMax).toPx(), size.height))
            }
          }) {
            MainScreen()
          }
        }
      }
    }
  }
}

// Spec: spec/client/navigation.md#MainScreen
@Composable
fun MainScreen() {
  val chatModel = ChatModel
  var showChatDatabaseError by rememberSaveable {
    mutableStateOf(chatModel.chatDbStatus.value != DBMigrationResult.OK && chatModel.chatDbStatus.value != null)
  }
  LaunchedEffect(chatModel.chatDbStatus.value) {
    showChatDatabaseError = chatModel.chatDbStatus.value != DBMigrationResult.OK && chatModel.chatDbStatus.value != null
  }
  var showAdvertiseLAAlert by remember { mutableStateOf(false) }
  LaunchedEffect(showAdvertiseLAAlert, chatModel.chatRunning.value != null) {
    if (
      !chatModel.controller.appPrefs.laNoticeShown.get()
      && !appPrefs.performLA.get()
      && showAdvertiseLAAlert
      && chatModel.controller.appPrefs.onboardingStage.get() == OnboardingStage.OnboardingComplete
      && chatModel.chats.size > 3
      && chatModel.activeCallInvitation.value == null
      && !AlertManager.shared.hasAlertsShown()
    ) {
      AppLock.showLANotice(ChatModel.controller.appPrefs.laNoticeShown) }
  }
  LaunchedEffect(chatModel.showAdvertiseLAUnavailableAlert.value) {
    if (chatModel.showAdvertiseLAUnavailableAlert.value) {
      laUnavailableInstructionAlert()
    }
  }
  platform.desktopShowAppUpdateNotice()
  LaunchedEffect(chatModel.clearOverlays.value) {
    if (chatModel.clearOverlays.value) {
      ModalManager.closeAllModalsEverywhere()
      chatModel.clearOverlays.value = false
    }
  }

  @Composable
  fun AuthView() {
    Surface(color = MaterialTheme.colors.background.copy(1f), contentColor = LocalContentColor.current) {
      Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
      ) {
        SimpleButton(
          stringResource(MR.strings.auth_unlock),
          icon = painterResource(MR.images.ic_lock),
          click = {
            AppLock.laFailed.value = false
            AppLock.runAuthenticate()
          }
        )
      }
    }
  }

  Box {
    val unauthorized = remember { derivedStateOf { AppLock.userAuthorized.value != true } }
    val onboarding by remember { chatModel.controller.appPrefs.onboardingStage.state }
    val localUserCreated = chatModel.localUserCreated.value
    var showInitializationView by remember { mutableStateOf(false) }
    when {
      onboarding == OnboardingStage.Step1_SimpleXInfo && chatModel.migrationState.value != null -> {
        // In migration process. Nothing should interrupt it, that's why it's the first branch in when()
        if (appPlatform.isDesktop) DesktopOnboarding(onboarding, chatModel)
        else SimpleXInfo(chatModel, onboarding = true)
      }
      chatModel.dbMigrationInProgress.value -> DefaultProgressView(stringResource(MR.strings.database_migration_in_progress))
      chatModel.chatDbStatus.value == null && showInitializationView -> DefaultProgressView(stringResource(MR.strings.opening_database))
      showChatDatabaseError -> {
        // Prevent showing keyboard on Android when: passcode enabled and database password not saved
        if (!unauthorized.value && chatModel.chatDbStatus.value != null) {
          DatabaseErrorView(chatModel.chatDbStatus, chatModel.controller.appPrefs)
        }
      }
      remember { chatModel.chatDbEncrypted }.value == null || localUserCreated == null -> SplashView()
      onboarding == OnboardingStage.OnboardingComplete -> {
        Box {
          showAdvertiseLAAlert = true
          val userPickerState by rememberSaveable(stateSaver = AnimatedViewState.saver()) { mutableStateOf(MutableStateFlow(if (chatModel.desktopNoUserNoRemote()) AnimatedViewState.VISIBLE else AnimatedViewState.GONE)) }
          KeyChangeEffect(chatModel.desktopNoUserNoRemote) {
            if (chatModel.desktopNoUserNoRemote() && !ModalManager.start.hasModalsOpen()) {
              userPickerState.value = AnimatedViewState.VISIBLE
            }
          }
          if (appPlatform.isAndroid) {
            AndroidWrapInCallLayout {
              AndroidScreen(userPickerState)
            }
          } else {
            DesktopScreen(userPickerState)
          }
        }
      }
      else -> {
        if (appPlatform.isDesktop) {
          DesktopOnboarding(onboarding, chatModel)
        } else {
          AnimatedContent(targetState = onboarding,
            transitionSpec = {
              if (targetState > initialState) {
                fromEndToStartTransition()
              } else {
                fromStartToEndTransition()
              }.using(SizeTransform(clip = false))
            }
          ) { state ->
            when (state) {
              OnboardingStage.OnboardingComplete -> {}
              // Cyber Noir: Welcome, then Name / PIN / Picture (CyberNoirSetup.kt)
              OnboardingStage.Step1_SimpleXInfo -> CyberNoirWelcomeView(chatModel)
              OnboardingStage.Step2_CreateProfile -> CyberNoirSetupView(chatModel, naming = true)
              OnboardingStage.LinkAMobile -> LinkAMobile()
              OnboardingStage.Step2_5_SetupDatabasePassphrase -> SetupDatabasePassphrase(chatModel)
              OnboardingStage.Step3_ChooseServerOperators,
              OnboardingStage.Step3_CreateSimpleXAddress,
              OnboardingStage.Step4_SetNotificationsMode,
              OnboardingStage.Step4_NetworkCommitments -> CyberNoirSetupView(chatModel, naming = false)
            }
          }
        }
      }
    }
    if (appPlatform.isAndroid) {
      AndroidWrapInCallLayout {
        ModalManager.fullscreen.showInView()
      }
      SwitchingUsersView()
    }

    if (unauthorized.value) {
      LaunchedEffect(Unit) {
        // With these constrains when user presses back button while on ChatList, activity destroys and shows auth request
        // while the screen moves to a launcher. Detect it and prevent showing the auth
        if (!(androidIsFinishingMainActivity() && chatModel.controller.appPrefs.laMode.get() == LAMode.SYSTEM)) {
          AppLock.runAuthenticate()
        }
      }
      if (chatModel.controller.appPrefs.performLA.get() && AppLock.laFailed.value) {
        AuthView()
      } else {
        SplashView(true)
        ModalManager.fullscreen.showPasscodeInView()
      }
    }
    if (!unauthorized.value || chatModel.activeCallViewIsVisible.value) {
      if (chatModel.showCallView.value) {
        if (appPlatform.isAndroid) {
          LaunchedEffect(Unit) {
            // This if prevents running the activity in the following condition:
            // - the activity already started before and was destroyed by collapsing active call (start audio call, press back button, go to a launcher)
            if (!chatModel.activeCallViewIsCollapsed.value) {
              platform.androidStartCallActivity(false)
            }
          }
        } else {
          ActiveCallView()
        }
      }
    }
    if (!unauthorized.value) {
      ModalManager.fullscreen.showOneTimePasscodeInView()
      AlertManager.privacySensitive.showInView()
      if (onboarding == OnboardingStage.OnboardingComplete) {
        LaunchedEffect(chatModel.chatRunning.value, chatModel.currentUser.value, chatModel.appOpenUrl.value) {
          val (rhId, url) = chatModel.appOpenUrl.value ?: (null to null)
          if (url != null && chatModel.chatRunning.value == true) {
            chatModel.appOpenUrl.value = null
            connectIfOpenedViaUri(rhId, url, chatModel)
          }
        }
      }
    }
    val invitation = chatModel.activeCallInvitation.value
    if (invitation != null) IncomingCallAlertView(invitation, chatModel)
    AlertManager.shared.showInView()

    LaunchedEffect(Unit) {
      delay(1000)
      if (chatModel.chatDbStatus.value == null) {
        showInitializationView = true
      }
    }
  }

  DisposableEffectOnRotate {
    // When using lock delay = 0 and screen rotates, the app will be locked which is not useful.
    // Let's prolong the unlocked period to 3 sec for screen rotation to take place
    if (chatModel.controller.appPrefs.laLockDelay.get() == 0) {
      AppLock.enteredBackground.value = AppLock.elapsedRealtime() + 3000
    }
  }
}

@Composable
private fun DesktopOnboarding(onboarding: OnboardingStage, chatModel: ChatModel) {
  if (onboarding == OnboardingStage.LinkAMobile) {
    LinkAMobile()
    ModalManager.fullscreen.showInView()
  } else {
    DesktopOnboardingShell(onboarding) {
      when (onboarding) {
        OnboardingStage.Step1_SimpleXInfo -> SimpleXInfo(chatModel, onboarding = true)
        OnboardingStage.Step2_CreateProfile -> CreateFirstProfile(chatModel) {}
        OnboardingStage.Step2_5_SetupDatabasePassphrase -> SetupDatabasePassphrase(chatModel)
        OnboardingStage.Step3_ChooseServerOperators,
        OnboardingStage.Step3_CreateSimpleXAddress,
        OnboardingStage.Step4_SetNotificationsMode -> YourNetworkView(chatModel)
        OnboardingStage.Step4_NetworkCommitments -> OnboardingConditionsView(chatModel)
        else -> {}
      }
    }
  }
}

val ANDROID_CALL_TOP_PADDING = 40.dp

@Composable
fun AndroidWrapInCallLayout(content: @Composable () -> Unit) {
  val call = remember { chatModel.activeCall}.value
  val showCallArea = call != null && call.callState != CallState.WaitCapabilities && call.callState != CallState.InvitationAccepted
  Box {
    Box(Modifier.padding(top = if (showCallArea) ANDROID_CALL_TOP_PADDING else 0.dp)) {
      content()
    }
    if (call != null && showCallArea) {
      ActiveCallInteractiveArea(call)
    }
  }
}

// Spec: spec/client/navigation.md#AndroidScreen
@Composable
fun AndroidScreen(userPickerState: MutableStateFlow<AnimatedViewState>) {
  BoxWithConstraints {
    val currentChatId = remember { mutableStateOf(chatModel.chatId.value) }
    val offset = remember { Animatable(if (chatModel.chatId.value == null) 0f else maxWidth.value) }
    val cutout = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val direction = LocalLayoutDirection.current
    val hasCutout = cutout.calculateStartPadding(direction) + cutout.calculateEndPadding(direction) > 0.dp
    val listHidden = remember(maxWidth) { derivedStateOf { currentChatId.value != null && !offset.isRunning && offset.value >= maxWidth.value } }
    Box(
      Modifier
        // clipping only for devices with cutout currently visible on sides. It prevents showing chat list with open chat view
        // In order cases it's not needed to use clip
        .then(if (hasCutout) Modifier.clip(RectangleShape) else Modifier)
        .graphicsLayer {
          // minOf thing is needed for devices with holes in screen while the user on ChatView rotates his phone from portrait to landscape
          // because in this case (at least in emulator) maxWidth changes in two steps: big first, smaller on next frame.
          // But offset is remembered already, so this is a better way than dropping a value of offset
          translationX = -minOf(offset.value.dp, maxWidth).toPx()
        }
        .unfocusableWhile(listHidden.value)
    ) {
      CompositionLocalProvider(LocalChatListHidden provides listHidden.value) {
        StartPartOfScreen(userPickerState)
      }
    }
    val scope = rememberCoroutineScope()
    val onComposed: suspend (chatId: String?) -> Unit = { chatId ->
      // coroutine, scope and join() because:
      // - it should be run from coroutine to wait until this function finishes
      // - without using scope.launch it throws CancellationException when changing user
      // - join allows to wait until completion
      scope.launch {
        offset.animateTo(
          if (chatId == null) 0f else maxWidth.value,
          chatListAnimationSpec()
        )
      }.join()
    }
    LaunchedEffect(Unit) {
      launch {
        snapshotFlow { chatModel.chatId.value }
          .distinctUntilChanged()
          .collect {
            if (it == null) onComposed(null)
            currentChatId.value = it
          }
      }
    }
    Box(Modifier
      .then(if (hasCutout) Modifier.clip(RectangleShape) else Modifier)
      .graphicsLayer { translationX = maxWidth.toPx() - minOf(offset.value.dp, maxWidth).toPx() }
    ) Box2@{
      currentChatId.value?.let {
        ChatView(chatsCtx = chatModel.chatsContext, currentChatId, onComposed = onComposed)
      }
    }
  }
}

@Composable
fun StartPartOfScreen(userPickerState: MutableStateFlow<AnimatedViewState>) {
  if (chatModel.setDeliveryReceipts.value) {
    CompositionLocalProvider(LocalAppBarHandler provides rememberAppBarHandler()) {
      SetDeliveryReceiptsView(chatModel)
    }
  } else {
    val stopped = chatModel.chatRunning.value == false
    if (chatModel.sharedContent.value == null) {
      CyberNoirTabShell(userPickerState, stopped)
    } else {
      // LALAL initial load of view doesn't show blur. Focusing text field shows it
      CompositionLocalProvider(LocalAppBarHandler provides rememberAppBarHandler(keyboardCoversBar = false)) {
        ShareListView(chatModel, stopped)
      }
    }
  }
}

// ===== Cyber Noir: bottom-tab shell (Messages / Contacts / Calls / Settings) =====
enum class CyberNoirTab { MESSAGES, CONTACTS, CALLS, SETTINGS }

internal val cyberNoirTab = mutableStateOf(CyberNoirTab.MESSAGES)

@Composable
fun CyberNoirTabShell(userPickerState: MutableStateFlow<AnimatedViewState>, stopped: Boolean) {
  val tab = cyberNoirTab
  val cyberNoirDecoyOn = remember { appPrefs.cyberNoirDecoyActive.state }
  CyberNoirApplyDefaults()
  CyberNoirInactivityGuard()
  CyberNoirVeilAutoStart()
  CyberNoirDefaultTtl()
  Box(Modifier.fillMaxSize()) {
  Column(Modifier.fillMaxSize()) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
      CompositionLocalProvider(LocalInTabShell provides true) {
        when (tab.value) {
          CyberNoirTab.MESSAGES ->
            if (cyberNoirDecoyOn.value) CyberNoirDecoyMessages()
            else CompositionLocalProvider(LocalAppBarHandler provides rememberAppBarHandler()) {
              ChatListView(chatModel, userPickerState, AppLock::setPerformLA, stopped)
            }
          CyberNoirTab.SETTINGS ->
            CompositionLocalProvider(LocalAppBarHandler provides rememberAppBarHandler()) {
              SettingsView(chatModel, AppLock::setPerformLA, close = { cyberNoirTab.value = CyberNoirTab.MESSAGES })
            }
          CyberNoirTab.CONTACTS ->
            CompositionLocalProvider(LocalAppBarHandler provides rememberAppBarHandler()) {
              if (cyberNoirDecoyOn.value) CyberNoirDecoyContacts() else CyberNoirContactsTab()
            }
          CyberNoirTab.CALLS ->
            CompositionLocalProvider(LocalAppBarHandler provides rememberAppBarHandler()) {
              CyberNoirCallsTab()
            }
        }
      }
    }
    CyberNoirTorBadge()
    CyberNoirBottomBar(tab)
  }
  CyberNoirAccountSwitcher()
  CyberNoirForceLock()
  }
}

// Cyber Noir: mandatory PIN + panic code at first setup — a non-dismissable full-screen overlay
// shown until both are set. Gated by cyberNoirLockForced so it prompts once (existing profiles too).
@Composable
private fun CyberNoirForceLock() {
  val forced = remember { appPrefs.cyberNoirLockForced.state }
  val performLA = remember { appPrefs.performLA.state }
  val selfDestruct = remember { appPrefs.selfDestruct.state }
  val user = chatModel.currentUser.value
  val running = chatModel.chatRunning.value == true
  if (forced.value || user == null || !running) return
  if (performLA.value && selfDestruct.value) {
    LaunchedEffect(Unit) { appPrefs.cyberNoirLockForced.set(true) }
    return
  }
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colors.background) {
    if (!performLA.value) {
      SetAppPasscodeView(
        title = "Set your access PIN",
        reason = "Cyber Noir stays locked behind a PIN. This is required to continue.",
        submit = {
          appPrefs.performLA.set(true)
          appPrefs.laMode.set(LAMode.PASSCODE)
          appPrefs.laLockDelay.set(30)
        },
        cancel = {},
        close = {}
      )
    } else {
      SetAppPasscodeView(
        passcodeKeychain = DatabaseUtils.ksSelfDestructPassword,
        prohibitedPasscodeKeychain = DatabaseUtils.ksAppPassword,
        title = "Set your panic code",
        reason = "A second, different code. Entering it wipes everything and opens an empty profile if you are ever forced to unlock.",
        submit = {
          appPrefs.selfDestruct.set(true)
          appPrefs.cyberNoirLockForced.set(true)
        },
        cancel = {},
        close = {}
      )
    }
  }
}

// Cyber Noir: apply privacy-max chat defaults once (7-day disappearing messages + delete-for-both-sides).
@Composable
private fun CyberNoirApplyDefaults() {
  val userId = chatModel.currentUser.value?.userId
  LaunchedEffect(userId) {
    if (appPrefs.cyberNoirDefaultsApplied.get()) return@LaunchedEffect
    val user = chatModel.currentUser.value ?: return@LaunchedEffect
    if (chatModel.chatRunning.value != true) return@LaunchedEffect
    val newFp = user.fullPreferences.copy(
      timedMessages = TimedMessagesPreference(allow = FeatureAllowed.YES, ttl = 7 * 24 * 60 * 60),
      fullDelete = SimpleChatPreference(allow = FeatureAllowed.YES),
    )
    val newProfile = user.profile.toProfile().copy(preferences = newFp.toPreferences())
    val updated = chatModel.controller.apiUpdateProfile(user.remoteHostId, newProfile)
    if (updated != null) {
      chatModel.updateCurrentUser(user.remoteHostId, updated.first, newFp)
      appPrefs.cyberNoirDefaultsApplied.set(true)
    }
  }
}

@Composable
private fun CyberNoirBottomBar(tab: MutableState<CyberNoirTab>) {
  Column {
    Divider(color = MaterialTheme.colors.secondaryVariant, thickness = 1.dp)
    Row(
      Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colors.surface)
        .navigationBarsPadding()
        .padding(top = 9.dp, bottom = 7.dp),
      horizontalArrangement = Arrangement.SpaceAround,
      verticalAlignment = Alignment.CenterVertically
    ) {
      CyberNoirTabItem(tab, CyberNoirTab.MESSAGES, MR.images.ic_forum, "MESSAGES")
      CyberNoirTabItem(tab, CyberNoirTab.CONTACTS, MR.images.ic_person, "CONTACTS")
      CyberNoirTabItem(tab, CyberNoirTab.CALLS, MR.images.ic_call, "CALLS")
      CyberNoirTabItem(tab, CyberNoirTab.SETTINGS, MR.images.ic_settings, "SETTINGS")
    }
  }
}

@Composable
private fun CyberNoirTabItem(tab: MutableState<CyberNoirTab>, which: CyberNoirTab, icon: ImageResource, label: String) {
  val active = tab.value == which
  val color = if (active) MaterialTheme.colors.primary else MaterialTheme.colors.secondary
  Column(
    Modifier
      .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { tab.value = which }
      .padding(horizontal = 12.dp, vertical = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Icon(painterResource(icon), label, Modifier.size(21.dp), tint = color)
    Spacer(Modifier.height(4.dp))
    Text(label, fontSize = 8.5.sp, letterSpacing = 1.sp, fontFamily = FontFamily.Monospace, color = color)
  }
}

@Composable
private fun CyberNoirTabHeader(title: String) {
  Column {
    Row(
      Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 11.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(title, fontFamily = FontFamily.Monospace, letterSpacing = 3.sp, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
    }
    Divider(color = MaterialTheme.colors.secondaryVariant, thickness = 1.dp)
  }
}

@Composable
private fun CyberNoirContactsTab() {
  val allContacts = chatModel.chats.value.filter {
    val ci = it.chatInfo
    ci is ChatInfo.Direct && ci.contact.contactStatus == ContactStatus.Active && !ci.contact.chatDeleted && !ci.contact.isContactCard
  }
  // Cyber Noir: search box to look up a contact by name when the list is long.
  var cnContactQuery by rememberSaveable { mutableStateOf("") }
  val contacts = if (cnContactQuery.isBlank()) allContacts
    else allContacts.filter { it.chatInfo.displayName.contains(cnContactQuery.trim(), ignoreCase = true) }
  // Cyber Noir: the connect/add-contact button lives here on the Contacts tab (moved off
  // the Messages floating button) so adding someone is where it makes sense.
  val cnConnectOneHand = remember { mutableStateOf(false) }
  Box(Modifier.fillMaxSize().background(MaterialTheme.colors.background)) {
    Column(Modifier.fillMaxSize()) {
      CyberNoirTabHeader("CONTACTS")
      if (allContacts.isNotEmpty()) {
        Box(
          Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colors.surface)
            .border(1.dp, MaterialTheme.colors.secondaryVariant, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
          BasicTextField(
            value = cnContactQuery,
            onValueChange = { cnContactQuery = it },
            singleLine = true,
            textStyle = TextStyle(color = MaterialTheme.colors.onBackground, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            cursorBrush = SolidColor(MaterialTheme.colors.primary),
            decorationBox = { inner ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(MR.images.ic_search), null, Modifier.size(16.dp), tint = MaterialTheme.colors.secondary)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                  if (cnContactQuery.isEmpty()) Text("Search contacts", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = MaterialTheme.colors.secondary)
                  inner()
                }
              }
            }
          )
        }
      }
      if (allContacts.isEmpty()) {
        CyberNoirFirstContact(Modifier.weight(1f))
      } else if (contacts.isEmpty()) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
          Text("No contacts match that name", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colors.secondary)
        }
      } else {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
          contacts.forEach { chat ->
            val sel = remember(chat.id) { mutableStateOf(false) }
            ContactListNavLinkView(chat, sel, showDeletedChatIcon = false)
          }
        }
      }
    }
    if (allContacts.isNotEmpty()) FloatingActionButton(
      onClick = { showNewChatSheet(cnConnectOneHand) },
      modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp).size(52.dp),
      backgroundColor = MaterialTheme.colors.primary,
      contentColor = Color.White,
    ) {
      Icon(painterResource(MR.images.ic_edit_filled), "connect", Modifier.size(22.dp))
    }
  }
}

private data class CallEntry(val name: String, val outgoing: Boolean, val missed: Boolean, val durLabel: String, val tsMillis: Long)

@Composable
private fun CyberNoirMakeCallButton() {
  Box(
    Modifier
      .clip(RoundedCornerShape(10.dp))
      .border(1.dp, MaterialTheme.colors.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
      .clickable { cyberNoirTab.value = CyberNoirTab.CONTACTS }
      .padding(horizontal = 22.dp, vertical = 11.dp)
  ) {
    Text("MAKE A CALL", fontFamily = FontFamily.Monospace, letterSpacing = 2.sp, fontSize = 11.sp, color = MaterialTheme.colors.primary)
  }
}

@Composable
private fun CyberNoirCallsTab() {
  val calls = remember(chatModel.chats.value) {
    chatModel.chats.value.flatMap { chat ->
      val name = chat.chatInfo.displayName
      chat.chatItems.mapNotNull { ci ->
        val c = ci.content
        val dur = when (c) {
          is CIContent.SndCall -> c.duration
          is CIContent.RcvCall -> c.duration
          else -> return@mapNotNull null
        }
        val outgoing = c is CIContent.SndCall
        val durLabel = if (dur > 0) "${dur / 60}:${(dur % 60).toString().padStart(2, '0')}" else ""
        CallEntry(name, outgoing, !outgoing && dur == 0, durLabel, ci.meta.itemTs.toEpochMilliseconds())
      }
    }.sortedByDescending { it.tsMillis }
  }
  Column(Modifier.fillMaxSize().background(MaterialTheme.colors.background)) {
    CyberNoirTabHeader("CALLS")
    if (calls.isEmpty()) {
      Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(painterResource(MR.images.ic_call), null, Modifier.size(34.dp), tint = MaterialTheme.colors.secondary)
          Spacer(Modifier.height(14.dp))
          Text("Communicate Securely", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
          Spacer(Modifier.height(8.dp))
          Text("No recent calls · encrypted, no phone number", fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 0.4.sp, color = MaterialTheme.colors.secondary)
          Spacer(Modifier.height(22.dp))
          CyberNoirMakeCallButton()
        }
      }
    } else {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        calls.forEach { e ->
          Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colors.surface).border(1.dp, MaterialTheme.colors.secondaryVariant, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
              Text(e.name.take(1).uppercase(), fontFamily = FontFamily.Monospace, color = MaterialTheme.colors.secondary, fontSize = 15.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
              Text(e.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
              val dir = if (e.missed) "↙ MISSED" else if (e.outgoing) "↗ OUTGOING" else "↙ INCOMING"
              Text(dir + (if (e.durLabel.isNotEmpty()) " · ${e.durLabel}" else ""), fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, letterSpacing = 0.4.sp, color = if (e.missed) Color(0xFFC96A5A) else MaterialTheme.colors.secondary)
            }
            Icon(painterResource(MR.images.ic_call), "call", Modifier.size(18.dp).clickable { cyberNoirTab.value = CyberNoirTab.CONTACTS }, tint = MaterialTheme.colors.primary)
          }
          Divider(color = Color(0x22808080))
        }
      }
    }
  }
}

// ===== Cyber Noir: panic-code decoy (believable random mock contacts + conversations) =====
private data class DecoyMsg(val text: String, val fromMe: Boolean, val minsAgo: Int)
private data class DecoyChat(val name: String, val msgs: List<DecoyMsg>)

private val decoyNames = listOf("Mum","Dad","Sarah","Mike","Leila","Tom","Anna","Yusuf","Emma","David","Nadia","Chris","Omar","Sophie","Karim","Jake","Maya","Sam","Nora","Hassan","Lena","Ryan","Zara","Paul")
private val decoyLines = listOf("ok see you then","haha yeah","did you get it?","call me when you're free","thanks!","on my way","sounds good","let me check and get back to you","no worries","see you tomorrow","can you send it over?","sure thing","running late, sorry","good morning","where are you?","almost there","perfect","talk later","yeah that works","did you eat already?","let's do it","ok cool","sorry just saw this","will do","any news?","all good here","see you soon")

private fun genDecoyChats(seed: Long): List<DecoyChat> {
  val r = kotlin.random.Random(seed)
  val count = 5 + r.nextInt(5)
  val names = decoyNames.shuffled(r).take(count)
  return names.map { name ->
    val n = 3 + r.nextInt(12)
    var t = 1 + r.nextInt(4000)
    val msgs = (0 until n).map {
      val m = DecoyMsg(decoyLines[r.nextInt(decoyLines.size)], r.nextBoolean(), t)
      t += 1 + r.nextInt(240)
      m
    }
    DecoyChat(name, msgs)
  }.sortedBy { c -> c.msgs.minOf { it.minsAgo } }
}

private fun decoyAgo(mins: Int): String = when {
  mins < 60 -> "${mins}m"
  mins < 1440 -> "${mins / 60}h"
  else -> "${mins / 1440}d"
}

@Composable
private fun decoyChats(): List<DecoyChat> {
  val seedStr = remember { appPrefs.cyberNoirDecoySeed.get() }
  val seed = remember(seedStr) { seedStr?.toLongOrNull() ?: 42L }
  return remember(seed) { genDecoyChats(seed) }
}

@Composable
private fun CyberNoirDecoyMessages() {
  val chats = decoyChats()
  var open by rememberSaveable { mutableStateOf(-1) }
  if (open in chats.indices) {
    CyberNoirDecoyConversation(chats[open]) { open = -1 }
    return
  }
  Column(Modifier.fillMaxSize().background(MaterialTheme.colors.background)) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
      Text("MESSAGES", fontFamily = FontFamily.Monospace, letterSpacing = 3.sp, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
    }
    Divider(color = MaterialTheme.colors.secondaryVariant, thickness = 1.dp)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
      chats.forEachIndexed { i, c ->
        val last = c.msgs.minByOrNull { it.minsAgo } ?: c.msgs.last()
        Row(Modifier.fillMaxWidth().clickable { open = i }.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colors.surface).border(1.dp, MaterialTheme.colors.secondaryVariant, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text(c.name.take(1).uppercase(), fontFamily = FontFamily.Monospace, color = MaterialTheme.colors.secondary, fontSize = 15.sp)
          }
          Spacer(Modifier.width(12.dp))
          Column(Modifier.weight(1f)) {
            Text(c.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
            Text((if (last.fromMe) "You: " else "") + last.text, fontSize = 12.sp, color = MaterialTheme.colors.secondary, maxLines = 1)
          }
          Spacer(Modifier.width(10.dp))
          Text(decoyAgo(last.minsAgo), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = MaterialTheme.colors.secondary)
        }
        Divider(color = Color(0x22808080))
      }
    }
  }
}

@Composable
private fun CyberNoirDecoyConversation(chat: DecoyChat, onBack: () -> Unit) {
  BackHandler(onBack = onBack)
  Column(Modifier.fillMaxSize().background(MaterialTheme.colors.background)) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(painterResource(MR.images.ic_arrow_back_ios_new), "back", Modifier.size(20.dp).clickable(onClick = onBack), tint = MaterialTheme.colors.primary)
      Spacer(Modifier.width(12.dp))
      Text(chat.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
    }
    Divider(color = MaterialTheme.colors.secondaryVariant, thickness = 1.dp)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      chat.msgs.sortedByDescending { it.minsAgo }.forEach { m ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromMe) Arrangement.End else Arrangement.Start) {
          Box(
            Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(5.dp))
              .background(if (m.fromMe) MaterialTheme.appColors.sentMessage else MaterialTheme.appColors.receivedMessage)
              .border(1.dp, MaterialTheme.colors.secondaryVariant, RoundedCornerShape(5.dp))
              .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 7.dp)
          ) {
            Text(m.text, fontSize = 13.sp, color = MaterialTheme.colors.onBackground)
          }
        }
      }
    }
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colors.surface).border(1.dp, MaterialTheme.colors.secondaryVariant, RoundedCornerShape(8.dp)).padding(11.dp)) {
        Text("Message", fontSize = 12.sp, color = MaterialTheme.colors.secondary)
      }
    }
  }
}

@Composable
private fun CyberNoirDecoyContacts() {
  val chats = decoyChats()
  Column(Modifier.fillMaxSize().background(MaterialTheme.colors.background)) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 11.dp)) {
      Text("CONTACTS", fontFamily = FontFamily.Monospace, letterSpacing = 3.sp, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
    }
    Divider(color = MaterialTheme.colors.secondaryVariant, thickness = 1.dp)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
      chats.map { it.name }.sorted().forEach { name ->
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colors.surface).border(1.dp, MaterialTheme.colors.secondaryVariant, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), fontFamily = FontFamily.Monospace, color = MaterialTheme.colors.secondary, fontSize = 15.sp)
          }
          Spacer(Modifier.width(12.dp))
          Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colors.onBackground)
        }
        Divider(color = Color(0x22808080))
      }
    }
  }
}

@Composable
fun CenterPartOfScreen() {
  val currentChatId = remember { ChatModel.chatId }
  LaunchedEffect(Unit) {
    snapshotFlow { currentChatId.value }
      .distinctUntilChanged()
      .collect {
        if (it != null) {
          ModalManager.center.closeModals()
        }
      }
  }
  when (currentChatId.value) {
    null -> {
      if (rememberUpdatedState(ModalManager.center.hasModalsOpen()).value) {
        ModalManager.center.showInView()
      } else if (shouldShowOnboarding()) {
        ConnectOnboardingView()
      } else {
        Box(
          Modifier
            .fillMaxSize()
            .background(MaterialTheme.colors.background),
          contentAlignment = Alignment.Center
        ) {
          Text(stringResource(if (chatModel.desktopNoUserNoRemote) MR.strings.no_connected_mobile else MR.strings.no_selected_chat))
        }
      }
    }
    else -> {
      ChatView(chatsCtx = chatModel.chatsContext, currentChatId) {}
      ModalManager.center.showInView()
    }
  }
}

@Composable
fun EndPartOfScreen() {
  ModalManager.end.showInView()
}

// Spec: spec/client/navigation.md#DesktopScreen
@Composable
fun DesktopScreen(userPickerState: MutableStateFlow<AnimatedViewState>) {
  Box(Modifier.width(DEFAULT_START_MODAL_WIDTH * fontSizeSqrtMultiplier)) {
    StartPartOfScreen(userPickerState)
    tryOrShowError("UserPicker", error = {}) {
      UserPicker(chatModel, userPickerState, setPerformLA = AppLock::setPerformLA)
    }
  }
  Box(Modifier.widthIn(max = DEFAULT_START_MODAL_WIDTH * fontSizeSqrtMultiplier)) {
    ModalManager.start.showInView()
    SwitchingUsersView()
  }
  Row(Modifier.padding(start = DEFAULT_START_MODAL_WIDTH * fontSizeSqrtMultiplier).clipToBounds()) {
    Box(Modifier.widthIn(min = DEFAULT_MIN_CENTER_MODAL_WIDTH).weight(1f)) {
      CenterPartOfScreen()
    }
    if (ModalManager.end.hasModalsOpen()) {
      VerticalDivider()
    }
    Box(Modifier.widthIn(max = DEFAULT_END_MODAL_WIDTH * fontSizeSqrtMultiplier).clipToBounds()) {
      EndPartOfScreen()
    }
  }
  if (userPickerState.collectAsState().value.isVisible() || (ModalManager.start.hasModalsOpen && !ModalManager.center.hasModalsOpen)) {
    Box(
      Modifier
        .fillMaxSize()
        .padding(start = DEFAULT_START_MODAL_WIDTH * fontSizeSqrtMultiplier)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {
          if (chatModel.centerPanelBackgroundClickHandler == null || chatModel.centerPanelBackgroundClickHandler?.invoke() == false) {
            ModalManager.start.closeModals()
            userPickerState.value = AnimatedViewState.HIDING
          }
        })
    )
  }
  VerticalDivider(Modifier.padding(start = DEFAULT_START_MODAL_WIDTH * fontSizeSqrtMultiplier))
  ModalManager.fullscreen.showInView()
}

@Composable
private fun SwitchingUsersView() {
  if (remember { chatModel.switchingUsersAndHosts }.value) {
    Box(
      Modifier.fillMaxSize().clickable(enabled = false, onClick = {}),
      contentAlignment = Alignment.Center
    ) {
      ProgressIndicator()
    }
  }
}

@Composable
private fun ProgressIndicator() {
  CircularProgressIndicator(
    Modifier
      .padding(horizontal = 2.dp)
      .size(30.dp),
    color = MaterialTheme.colors.secondary,
    strokeWidth = 2.5.dp
  )
}
