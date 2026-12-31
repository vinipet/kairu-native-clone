import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairu.core.app.KairuApp
import com.kairu.core.time.StopResult

@Composable
internal fun FocusModeScreen(
    app: KairuApp,
    refreshKey: Int,
    onExitFocus: () -> Unit
) {
    var localTick by remember { mutableStateOf(0) }
    var exitRequested by remember { mutableStateOf(false) }
    val requestExit = {
        if (!exitRequested) {
            exitRequested = true
            onExitFocus()
        }
    }
    val manager = app.sessions()
    val activeSnapshot = remember(refreshKey, localTick) { app.currentSession().orElse(null) }

    if (activeSnapshot == null) {
        LaunchedEffect(Unit) { requestExit() }
        Box(modifier = Modifier.fillMaxSize().background(KairuBg))
        return
    }

    val isPomodoro = activeSnapshot.pomodoro()
    val isPaused = activeSnapshot.paused()
    val elapsedSeconds = activeSnapshot.duration().seconds
    val focusSeconds = app.config().current().focusMinutes() * 60L
    val shownSeconds = if (isPomodoro) (focusSeconds - elapsedSeconds).coerceAtLeast(0L) else elapsedSeconds
    var confirmDiscard by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize().background(KairuBg),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(activeSnapshot.tag(), color = KairuMuted, fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            Text(fmtHMS(shownSeconds), color = KairuText, fontSize = 112.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
            if (isPaused) {
                Text("Pausado", color = KairuMuted, fontSize = 13.sp)
                Spacer(Modifier.height(22.dp))
            } else {
                Spacer(Modifier.height(36.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                if (!isPomodoro) {
                    TextButton(onClick = {
                        try {
                            if (isPaused) manager.resumeSession() else manager.pauseSession()
                            localTick++
                        } catch (_: Exception) {
                        }
                    }) {
                        Text(if (isPaused) "Retomar" else "Pausar", color = KairuSubtext, fontSize = 13.sp)
                    }
                }
                TextButton(onClick = {
                    try {
                        when (manager.stopSession()) {
                            StopResult.SUCCESS -> {
                                localTick++
                                requestExit()
                            }
                            StopResult.TOO_SHORT -> confirmDiscard = true
                            else -> Unit
                        }
                    } catch (_: Exception) {
                    }
                }) {
                    Text("Encerrar", color = KairuMuted, fontSize = 13.sp)
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            backgroundColor = KairuSurface,
            contentColor = KairuText,
            title = { Text("Sessão muito curta") },
            text = { Text("Não atingiu o mínimo de ${app.config().current().minSessionMinutes()} min e não será salva. Descartar?") },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        manager.cancelSession()
                        confirmDiscard = false
                        localTick++
                        requestExit()
                    } catch (_: Exception) {
                        confirmDiscard = false
                    }
                }) { Text("Descartar", color = KairuOrange) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Continuar", color = KairuCyan) }
            }
        )
    }
}
