import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.kairu.core.Bootstrap.Bootstrap
import com.kairu.core.Statistics.TagQuotaService.TagQuotaStatus
import com.kairu.core.app.KairuApp
import com.kairu.core.persistence.GlobalConfigStore
import com.kairu.core.persistence.PersistencePaths
import com.kairu.core.session.Tag
import com.kairu.core.time.PomodoroTimer
import com.kairu.core.time.StopResult
import com.kairu.core.time.Timer
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

fun main() = application {
    val app = remember { Bootstrap.createFileApp() }
    Window(onCloseRequest = ::exitApplication, title = "Kairu") {
        App(app)
    }
}

private enum class Section(val label: String) {
    FOQUE("Foco"),
    TAGS("Tags"),
    HISTORY("Histórico"),
    CONFIG("Config")
}

private fun fmt(duration: Duration): String {
    val d = if (duration.isNegative) Duration.ZERO else duration
    return String.format("%02d:%02d:%02d", d.toHours(), d.toMinutesPart(), d.toSecondsPart())
}

private fun fmtShort(duration: Duration): String {
    val d = if (duration.isNegative) Duration.ZERO else duration
    return String.format("%02d:%02d", d.toMinutes(), d.seconds % 60)
}

@Composable
fun App(app: KairuApp) {
    var section by remember { mutableStateOf(Section.FOQUE) }
    var tick by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            val timer = app.sessions().getTimer()
            if (timer is PomodoroTimer) {
                try {
                    if (timer.tick() == PomodoroTimer.TickResult.CYCLE_COMPLETE) {
                        app.sessions().stopSession()
                        toast = "Ciclo concluído! Sessão salva."
                    }
                } catch (e: Exception) {
                    toast = e.message
                }
            }
            tick++
            delay(500)
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Row {
                NavigationRail(modifier = Modifier.width(170.dp)) {
                    Column(modifier = Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kairu", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        Section.values().forEach { item ->
                            val active = section == item
                            Text(
                                item.label,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colors.primary else LocalContentColor.current,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { section = item }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                Divider(modifier = Modifier.fillMaxHeight().width(1.dp))

                Column(modifier = Modifier.weight(1f).fillMaxHeight().padding(24.dp)) {
                    toast?.let { msg ->
                        Surface(color = MaterialTheme.colors.primary.copy(alpha = 0.1f), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(msg, modifier = Modifier.weight(1f))
                                TextButton(onClick = { toast = null }) { Text("OK") }
                            }
                        }
                    }

                    when (section) {
                        Section.FOQUE -> FocusScreen(app, tick, onNotify = { toast = it })
                        Section.TAGS -> TagsScreen(app, onNotify = { toast = it })
                        Section.HISTORY -> HistoryScreen(app)
                        Section.CONFIG -> ConfigScreen(app, onNotify = { toast = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusScreen(app: KairuApp, tick: Int, onNotify: (String) -> Unit) {
    val streak = app.context().getAnalytics().getCurrentStreak()
    val quotas = app.quotas().getStatus()

    Column(verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text("Streak: $streak dias", fontWeight = FontWeight.Medium)
            if (quotas.isNotEmpty()) {
                Text("Cotas: " + quotas.take(3).joinToString("  ") { q ->
                    "${q.tag()} " + listOfNotNull(
                        q.dailyQuota()?.let { "D:${q.dailyDone()}/$it" },
                        q.weeklyQuota()?.let { "S:${q.weeklyDone()}/$it" }
                    ).joinToString(" ")
                }, color = MaterialTheme.colors.primary)
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (app.sessions().getCurrentRuntime() == null) {
                NewSessionCard(app, onNotify)
            } else {
                ActiveSessionCard(app, tick, onNotify)
            }
        }
    }
}

@Composable
private fun NewSessionCard(app: KairuApp, onNotify: (String) -> Unit) {
    val tags = app.tags().listAll()
    val suggestion = app.quotas().suggestNext().orElse(null)
    var selectedTag by remember { mutableStateOf(suggestion?.tag() ?: tags.firstOrNull()?.getName() ?: "") }
    var pomodoro by remember { mutableStateOf(false) }

    Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), elevation = 2.dp) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Nova sessão", style = MaterialTheme.typography.h5)

            Text("Tag", fontWeight = FontWeight.Medium)
            if (tags.isEmpty()) {
                Text("Nenhuma tag cadastrada. Crie uma na aba Tags.", color = MaterialTheme.colors.error)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 200.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(tags, key = { it.getName() }) { tag ->
                        val blocked = app.quotas().isBlocked(tag)
                        val selected = selectedTag.equals(tag.getName(), ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTag = tag.getName() }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = { selectedTag = tag.getName() })
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(tag.getName(), color = if (blocked) MaterialTheme.colors.error else LocalContentColor.current)
                                val details = mutableListOf<String>()
                                tag.getDailyQuota()?.let { details.add("diária $it") }
                                tag.getWeeklyQuota()?.let { details.add("semanal $it") }
                                if (details.isNotEmpty()) {
                                    Text(details.joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f))
                                }
                            }
                            if (blocked) {
                                Spacer(Modifier.weight(1f))
                                Text("cota atingida", fontSize = 12.sp, color = MaterialTheme.colors.error)
                            } else if (suggestion?.tag() == tag.getName()) {
                                Spacer(Modifier.weight(1f))
                                Text("sugerida", fontSize = 12.sp, color = MaterialTheme.colors.primary)
                            }
                        }
                    }
                }
            }

            Text("Modo", fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { pomodoro = false }) {
                    RadioButton(selected = !pomodoro, onClick = { pomodoro = false })
                    Text("Clássico")
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { pomodoro = true }) {
                    RadioButton(selected = pomodoro, onClick = { pomodoro = true })
                    Text("Pomodoro (${app.config().current().focusMinutes()}/${app.config().current().shortBreakMinutes()})")
                }
            }

            Button(
                onClick = {
                    try {
                        val tag = app.tags().find(selectedTag).orElse(null)
                        if (tag == null) { onNotify("Escolha uma tag válida."); return@Button }
                        if (app.quotas().isBlocked(tag)) { onNotify("Cota de ${tag.getName()} já atingida."); return@Button }
                        if (pomodoro) app.sessions().startPomodoroSession(tag) else app.sessions().startSession(tag)
                        onNotify("Sessão iniciada em ${tag.getName()}.")
                    } catch (e: Exception) {
                        onNotify(e.message ?: "Erro ao iniciar")
                    }
                },
                enabled = tags.isNotEmpty(),
                modifier = Modifier.align(Alignment.End)
            ) { Text("Iniciar foco") }
        }
    }
}

@Composable
private fun ActiveSessionCard(app: KairuApp, tick: Int, onNotify: (String) -> Unit) {
    val manager = app.sessions()
    val runtime = manager.getCurrentRuntime() ?: return
    val timer = manager.getTimer()
    var confirmStop by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    LaunchedEffect(runtime.getSessionId()) {
        confirmStop = false
        confirmDiscard = false
    }

    Card(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(), elevation = 2.dp) {
        Column(
            modifier = Modifier.padding(32.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text("Tag: ${runtime.getTag().getName()}", fontWeight = FontWeight.Medium, color = MaterialTheme.colors.primary)

            if (timer is PomodoroTimer) {
                val state = timer.getState()
                val isFocus = state == Timer.State.RUNNING
                val phaseDuration = if (isFocus) timer.getConfig().getFocusDuration() else timer.getConfig().getShortBreakDuration()
                val remaining = phaseDuration.minus(Duration.between(timer.getPhaseStart(), Instant.now()))
                val totalCycles = timer.getConfig().getFocusCountPerCycle()

                Text(if (isFocus) "Foco" else "Pausa / Descanso", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text(fmtShort(remaining), fontSize = 64.sp, fontWeight = FontWeight.Bold)
                Text("Ciclos concluídos: ${timer.getFocusCount()} de $totalCycles", fontSize = 13.sp)

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {
                        try {
                            if (isFocus) manager.pauseSession() else manager.resumeSession()
                            onNotify(if (isFocus) "Descanso iniciado." else "Foco retomado.")
                        } catch (e: Exception) { onNotify(e.message ?: "Erro") }
                    }) { Text(if (isFocus) "Pausar (descanso)" else "Voltar ao foco") }

                    OutlinedButton(onClick = {
                        if (state == Timer.State.PAUSED && timer.isBreakWindowActive()) {
                            manager.stopSession()
                            onNotify("Sessão salva.")
                        } else {
                            confirmStop = true
                        }
                    }) { Text("Encerrar") }
                }
            } else {
                val paused = timer?.getState() == Timer.State.PAUSED
                Text(if (paused) "Pausado" else "Focando", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text(fmt(runtime.getDuration()), fontSize = 64.sp, fontWeight = FontWeight.Bold)

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {
                        try {
                            if (paused) manager.resumeSession() else manager.pauseSession()
                        } catch (e: Exception) { onNotify(e.message ?: "Erro") }
                    }) { Text(if (paused) "Retomar" else "Pausar") }

                    OutlinedButton(onClick = {
                        val res = manager.stopSession()
                        when (res) {
                            StopResult.TOO_SHORT -> confirmDiscard = true
                            StopResult.SUCCESS -> onNotify("Sessão salva!")
                            else -> onNotify("Resultado: $res")
                        }
                    }) { Text("Encerrar") }
                }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Sessão muito curta") },
            text = { Text("Esta sessão não atingiu o tempo mínimo (${app.config().current().minSessionMinutes()} min) e não será salva. Descartar?") },
            confirmButton = {
                TextButton(onClick = {
                    manager.cancelSession()
                    confirmDiscard = false
                    onNotify("Sessão descartada.")
                }) { Text("Descartar") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Continuar sessão") } }
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Encerrar sessão?") },
            text = { Text("Você focou por ${runtime.getDuration().toMinutes()} minutos. Deseja encerrar e salvar agora?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    val res = manager.stopSession()
                    if (res == StopResult.SUCCESS) onNotify("Sessão salva!")
                    else if (res == StopResult.TOO_SHORT) confirmDiscard = true
                    else onNotify("Resultado: $res")
                }) { Text("Encerrar e salvar") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun TagsScreen(app: KairuApp, onNotify: (String) -> Unit) {
    var newTag by remember { mutableStateOf("") }
    val tags = app.tags().listAll()
    val statusMap = app.quotas().getStatus().associateBy { it.tag() }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxSize()) {
        Text("Tags e cotas", style = MaterialTheme.typography.h5)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = newTag, onValueChange = { newTag = it }, label = { Text("Nova tag") })
            Button(onClick = {
                try {
                    app.tags().create(newTag)
                    newTag = ""
                    onNotify("Tag criada.")
                } catch (e: Exception) {
                    onNotify("Nome de tag inválido.")
                }
            }) { Text("Adicionar") }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(tags, key = { it.getName() }) { tag ->
                TagCard(app, tag, statusMap[tag.getName()], onNotify)
            }
        }
    }
}

@Composable
private fun TagCard(app: KairuApp, tag: Tag, status: TagQuotaStatus?, onNotify: (String) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), elevation = 1.dp) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(tag.getName(), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                TextButton(onClick = {
                    try { app.tags().delete(tag.getName()); onNotify("Tag removida.") } catch (e: Exception) { onNotify("Erro ao remover") }
                }) { Text("Excluir", color = MaterialTheme.colors.error) }
            }
            QuotaRow("Diária", tag.getDailyQuota(), status?.dailyDone() ?: 0) { delta ->
                val next = nextQuota(tag.getDailyQuota(), delta)
                app.tags().setDailyQuota(tag.getName(), next)
                onNotify("Cota diária atualizada.")
            }
            QuotaRow("Semanal", tag.getWeeklyQuota(), status?.weeklyDone() ?: 0) { delta ->
                val next = nextQuota(tag.getWeeklyQuota(), delta)
                app.tags().setWeeklyQuota(tag.getName(), next)
                onNotify("Cota semanal atualizada.")
            }
        }
    }
}

@Composable
private fun QuotaRow(label: String, quota: Int?, done: Int, onDelta: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label:", modifier = Modifier.width(80.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (quota != null) {
                LinearProgressIndicator(progress = (done.toFloat() / quota).coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
                Text("$done de $quota sessões", fontSize = 12.sp)
            } else {
                Text("Sem cota", fontSize = 12.sp, color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f))
            }
        }
        OutlinedButton(onClick = { onDelta(1) }, modifier = Modifier.height(32.dp)) { Text("+1") }
        OutlinedButton(onClick = { onDelta(-1) }, modifier = Modifier.height(32.dp)) { Text("−1") }
    }
}

private fun nextQuota(current: Int?, delta: Int): Int? {
    val next = (current ?: 0) + delta
    return if (next <= 0) null else next
}

@Composable
private fun HistoryScreen(app: KairuApp) {
    val sessions = app.sessionRepository().findAll().sortedByDescending { it.getStartedAt() }
    val formatter = DateTimeFormatter.ofPattern("dd/MM HH:mm")
    val zone: ZoneId = app.context().getConfig()?.zoneId() ?: ZoneId.systemDefault()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
        Text("Histórico (${sessions.size})", style = MaterialTheme.typography.h5)
        if (sessions.isEmpty()) {
            Text("Nenhuma sessão salva ainda.", color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(sessions) { s ->
                Card(modifier = Modifier.fillMaxWidth(), elevation = 1.dp) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(s.getTag()?.getName() ?: "Sem tag", fontWeight = FontWeight.Medium)
                        Text(s.getStartedAt().atZone(zone).format(formatter))
                        Text("${s.getTotalDuration().toMinutes()} min")
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigScreen(app: KairuApp, onNotify: (String) -> Unit) {
    val initial = app.config().current()
    var dailyGoal by remember(initial) { mutableStateOf(initial.dailyGoal().toString()) }
    var timezone by remember(initial) { mutableStateOf(initial.timezone()) }
    var focusMinutes by remember(initial) { mutableStateOf(initial.focusMinutes().toString()) }
    var shortBreakMinutes by remember(initial) { mutableStateOf(initial.shortBreakMinutes().toString()) }
    var focusCountPerCycle by remember(initial) { mutableStateOf(initial.focusCountPerCycle().toString()) }
    var minSessionMinutes by remember(initial) { mutableStateOf(initial.minSessionMinutes().toString()) }
    var luaDir by remember(initial) { mutableStateOf(initial.luaDir()) }
    val globalStore = remember { GlobalConfigStore(PersistencePaths.globalConfigFile()) }
    var dataDir by remember { mutableStateOf(globalStore.getOrCreateDataDir().toString()) }

    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Configurações", style = MaterialTheme.typography.h5)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(value = dailyGoal, onValueChange = { dailyGoal = it }, label = { Text("Meta diária (streak)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = minSessionMinutes, onValueChange = { minSessionMinutes = it }, label = { Text("Sessão mínima (min)") }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(value = focusMinutes, onValueChange = { focusMinutes = it }, label = { Text("Foco (min)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = shortBreakMinutes, onValueChange = { shortBreakMinutes = it }, label = { Text("Pausa curta (min)") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = focusCountPerCycle, onValueChange = { focusCountPerCycle = it }, label = { Text("Focos por ciclo") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = timezone, onValueChange = { timezone = it }, label = { Text("Timezone (IANA)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = luaDir, onValueChange = { luaDir = it }, label = { Text("Pasta de mods Lua") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = dataDir, onValueChange = { dataDir = it }, label = { Text("Pasta de dados global (requer reinício; não migra dados)") }, modifier = Modifier.fillMaxWidth())

        Button(onClick = {
            if (app.sessions().getCurrentRuntime() != null) {
                onNotify("Vai estudar, FOCO!!! Encerre a sessão antes de editar a config.")
                return@Button
            }
            try {
                app.config().updateDailyGoal(dailyGoal.toInt())
                app.config().updateTimezone(timezone)
                app.config().updateFocusMinutes(focusMinutes.toInt())
                app.config().updateShortBreakMinutes(shortBreakMinutes.toInt())
                app.config().updateFocusCountPerCycle(focusCountPerCycle.toInt())
                app.config().updateMinSessionMinutes(minSessionMinutes.toInt())
                app.config().updateLuaDir(luaDir)
                globalStore.updateDataDir(dataDir)
                onNotify("Config salva. Reinicie o app para aplicar timer/meta/timezone/pasta.")
            } catch (e: Exception) {
                onNotify("Verifique os valores numéricos e campos: ${e.message}")
            }
        }) { Text("Salvar configurações") }
    }
}
