package org.ctc.camera.fragments

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.ctc.camera.CaptureClock
import kotlinx.coroutines.delay
import java.util.UUID

sealed class CountDownState {
    object Idle : CountDownState()
    data class Running(val time: Long, val sceneId: UUID) : CountDownState()
    object Cancelled : CountDownState()
    object Completed : CountDownState()
}

@Composable
fun CountDownTimerUI(
    modifier: Modifier = Modifier,
    countDownState: CountDownState,
    intervalMs: Long = 50L,
    leadTimeMs: Long,
    showFormat: (remainingMs: Long) -> String = { "%.0f".format(it / 1000.0) },
    textStyle: TextStyle = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 100.sp,
        color = Color.White
    ),
    onStateChange: (CountDownState) -> Unit,
    onCountDownCompleted: (sceneId: UUID, targetTime: Long) -> Unit
) {
    var timeLeftMs by remember { mutableStateOf(0L) }

    LaunchedEffect(countDownState) {
        when (countDownState) {
            is CountDownState.Running -> {
                val targetTime = countDownState.time
                while (true) {
                    val now = CaptureClock.now()
                    timeLeftMs = targetTime - now - leadTimeMs
                    if (timeLeftMs <= 0) break
                    delay(minOf(intervalMs, timeLeftMs))
                }
                timeLeftMs = 0
                onStateChange(CountDownState.Completed)
                onCountDownCompleted(countDownState.sceneId, targetTime)
            }
            is CountDownState.Cancelled -> {
                onStateChange(CountDownState.Idle)
            }
            else -> {}
        }
    }

    if (countDownState is CountDownState.Running) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = showFormat(timeLeftMs),
                style = textStyle
            )
        }
    }
}
