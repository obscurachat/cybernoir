package chat.simplex.common.views.usersettings

import androidx.compose.runtime.Composable

// Cyber Noir: in-app updater UI hooks.
// The real implementation lives in the Android app module (CyberNoirUpdater.kt) and assigns itself to
// these holders at startup. On desktop they stay null, so the calls below are no-ops. This keeps the
// Android-only download/install logic out of common code without needing expect/actual on every target.
var cyberNoirUpdateSectionContent: (@Composable () -> Unit)? = null
var cyberNoirUpdateBannerContent: (@Composable () -> Unit)? = null

@Composable
fun CyberNoirUpdateSection() {
  cyberNoirUpdateSectionContent?.invoke()
}

@Composable
fun CyberNoirUpdateBanner() {
  cyberNoirUpdateBannerContent?.invoke()
}
