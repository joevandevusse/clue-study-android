package org.cluestudy.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.cluestudy.data.ClueEntity
import org.cluestudy.model.airDateLabel
import org.cluestudy.model.roundLabel
import org.cluestudy.model.valueLabel
import org.cluestudy.ui.theme.Gold
import org.cluestudy.ui.theme.JeopardyBlue
import org.cluestudy.ui.theme.TextDim

private val PassGreen = Color(0xFF27AE60)
private val MissRed = Color(0xFFC0392B)

@Composable
fun StudyScreen(vm: StudyViewModel, onExit: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    KeepScreenOn()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onBackgrounded() }
    LaunchedEffect(s.timeouts) {
        if (s.timeouts > 0) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopRow(s, onExit, vm::togglePause)
            when {
                s.loading -> Centered { CircularProgressIndicator() }
                s.error != null -> Message("Couldn't load clues", s.error!!, onExit)
                s.empty -> Message("No clues match", "Try another topic or season.", onExit)
                s.finished || s.current == null -> Message(
                    "That's every clue in this selection",
                    "${s.passed} of ${s.passed + s.failed} right this session.",
                    onExit,
                )
                else -> Session(s, s.current!!, vm)
            }
        }
    }
}

@Composable
private fun TopRow(s: StudyState, onExit: () -> Unit, onPause: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onExit) { Text("← Topics", color = TextDim) }
        Spacer(Modifier.weight(1f))
        if (s.current != null && !s.revealed) {
            TextButton(onClick = onPause) { Text(if (s.paused) "▶ Resume" else "⏸ Pause", color = Gold) }
        }
    }
}

@Composable
private fun Session(s: StudyState, clue: ClueEntity, vm: StudyViewModel) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(s.topicLabel, color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        ScoreRow(s, vm::setTracking)
        s.saveError?.let { Text(it, color = MissRed, fontSize = 13.sp) }
        TimerRow(s)
        ClueCard(
            clue = clue,
            s = s,
            onReveal = vm::reveal,
            onSwipe = { passed -> if (s.timedOut) vm.next() else vm.grade(passed) },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.height(12.dp))
        Actions(s, vm)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ScoreRow(s: StudyState, onTracking: (Boolean) -> Unit) {
    val total = s.passed + s.failed
    val pct = if (total == 0) 0 else s.passed * 100 / total
    val pctColor = when {
        total == 0 -> TextDim
        pct >= 70 -> PassGreen
        pct >= 40 -> Gold
        else -> MissRed
    }
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${s.passed}/$total", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Spacer(Modifier.width(8.dp))
        Text(if (total == 0) "—" else "$pct%", color = pctColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Spacer(Modifier.weight(1f))
        if (s.trackingAvailable) {
            Text(if (s.tracking) "Tracking" else "Practice", color = if (s.tracking) PassGreen else TextDim)
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = s.tracking,
                onCheckedChange = onTracking,
                colors = SwitchDefaults.colors(checkedTrackColor = PassGreen),
            )
        } else {
            Text("Practice only", color = TextDim)
        }
    }
}

@Composable
private fun TimerRow(s: StudyState) {
    Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) {
        when {
            s.revealed -> Unit
            s.paused -> Text("PAUSED", color = Gold, fontWeight = FontWeight.Bold)
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                val urgent = s.secondsLeft <= 5
                LinearProgressIndicator(
                    progress = { s.secondsLeft / s.totalSeconds.coerceAtLeast(1).toFloat() },
                    color = if (urgent) MissRed else Gold,
                    trackColor = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.weight(1f).height(8.dp),
                )
                Text(
                    "${s.secondsLeft} s",
                    color = if (urgent) MissRed else TextDim,
                    modifier = Modifier.width(48.dp),
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun ClueCard(
    clue: ClueEntity,
    s: StudyState,
    onReveal: () -> Unit,
    onSwipe: (passed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Keyed on the clue, so a new card starts centred with no leftover animation.
    val offset = remember(clue.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var widthPx by remember { mutableIntStateOf(1) }
    val threshold = widthPx * 0.3f
    val pull = (offset.value / threshold).coerceIn(-1f, 1f)

    Surface(
        color = JeopardyBlue,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            2.dp,
            when {
                pull > 0.05f -> PassGreen.copy(alpha = pull)
                pull < -0.05f -> MissRed.copy(alpha = -pull)
                else -> Color(0xFF2E2E9A)
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .graphicsLayer {
                translationX = offset.value
                rotationZ = offset.value / widthPx * 8f
            }
            .clickable(enabled = !s.revealed && !s.paused, onClick = onReveal)
            .pointerInput(clue.id, s.revealed) {
                if (!s.revealed) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            when {
                                offset.value > threshold -> {
                                    offset.animateTo(widthPx * 1.5f); onSwipe(true)
                                }
                                offset.value < -threshold -> {
                                    offset.animateTo(-widthPx * 1.5f); onSwipe(false)
                                }
                                else -> offset.animateTo(0f)
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, dragAmount ->
                    change.consume()
                    scope.launch { offset.snapTo(offset.value + dragAmount) }
                }
            },
    ) {
        Box {
            Column(
                Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    clue.category.uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    valueLabel(clue.round, clue.clueValue),
                    color = Gold,
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                )
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (s.paused) {
                        Text("Paused", color = TextDim, fontSize = 20.sp)
                    } else {
                        Column(
                            Modifier.verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // As on the show, `answer` is the clue that's read out and
                            // `question` is the response.
                            Text(
                                clue.answer,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 30.sp,
                                textAlign = TextAlign.Center,
                            )
                            AnimatedVisibility(visible = s.revealed) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    HorizontalDivider(
                                        color = Gold.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(vertical = 16.dp),
                                    )
                                    Text(
                                        clue.question,
                                        color = Gold,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    when {
                        s.timedOut -> "Time's up: counted as a miss"
                        s.revealed -> "Swipe right if you got it, left if not"
                        s.paused -> ""
                        else -> "Tap the card to reveal"
                    },
                    color = if (s.timedOut) MissRed else TextDim,
                    fontSize = 13.sp,
                )
                Text(
                    listOf(roundLabel(clue.round), airDateLabel(clue.gameDate))
                        .filter { it.isNotEmpty() }
                        .joinToString(" · aired "),
                    color = TextDim,
                    fontSize = 13.sp,
                )
            }
            if (abs(pull) > 0.05f) {
                Text(
                    if (pull > 0) "GOT IT" else "MISS",
                    color = (if (pull > 0) PassGreen else MissRed).copy(alpha = abs(pull)),
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    modifier = Modifier
                        .align(if (pull > 0) Alignment.TopStart else Alignment.TopEnd)
                        .padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun Actions(s: StudyState, vm: StudyViewModel) {
    val tall = Modifier.height(56.dp)
    when {
        !s.revealed -> Button(
            onClick = vm::reveal,
            enabled = !s.paused,
            modifier = tall.fillMaxWidth(),
        ) { Text("Reveal answer", fontWeight = FontWeight.Bold) }

        s.timedOut -> Button(onClick = vm::next, modifier = tall.fillMaxWidth()) {
            Text("Next clue", fontWeight = FontWeight.Bold)
        }

        else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { vm.grade(false) },
                colors = ButtonDefaults.buttonColors(containerColor = MissRed, contentColor = Color.White),
                modifier = tall.weight(1f),
            ) { Text("✗  Miss", fontWeight = FontWeight.Bold) }
            Button(
                onClick = { vm.grade(true) },
                colors = ButtonDefaults.buttonColors(containerColor = PassGreen, contentColor = Color.White),
                modifier = tall.weight(1f),
            ) { Text("✓  Got it", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Message(title: String, body: String, onExit: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(body, color = TextDim)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onExit) { Text("Back to topics") }
    }
}

/** Stops the phone dimming and locking mid-session. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
