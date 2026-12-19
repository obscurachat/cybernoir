package chat.simplex.common.views.localauth

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Cyber Noir camouflage: a small working Clock app (Alarm / Clock / Timer / Stopwatch).
 * Digits typed on the Timer keypad + Start is the unlock code. A wrong code just starts a real countdown.
 * Original implementation, no third-party code.
 */
private val CdBg = Color(0xFF000000)
private val CdAccent = Color(0xFF8AB4F8)
private val CdDim = Color(0xFF5F6368)
private val CdText = Color(0xFFE8EAED)
private val CdCard = Color(0xFF202124)

@Composable
fun ClockDisguiseView(onCode: (String) -> Unit) {
  var tab by remember { mutableStateOf(2) }
  Column(Modifier.fillMaxSize().background(CdBg).systemBarsPadding()) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
      when (tab) {
        0 -> CdAlarmTab()
        1 -> CdClockTab()
        2 -> CdTimerTab(onCode)
        else -> CdStopwatchTab()
      }
    }
    Row(Modifier.fillMaxWidth().background(CdCard).padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceAround) {
      listOf("Alarm", "Clock", "Timer", "Stopwatch").forEachIndexed { i, label ->
        Box(
          Modifier.clip(RoundedCornerShape(16.dp))
            .background(if (tab == i) Color(0xFF394457) else Color.Transparent)
            .clickable { tab = i }
            .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
          Text(label, color = if (tab == i) CdAccent else CdDim, fontSize = 13.sp)
        }
      }
    }
  }
}

private fun two(n: Long) = n.toString().padStart(2, '0')

@Composable
private fun CdAlarmTab() {
  val on = remember { mutableStateListOf(true, false) }
  Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
    Text("Alarm", color = CdText, fontSize = 28.sp)
    Spacer(Modifier.height(18.dp))
    listOf(Triple("06:30", "Mon, Tue, Wed, Thu, Fri", 0), Triple("08:15", "Sat, Sun", 1)).forEach { (t, d, i) ->
      Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(t, color = if (on[i]) CdText else CdDim, fontSize = 44.sp, fontWeight = FontWeight.Light)
          Text(d, color = CdDim, fontSize = 14.sp)
        }
        Switch(checked = on[i], onCheckedChange = { on[i] = it }, colors = SwitchDefaults.colors(checkedThumbColor = CdAccent, checkedTrackColor = Color(0xFF3C5A8A)))
      }
      Divider(color = Color(0xFF2A2B2E))
    }
  }
}

@Composable
private fun CdClockTab() {
  var now by remember { mutableStateOf(System.currentTimeMillis()) }
  LaunchedEffect(Unit) {
    while (true) {
      now = System.currentTimeMillis()
      delay(1000)
    }
  }
  val tz = TimeZone.getDefault()
  val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
  val date = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(now))
  Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.height(80.dp))
    Text(time, color = CdText, fontSize = 88.sp, fontWeight = FontWeight.ExtraLight)
    Text(date, color = CdAccent, fontSize = 18.sp)
    Spacer(Modifier.height(36.dp))
    Text(tz.id.substringAfterLast('/').replace('_', ' '), color = CdDim, fontSize = 15.sp)
  }
}

@Composable
private fun CdStopwatchTab() {
  var running by remember { mutableStateOf(false) }
  var elapsedBefore by remember { mutableStateOf(0L) }
  var startedAt by remember { mutableStateOf(0L) }
  var shown by remember { mutableStateOf(0L) }
  val laps = remember { mutableStateListOf<Long>() }
  LaunchedEffect(running) {
    while (running) {
      shown = elapsedBefore + (System.currentTimeMillis() - startedAt)
      delay(30)
    }
  }
  val total = shown
  Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.height(70.dp))
    val cs = (total / 10) % 100
    val sec = (total / 1000) % 60
    val min = total / 60000
    Text("${two(min)}:${two(sec)}.${two(cs)}", color = CdText, fontSize = 64.sp, fontWeight = FontWeight.ExtraLight)
    Spacer(Modifier.height(30.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        if (total > 0 && !running) "Reset" else "Lap", color = if (total > 0) CdAccent else CdDim, fontSize = 16.sp,
        modifier = Modifier.clickable(enabled = total > 0) {
          if (!running) { elapsedBefore = 0; shown = 0; laps.clear() } else laps.add(0, shown)
        }.padding(16.dp)
      )
      Spacer(Modifier.width(24.dp))
      Box(Modifier.size(64.dp).clip(CircleShape).background(CdAccent).clickable {
        if (running) { elapsedBefore = shown; running = false } else { startedAt = System.currentTimeMillis(); running = true }
      }, contentAlignment = Alignment.Center) {
        Text(if (running) "II" else "▶", color = Color(0xFF062E6F), fontSize = 22.sp, fontWeight = FontWeight.Bold)
      }
    }
    Spacer(Modifier.height(20.dp))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
      laps.forEachIndexed { i, l ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
          Text("Lap ${laps.size - i}", color = CdDim, modifier = Modifier.weight(1f))
          Text("${two(l / 60000)}:${two((l / 1000) % 60)}.${two((l / 10) % 100)}", color = CdText)
        }
      }
    }
  }
}

@Composable
private fun CdTimerTab(onCode: (String) -> Unit) {
  var digits by remember { mutableStateOf("") }
  var running by remember { mutableStateOf(false) }
  var paused by remember { mutableStateOf(false) }
  var remainingMs by remember { mutableStateOf(0L) }
  var finished by remember { mutableStateOf(false) }

  LaunchedEffect(running, paused) {
    var last = System.currentTimeMillis()
    while (running && !paused) {
      delay(100)
      val t = System.currentTimeMillis()
      remainingMs -= (t - last)
      last = t
      if (remainingMs <= 0L) {
        remainingMs = 0L
        running = false
        finished = true
      }
    }
  }

  fun totalSeconds(): Long {
    val d = digits.takeLast(6).padStart(6, '0')
    return d.substring(0, 2).toLong() * 3600 + d.substring(2, 4).toLong() * 60 + d.substring(4, 6).toLong()
  }

  if (running || finished) {
    val secs = (remainingMs + 999) / 1000
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Spacer(Modifier.height(110.dp))
      Text(
        if (finished) "Time's up" else "${two(secs / 3600)}:${two((secs / 60) % 60)}:${two(secs % 60)}",
        color = if (finished) CdAccent else CdText, fontSize = if (finished) 44.sp else 64.sp, fontWeight = FontWeight.ExtraLight
      )
      Spacer(Modifier.weight(1f))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Delete", color = CdAccent, fontSize = 16.sp, modifier = Modifier.clickable {
          running = false; finished = false; paused = false; digits = ""; remainingMs = 0
        }.padding(16.dp))
        if (!finished) {
          Spacer(Modifier.width(24.dp))
          Box(Modifier.size(64.dp).clip(CircleShape).background(CdAccent).clickable { paused = !paused }, contentAlignment = Alignment.Center) {
            Text(if (paused) "▶" else "II", color = Color(0xFF062E6F), fontSize = 22.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
      Spacer(Modifier.height(40.dp))
    }
    return
  }

  val padded = digits.takeLast(6).padStart(6, '0')
  val typedLen = minOf(digits.length, 6)
  @Composable
  fun TimeUnitDigits(from: Int, suffix: String) {
    Row(verticalAlignment = Alignment.Bottom) {
      for (k in from until from + 2) {
        Text(padded[k].toString(), color = if (k >= 6 - typedLen) CdAccent else CdDim, fontSize = 56.sp, fontWeight = FontWeight.Light)
      }
      Text(suffix, color = if (from + 1 >= 6 - typedLen) CdAccent else CdDim, fontSize = 20.sp, modifier = Modifier.padding(start = 2.dp, end = 12.dp, bottom = 10.dp))
    }
  }
  Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.height(36.dp))
    Row(verticalAlignment = Alignment.Bottom) {
      TimeUnitDigits(0, "h"); TimeUnitDigits(2, "m"); TimeUnitDigits(4, "s")
    }
    Spacer(Modifier.weight(1f))
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", "<"))
    rows.forEach { row ->
      Row(Modifier.fillMaxWidth()) {
        row.forEach { k ->
          Box(
            Modifier.weight(1f).height(62.dp).clickable {
              if (k == "<") digits = digits.dropLast(1)
              else if (digits.length + k.length <= 16) digits += k
            },
            contentAlignment = Alignment.Center
          ) {
            Text(if (k == "<") "⌫" else k, color = CdText, fontSize = 28.sp, textAlign = TextAlign.Center)
          }
        }
      }
    }
    Spacer(Modifier.height(16.dp))
    Box(Modifier.height(72.dp), contentAlignment = Alignment.Center) {
      if (digits.isNotEmpty()) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(CdAccent).clickable {
          val code = digits
          val secs = totalSeconds()
          onCode(code)
          if (secs > 0) {
            remainingMs = secs * 1000L
            paused = false
            finished = false
            running = true
          }
        }, contentAlignment = Alignment.Center) {
          Text("▶", color = Color(0xFF062E6F), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
    Spacer(Modifier.height(20.dp))
  }
}
