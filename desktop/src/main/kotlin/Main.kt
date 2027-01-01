@file:JvmName("PO4")

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Divider
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.darkColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.kairu.core.Bootstrap.Bootstrap
import com.kairu.core.app.KairuApp
import com.kairu.core.app.SessionSnapshot
import com.kairu.core.persistence.GlobalConfigStore
import com.kairu.core.persistence.PersistencePaths
import com.kairu.core.session.Session
import com.kairu.core.session.Tag
import com.kairu.core.user.UserStore
import java.awt.Frame
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import javax.swing.SwingUtilities
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.system.exitProcess
import kotlinx.coroutines.delay

internal val KairuBg = Color(0xFF1E1E2E)
internal val KairuMantle = Color(0xFF181825)
internal val KairuSurface = Color(0xFF313244)
internal val KairuBorder = Color(0xFF3B3D52)
internal val KairuText = Color(0xFFD3D9E8)
internal val KairuSubtext = Color(0xFF9399B2)
internal val KairuMuted = Color(0xFF6C7086)
internal val KairuCyan = Color(0xFF89DCEB)
internal val KairuBlue = Color(0xFF7BA7D7)
internal val KairuOrange = Color(0xFFD08770)
internal val KairuGreen = Color(0xFFA3BE8C)

internal val HeatmapColors = listOf(
    Color(0xFF262837),
    Color(0xFF1E6823),
    Color(0xFF2A7B2C),
    Color(0xFF44A340),
    Color(0xFF5CAE4C)
)

private val KairuColors = darkColors(
    primary = KairuCyan,
    secondary = KairuBlue,
    background = KairuBg,
    surface = KairuSurface,
    onPrimary = KairuMantle,
    onSecondary = KairuMantle,
    onBackground = KairuText,
    onSurface = KairuText,
    error = KairuOrange,
    onError = KairuMantle
)

private const val APP_WINDOW_TITLE = "PO4"

private var instanceLockChannel: FileChannel? = null
private var instanceLock: FileLock? = null
private var focusServerSocket: ServerSocket? = null
private var focusWindowCallback: (() -> Unit)? = null

private fun acquireInstanceLock(): Boolean {
    val lockPath = PersistencePaths.dataDir().resolve("desktop.lock")
    try {
        Files.createDirectories(lockPath.parent)
        val channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE)
        val lock = try {
            channel.tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        }
        if (lock == null) {
            channel.close()
            return false
        }
        instanceLockChannel = channel
        instanceLock = lock
        return true
    } catch (e: IOException) {
        System.err.println("Aviso: nao foi possivel criar lock de instancia (${e.message}); iniciando mesmo assim.")
        return true
    }
}

private fun notifyRunningInstance(): Boolean {
    val portFile = PersistencePaths.dataDir().resolve("desktop.port")
    repeat(4) { attempt ->
        try {
            val port = Files.readString(portFile, StandardCharsets.UTF_8).trim().toInt()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 800)
                socket.soTimeout = 800
                val out = socket.getOutputStream()
                out.write("show\n".toByteArray(StandardCharsets.UTF_8))
                out.flush()
                socket.getInputStream().read()
            }
            return true
        } catch (_: Exception) {
            if (attempt < 3) Thread.sleep(150)
        }
    }
    return false
}

private fun startFocusServer() {
    try {
        val portFile = PersistencePaths.dataDir().resolve("desktop.port")
        val server = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
        }
        focusServerSocket = server
        Files.writeString(portFile, server.localPort.toString(), StandardCharsets.UTF_8)
        Runtime.getRuntime().addShutdownHook(Thread {
            runCatching { Files.deleteIfExists(portFile) }
            runCatching { server.close() }
        })
        Thread({
            while (!server.isClosed) {
                try {
                    server.accept().use { client ->
                        client.soTimeout = 2000
                        val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
                        if (reader.readLine() == "show") {
                            SwingUtilities.invokeLater { focusWindowCallback?.invoke() }
                            val out = client.getOutputStream()
                            out.write(1)
                            out.flush()
                        }
                    }
                } catch (_: IOException) {
                    if (server.isClosed) break
                }
            }
        }, "po4-focus-listener").apply {
            isDaemon = true
            start()
        }
    } catch (e: IOException) {
        System.err.println("Aviso: nao foi possivel abrir canal local de foco (${e.message}).")
    }
}

fun main() {
    if (!acquireInstanceLock()) {
        if (notifyRunningInstance()) {
            println("PO4 ja esta aberto para este ambiente; trazendo a janela para frente.")
        } else {
            println("PO4 ja esta aberto para este ambiente; instancia duplicada encerrada.")
        }
        exitProcess(0)
    }
    startFocusServer()
    application {
        val app = remember { Bootstrap.createFileApp() }
        val windowState = rememberWindowState(width = 1100.dp, height = 860.dp)
        Window(
            onCloseRequest = ::exitApplication,
            title = APP_WINDOW_TITLE,
            icon = painterResource("icon.png"),
            state = windowState
        ) {
            SideEffect {
                focusWindowCallback = {
                    windowState.isMinimized = false
                    val target = Frame.getFrames().firstOrNull { it.isDisplayable && it.title == APP_WINDOW_TITLE }
                        ?: Frame.getFrames().firstOrNull { it.isDisplayable }
                    target?.let { w ->
                        w.isVisible = true
                        w.extendedState = w.extendedState and Frame.ICONIFIED.inv()
                        w.toFront()
                        w.requestFocus()
                    }
                }
            }
            MaterialTheme(colors = KairuColors) {
                Surface(modifier = Modifier.fillMaxSize(), color = KairuBg) {
                    App(app, onExit = ::exitApplication)
                }
            }
        }
    }
}

internal enum class Section(val label: String) {
    FOQUE("Foco"),
    TAGS("Tags"),
    HISTORY("Histórico"),
    STATS("Estatísticas"),
    CONFIG("Config")
}

internal fun fmtHMS(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%02d:%02d", m, sec)
}

internal fun fmtMinPt(minutes: Long): String {
    if (minutes < 60) return "${minutes} min"
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0L) "${h}h" else "${h}h ${m}min"
}

@Composable
internal fun AnkiButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(4.dp),
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            backgroundColor = if (primary) KairuCyan else KairuSurface,
            contentColor = if (primary) KairuMantle else KairuText,
            disabledBackgroundColor = KairuMantle,
            disabledContentColor = KairuMuted
        )
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun AnkiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 13.sp) },
        singleLine = true,
        modifier = modifier,
        colors = TextFieldDefaults.outlinedTextFieldColors(
            textColor = KairuText,
            cursorColor = KairuCyan,
            focusedBorderColor = KairuCyan,
            unfocusedBorderColor = KairuBorder,
            backgroundColor = KairuMantle,
            focusedLabelColor = KairuCyan,
            unfocusedLabelColor = KairuSubtext
        )
    )
}

@Composable
fun App(app: KairuApp, onExit: () -> Unit) {
    var section by remember { mutableStateOf(Section.FOQUE) }
    var refreshKey by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<String?>(null) }
    var showCreateTag by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var inFocusMode by remember { mutableStateOf(false) }
    var focusPomodoro by remember { mutableStateOf(true) }

    val refresh: () -> Unit = { refreshKey++ }
    val notify: (String) -> Unit = { toast = it }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            refreshKey++
        }
    }

    val profileName = remember {
        runCatching { UserStore().getActiveUser().name() }.getOrDefault("local")
    }

    Column(modifier = Modifier.fillMaxSize().background(KairuBg)) {
        if (inFocusMode) {
            FocusModeScreen(
                app = app,
                refreshKey = refreshKey,
                onExitFocus = {
                    inFocusMode = false
                    section = Section.FOQUE
                    refresh()
                }
            )
            return@Column
        }
        TopMenuBar(
            profileName = profileName,
            onSelectSection = { section = it },
            onCreateTag = { showCreateTag = true },
            onAbout = { showAbout = true },
            onExit = onExit
        )
        ToolbarBar(
            current = section,
            onSelect = { section = it },
            onAdd = { showCreateTag = true },
            onSync = { notify("Sync remoto ainda não disponível. Dados salvos localmente neste dispositivo.") }
        )
        Divider(color = KairuBorder, thickness = 1.dp)

        toast?.let { msg ->
            Row(
                modifier = Modifier.fillMaxWidth().background(KairuSurface).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(msg, color = KairuText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { toast = null }) { Text("Fechar", color = KairuCyan, fontSize = 12.sp) }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (section) {
                Section.FOQUE -> FocusOverviewScreen(
                    app = app,
                    refreshKey = refreshKey,
                    pomodoroMode = focusPomodoro,
                    onPomodoroModeChange = { focusPomodoro = it },
                    onStartFocus = { tagName ->
                        try {
                            if (app.currentSession().isEmpty) {
                                val tag = app.tags().find(tagName).orElse(null)
                                if (tag == null) {
                                    notify("Tag '$tagName' não encontrada.")
                                    return@FocusOverviewScreen
                                }
                                if (focusPomodoro) app.sessions().startPomodoroSession(tag)
                                else app.sessions().startSession(tag)
                            }
                            refresh()
                            inFocusMode = true
                        } catch (e: Exception) {
                            notify(e.message ?: "Erro ao iniciar sessão.")
                        }
                    }
                )
                Section.TAGS -> TagsScreen(app, refreshKey, onNotify = notify, onRefresh = refresh)
                Section.HISTORY -> HistoryScreen(app, refreshKey)
                Section.STATS -> StatsScreen(app, refreshKey, onOpenFocus = { section = Section.FOQUE })
                Section.CONFIG -> ConfigScreen(app, onNotify = notify, onRefresh = refresh)
            }
        }

        Divider(color = KairuBorder, thickness = 1.dp)
        BottomActionBar(
            onCreateTag = { showCreateTag = true },
            onManageTags = { section = Section.TAGS },
            onConfig = { section = Section.CONFIG }
        )
    }

    if (showCreateTag) {
        CreateTagDialog(
            onDismiss = { showCreateTag = false },
            onCreate = { name, dailyQuota, weeklyQuota ->
                try {
                    val created = app.tags().create(name)
                    if (dailyQuota != null) app.tags().setDailyQuota(created.getName(), dailyQuota)
                    if (weeklyQuota != null) app.tags().setWeeklyQuota(created.getName(), weeklyQuota)
                    showCreateTag = false
                    refresh()
                    notify("Tag '${created.getName()}' criada.")
                } catch (e: Exception) {
                    notify(e.message ?: "Erro ao criar tag.")
                }
            }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            backgroundColor = KairuSurface,
            contentColor = KairuText,
            text = { Text("MANDA MSG PO PET PORRA", color = KairuText, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Fechar", color = KairuSubtext, fontSize = 12.sp) } }
        )
    }
}

@Composable
private fun TopMenuBar(
    profileName: String,
    onSelectSection: (Section) -> Unit,
    onCreateTag: () -> Unit,
    onAbout: () -> Unit,
    onExit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(KairuMantle).height(28.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MenuDropdown("Arquivo", listOf("Sair" to onExit))
        MenuDropdown("Editar", listOf(
            "Nova tag" to onCreateTag,
            "Gerenciar tags" to { onSelectSection(Section.TAGS) }
        ))
        MenuDropdown("Visualizar", listOf(
            "Foco" to { onSelectSection(Section.FOQUE) },
            "Histórico" to { onSelectSection(Section.HISTORY) },
            "Estatísticas" to { onSelectSection(Section.STATS) },
            "Configurações" to { onSelectSection(Section.CONFIG) }
        ))
        MenuDropdown("Ferramentas", listOf("Configurações" to { onSelectSection(Section.CONFIG) }))
        Text("Ajuda", color = KairuText, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onAbout).padding(horizontal = 8.dp))
        Spacer(Modifier.width(6.dp))
        Text("|", color = KairuMuted, fontSize = 13.sp)
        Spacer(Modifier.width(10.dp))
        Text("Perfil: $profileName", color = KairuSubtext, fontSize = 12.sp)
    }
}

@Composable
private fun MenuDropdown(label: String, items: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            label,
            color = if (open) KairuCyan else KairuText,
            fontSize = 13.sp,
            modifier = Modifier.clickable { open = true }.padding(horizontal = 8.dp)
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(KairuSurface)
        ) {
            items.forEach { (title, action) ->
                DropdownMenuItem(onClick = {
                    open = false
                    action()
                }) {
                    Text(title, color = KairuText, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ToolbarBar(current: Section, onSelect: (Section) -> Unit, onAdd: () -> Unit, onSync: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(KairuMantle).height(46.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarItem("Foco", active = current == Section.FOQUE) { onSelect(Section.FOQUE) }
        ToolbarItem("Adicionar", active = false) { onAdd() }
        ToolbarItem("Histórico", active = current == Section.HISTORY) { onSelect(Section.HISTORY) }
        ToolbarItem("Estatísticas", active = current == Section.STATS) { onSelect(Section.STATS) }
        ToolbarItem("Sincronizar", active = false, accent = KairuCyan) { onSync() }
        ToolbarItem("Tags", active = current == Section.TAGS) { onSelect(Section.TAGS) }
    }
}

@Composable
private fun ToolbarItem(label: String, active: Boolean, accent: Color = KairuCyan, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) accent else KairuText,
        fontSize = 14.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .background(if (active) KairuSurface else Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun BottomActionBar(onCreateTag: () -> Unit, onManageTags: () -> Unit, onConfig: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(KairuBg).padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnkiButton("CRIAR TAG", modifier = Modifier.width(150.dp), onClick = onCreateTag)
        Spacer(Modifier.width(28.dp))
        AnkiButton("GERENCIAR TAGS", modifier = Modifier.width(170.dp), onClick = onManageTags)
        Spacer(Modifier.width(28.dp))
        AnkiButton("CONFIGURAÇÕES", modifier = Modifier.width(160.dp), onClick = onConfig)
    }
}

@Composable
private fun CreateTagDialog(onDismiss: () -> Unit, onCreate: (String, Int?, Int?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var dailyQuota by remember { mutableStateOf("") }
    var weeklyQuota by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        backgroundColor = KairuSurface,
        contentColor = KairuText,
        title = { Text("Criar tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnkiTextField(name, { name = it }, "Nome da tag", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnkiTextField(dailyQuota, { dailyQuota = it.filter(Char::isDigit) }, "Cota diária (opcional)", Modifier.weight(1f))
                    AnkiTextField(weeklyQuota, { weeklyQuota = it.filter(Char::isDigit) }, "Cota semanal (opcional)", Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name, dailyQuota.toIntOrNull(), weeklyQuota.toIntOrNull()) }) {
                Text("Criar", color = KairuCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = KairuSubtext) }
        }
    )
}

private class TagRowInfo(
    val name: String,
    val todaySeconds: Long,
    val dailyQuota: Int?,
    val dailyDone: Int,
    val weeklyQuota: Int?,
    val weeklyDone: Int,
    val blocked: Boolean,
    val suggested: Boolean
)

internal class OverviewStats(
    val todaySeconds: Long,
    val todaySessions: Int,
    val dailyAverageMinutes: Long,
    val daysLearnedPercent: Int,
    val longestStreak: Int,
    val currentStreak: Int,
    val minutesByDay: Map<LocalDate, Long>
)

internal fun buildOverviewStats(sessions: List<Session>, zone: ZoneId, dailyGoal: Int, currentStreak: Int): OverviewStats {
    val today = LocalDate.now(zone)
    val secondsByDay = HashMap<LocalDate, Long>()
    val countByDay = HashMap<LocalDate, Int>()
    for (s in sessions) {
        val d = s.getStartedAt().atZone(zone).toLocalDate()
        secondsByDay.merge(d, s.getTotalDuration().seconds, Long::plus)
        countByDay.merge(d, 1, Int::plus)
    }

    fun goalMet(day: LocalDate): Boolean {
        val secs = secondsByDay[day] ?: 0L
        val count = countByDay[day] ?: 0
        return secs >= dailyGoal * 3600L || count >= dailyGoal
    }

    var todaySeconds = 0L
    var todaySessions = 0
    for (s in sessions) {
        if (s.getStartedAt().atZone(zone).toLocalDate() == today) {
            todaySeconds += s.getTotalDuration().seconds
            todaySessions++
        }
    }

    val windowDays = 365L
    var last365Minutes = 0L
    var daysLearned = 0L
    for (i in 0 until windowDays) {
        val secs = secondsByDay[today.minusDays(i)] ?: 0L
        last365Minutes += secs / 60
        if (secs > 0) daysLearned++
    }

    var longest = 0
    var run = 0
    var computedCurrent = 0
    var curCursor = if (goalMet(today)) today else today.minusDays(1)
    while (goalMet(curCursor)) {
        computedCurrent++
        curCursor = curCursor.minusDays(1)
    }
    val firstDay = sessions.minOfOrNull { it.getStartedAt().atZone(zone).toLocalDate() } ?: today
    var cursor = firstDay
    while (!cursor.isAfter(today)) {
        if (goalMet(cursor)) {
            run++
            if (run > longest) longest = run
        } else {
            run = 0
        }
        cursor = cursor.plusDays(1)
    }

    val minutesByDay = HashMap<LocalDate, Long>()
    for ((k, v) in secondsByDay) minutesByDay[k] = v / 60

    return OverviewStats(
        todaySeconds = todaySeconds,
        todaySessions = todaySessions,
        dailyAverageMinutes = last365Minutes / windowDays,
        daysLearnedPercent = ((daysLearned * 100) / windowDays).toInt(),
        longestStreak = longest,
        currentStreak = computedCurrent,
        minutesByDay = minutesByDay
    )
}

@Composable
internal fun goalMetForDay(seconds: Long, sessionCount: Int, dailyGoal: Int): Boolean {
    return seconds >= dailyGoal * 3600L || sessionCount >= dailyGoal
}

@Composable
private fun FocusOverviewScreen(
    app: KairuApp,
    refreshKey: Int,
    pomodoroMode: Boolean,
    onPomodoroModeChange: (Boolean) -> Unit,
    onStartFocus: (String) -> Unit
) {
    val config = app.config().current()
    val zone = config.zoneId()
    val tags = remember(refreshKey) { app.tags().listAll() }
    val sessions = remember(refreshKey) { app.sessionRepository().findAll() }
    val today = LocalDate.now(zone)
    var selectedYear by remember { mutableStateOf(today.year) }
    val monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

    val rows = remember(refreshKey) {
        val statusByTag = app.quotas().getStatus().associateBy { it.tag() }
        val suggestedName = app.quotas().suggestNext().map { it.tag() }.orElse(null)
        tags.map { tag ->
            val name = tag.getName()
            var todaySecs = 0L
            var todayCount = 0
            var weekCount = 0
            for (s in sessions) {
                if (s.getTag().getName() != name) continue
                val d = s.getStartedAt().atZone(zone).toLocalDate()
                if (d == today) {
                    todaySecs += s.getTotalDuration().seconds
                    todayCount++
                }
                if (!d.isBefore(monday) && d.isBefore(monday.plusDays(7))) {
                    weekCount++
                }
            }
            val st = statusByTag[name]
            TagRowInfo(
                name = name,
                todaySeconds = todaySecs,
                dailyQuota = tag.getDailyQuota(),
                dailyDone = st?.dailyDone() ?: todayCount,
                weeklyQuota = tag.getWeeklyQuota(),
                weeklyDone = st?.weeklyDone() ?: weekCount,
                blocked = st?.isBlocked() ?: false,
                suggested = name == suggestedName
            )
        }
    }

    val overviewStats = remember(refreshKey) {
        buildOverviewStats(sessions, zone, config.dailyGoal(), 0)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 960.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Clique em uma tag para iniciar o foco.", color = KairuMuted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))

            TagDeckTable(rows = rows) { name -> onStartFocus(name) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimerModeChip("Pomodoro", selected = pomodoroMode) { onPomodoroModeChange(true) }
                Spacer(Modifier.width(8.dp))
                TimerModeChip("Clássico", selected = !pomodoroMode) { onPomodoroModeChange(false) }
            }

            val avgSecPerSession = if (overviewStats.todaySessions > 0) overviewStats.todaySeconds / overviewStats.todaySessions else 0L
            Text(
                text = "Estudado hoje: ${fmtMinPt(overviewStats.todaySeconds / 60)} em ${overviewStats.todaySessions} sessões (${fmtHMS(avgSecPerSession)}/sessão)",
                color = KairuText,
                fontSize = 14.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            HeatmapCalendar(
                minutesByDay = overviewStats.minutesByDay,
                selectedYear = selectedYear,
                currentYear = today.year,
                onYearChange = { selectedYear = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Média diária: ${overviewStats.dailyAverageMinutes} min", color = KairuSubtext, fontSize = 12.sp)
                Text("  |  ", color = KairuMuted, fontSize = 12.sp)
                Text("Dias estudados: ${overviewStats.daysLearnedPercent}%", color = KairuSubtext, fontSize = 12.sp)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Maior sequência: ${overviewStats.longestStreak} dias", color = KairuSubtext, fontSize = 12.sp)
                Text("  |  ", color = KairuMuted, fontSize = 12.sp)
                Text("Sequência atual: ${overviewStats.currentStreak} dias", color = KairuCyan, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun TimerModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) KairuCyan else KairuSubtext,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .background(if (selected) KairuSurface else Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun TagDeckTable(
    rows: List<TagRowInfo>,
    onSelect: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().background(KairuMantle).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tag", color = KairuSubtext, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text("Hoje", color = KairuBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(84.dp))
            Text("Cota diária", color = KairuBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(110.dp))
            Text("Cota semanal", color = KairuBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(118.dp))
        }

        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().background(KairuMantle).padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Nenhuma tag ainda. Clique em Adicionar ou CRIAR TAG.", color = KairuMuted, fontSize = 13.sp)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .background(KairuMantle)
            ) {
                rows.forEach { row ->
                    val interactionSource = remember { MutableInteractionSource() }
                    val hovered by interactionSource.collectIsHoveredAsState()
                    val rowBg = when {
                        hovered -> KairuSurface
                        row.suggested -> Color(0xFF253248)
                        else -> Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .hoverable(interactionSource)
                            .background(rowBg)
                            .clickable { onSelect(row.name) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            row.name,
                            color = when {
                                row.blocked -> KairuMuted
                                row.suggested -> KairuCyan
                                else -> KairuText
                            },
                            fontSize = 14.sp,
                            fontWeight = if (row.suggested) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            fmtMinPt(row.todaySeconds / 60),
                            color = if (row.blocked) KairuMuted else KairuText,
                            fontSize = 14.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(84.dp)
                        )
                        Text(
                            text = if (row.dailyQuota == null) "—" else "${row.dailyDone}/${row.dailyQuota}",
                            color = when {
                                row.blocked -> KairuMuted
                                row.dailyQuota != null && row.dailyDone >= row.dailyQuota -> KairuGreen
                                else -> KairuText
                            },
                            fontSize = 14.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(110.dp)
                        )
                        Text(
                            text = if (row.weeklyQuota == null) "—" else "${row.weeklyDone}/${row.weeklyQuota}",
                            color = when {
                                row.blocked -> KairuMuted
                                row.weeklyQuota != null && row.weeklyDone >= row.weeklyQuota -> KairuGreen
                                else -> KairuText
                            },
                            fontSize = 14.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(118.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapCalendar(
    minutesByDay: Map<LocalDate, Long>,
    selectedYear: Int,
    currentYear: Int,
    onYearChange: (Int) -> Unit
) {
    val yearStart = LocalDate.of(selectedYear, 1, 1)
    val yearEnd = LocalDate.of(selectedYear, 12, 31)
    val startAligned = yearStart.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val totalSpanDays = java.time.temporal.ChronoUnit.DAYS.between(startAligned, yearEnd).toInt() + 1
    val weeks = (totalSpanDays + 6) / 7
    val hmCellSize = 10.dp
    val hmGap = 6.dp

    val monthStartCols = (1..12).associateWith { m ->
        val firstOfMonth = LocalDate.of(selectedYear, m, 1)
        val daysFromStart = java.time.temporal.ChronoUnit.DAYS.between(startAligned, firstOfMonth).toInt()
        (daysFromStart / 7).coerceIn(0, weeks - 1)
    }

    Column(
        modifier = Modifier.fillMaxWidth().background(KairuBg).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(selectedYear.toString(), color = KairuText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            YearNavButtons(selectedYear = selectedYear, currentYear = currentYear, onYearChange = onYearChange)
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val gridContent: @Composable () -> Unit = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(hmGap), modifier = Modifier.height(16.dp)) {
                        for (w in 0 until weeks) {
                            val monthForCol = monthStartCols.entries.firstOrNull { it.value == w }?.key
                            Box(modifier = Modifier.width(hmCellSize)) {
                                if (monthForCol != null) {
                                    Text(
                                        MonthShortLabels[monthForCol - 1],
                                        color = KairuBlue,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(hmGap)) {
                        for (w in 0 until weeks) {
                            Column(verticalArrangement = Arrangement.spacedBy(hmGap)) {
                                for (d in 0 until 7) {
                                    val date = startAligned.plusDays((w * 7 + d).toLong())
                                    val outsideYear = date.year != selectedYear
                                    val minutes = if (outsideYear) 0L else (minutesByDay[date] ?: 0L)
                                    val level = when {
                                        outsideYear || minutes == 0L -> 0
                                        minutes < 30 -> 1
                                        minutes < 60 -> 2
                                        minutes < 120 -> 3
                                        else -> 4
                                    }
                                    HeatmapDayCell(
                                        date = date,
                                        minutes = minutes,
                                        cellColor = HeatmapColors[level],
                                        cellSize = hmCellSize,
                                        empty = outsideYear
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val neededWidth = (weeks * hmCellSize.value + (weeks - 1) * hmGap.value).dp
            if (maxWidth >= neededWidth) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    gridContent()
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    gridContent()
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("menos", color = KairuMuted, fontSize = 11.sp)
                Spacer(Modifier.width(3.dp))
                HeatmapColors.forEach { c ->
                    Box(modifier = Modifier.size(10.dp).background(c, RoundedCornerShape(2.dp)))
                }
                Spacer(Modifier.width(3.dp))
                Text("mais", color = KairuMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TagsScreen(app: KairuApp, refreshKey: Int, onNotify: (String) -> Unit, onRefresh: () -> Unit) {
    val tags = remember(refreshKey) { app.tags().listAll() }
    val statusMap = remember(refreshKey) { app.quotas().getStatus().associateBy { it.tag() } }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Tags e cotas", color = KairuText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Tags são apenas do cliente. Excluir uma tag não apaga sessões do histórico.", color = KairuSubtext, fontSize = 12.sp)

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                items(tags, key = { it.getName() }) { tag ->
                    TagManageCard(
                        app = app,
                        tag = tag,
                        dailyDone = statusMap[tag.getName()]?.dailyDone() ?: 0,
                        weeklyDone = statusMap[tag.getName()]?.weeklyDone() ?: 0,
                        onAction = onRefresh,
                        onNotify = onNotify
                    )
                }
            }
        }
    }
}

@Composable
private fun TagManageCard(
    app: KairuApp,
    tag: Tag,
    dailyDone: Int,
    weeklyDone: Int,
    onAction: () -> Unit,
    onNotify: (String) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), backgroundColor = KairuMantle, elevation = 0.dp, shape = RoundedCornerShape(6.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(tag.getName(), color = KairuText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                TextButton(onClick = {
                    try {
                        app.tags().delete(tag.getName())
                        onAction()
                        onNotify("Tag removida. Sessões antigas mantêm '${tag.getName()}'.")
                    } catch (e: Exception) {
                        onNotify("Erro ao remover tag.")
                    }
                }) { Text("Excluir", color = KairuOrange, fontSize = 13.sp) }
            }
            QuotaRow("Diária", tag.getDailyQuota(), dailyDone) { delta ->
                app.tags().setDailyQuota(tag.getName(), nextQuota(tag.getDailyQuota(), delta))
                onAction()
            }
            QuotaRow("Semanal", tag.getWeeklyQuota(), weeklyDone) { delta ->
                app.tags().setWeeklyQuota(tag.getName(), nextQuota(tag.getWeeklyQuota(), delta))
                onAction()
            }
        }
    }
}

@Composable
private fun QuotaRow(label: String, quota: Int?, done: Int, onDelta: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("$label:", color = KairuSubtext, fontSize = 13.sp, modifier = Modifier.width(80.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (quota != null) {
                LinearProgressIndicator(
                    progress = (done.toFloat() / quota).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = KairuCyan,
                    backgroundColor = KairuSurface
                )
                Spacer(Modifier.height(3.dp))
                Text("$done de $quota sessões", fontSize = 12.sp, color = KairuSubtext)
            } else {
                Text("Sem cota", fontSize = 12.sp, color = KairuMuted)
            }
        }
        AnkiButton("-1", onClick = { onDelta(-1) })
        AnkiButton("+1", onClick = { onDelta(1) })
    }
}

private fun nextQuota(current: Int?, delta: Int): Int? {
    val next = (current ?: 0) + delta
    return if (next <= 0) null else next
}

@Composable
private fun HistoryScreen(app: KairuApp, refreshKey: Int) {
    val sessions = remember(refreshKey) { app.sessionRepository().findAll().sortedByDescending { it.getStartedAt() } }
    val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    val zone: ZoneId = app.config().current().zoneId()
    var filterTag by remember { mutableStateOf("") }
    var filterExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Histórico (${sessions.size})", color = KairuText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Box {
                AnkiButton(text = if (filterTag.isBlank()) "Todas as tags" else "Tag: $filterTag") { filterExpanded = true }
                DropdownMenu(expanded = filterExpanded, onDismissRequest = { filterExpanded = false }, modifier = Modifier.background(KairuSurface)) {
                    DropdownMenuItem(onClick = { filterTag = ""; filterExpanded = false }) {
                        Text("Todas as tags", color = KairuText)
                    }
                    sessions.map { it.getTag().getName() }.distinct().sorted().forEach { t ->
                        DropdownMenuItem(onClick = { filterTag = t; filterExpanded = false }) {
                            Text(t, color = KairuText)
                        }
                    }
                }
            }
        }

        val visible = if (filterTag.isBlank()) sessions else sessions.filter { it.getTag().getName() == filterTag }
        if (visible.isEmpty()) {
            Text("Nenhuma sessão salva.", color = KairuMuted, fontSize = 14.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
            items(visible, key = { it.sessionId.toString() }) { s ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(KairuMantle, RoundedCornerShape(4.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.getTag().getName(), color = KairuText, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(s.getStartedAt().atZone(zone).format(formatter), color = KairuSubtext, fontSize = 13.sp, modifier = Modifier.width(160.dp))
                    Text(fmtMinPt(s.getTotalDuration().seconds / 60), color = KairuBlue, fontSize = 13.sp, modifier = Modifier.width(100.dp))
                }
            }
        }
    }
}

@Composable
private fun ConfigScreen(app: KairuApp, onNotify: (String) -> Unit, onRefresh: () -> Unit) {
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

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Configurações", color = KairuText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Meta diária: o valor vale em sessões OU em horas — basta bater um dos dois (o que vier primeiro).", color = KairuSubtext, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AnkiTextField(dailyGoal, { dailyGoal = it.filter(Char::isDigit) }, "Meta em sessões", Modifier.weight(1f))
                AnkiTextField(dailyGoal, { dailyGoal = it.filter(Char::isDigit) }, "Meta em horas", Modifier.weight(1f))
                OutlinedTextField(
                    value = "OU (o que vier 1º)",
                    onValueChange = {},
                    enabled = false,
                    label = { Text("Regra (travada)", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = TextFieldDefaults.outlinedTextFieldColors(
                        disabledTextColor = KairuText,
                        disabledBorderColor = KairuBlue,
                        disabledLabelColor = KairuBlue,
                        backgroundColor = KairuMantle
                    )
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AnkiTextField(focusMinutes, { focusMinutes = it.filter(Char::isDigit) }, "Foco (min)", Modifier.weight(1f))
                AnkiTextField(shortBreakMinutes, { shortBreakMinutes = it.filter(Char::isDigit) }, "Pausa curta (min)", Modifier.weight(1f))
                AnkiTextField(focusCountPerCycle, { focusCountPerCycle = it.filter(Char::isDigit) }, "Focos por ciclo", Modifier.weight(1f))
                AnkiTextField(minSessionMinutes, { minSessionMinutes = it.filter(Char::isDigit) }, "Sessão mínima (min)", Modifier.weight(1f))
            }
            AnkiTextField(timezone, { timezone = it }, "Timezone (IANA)", Modifier.fillMaxWidth())
            AnkiTextField(luaDir, { luaDir = it }, "Pasta de mods Lua", Modifier.fillMaxWidth())
            AnkiTextField(dataDir, { dataDir = it }, "Pasta de dados global (requer reinício; não migra dados)", Modifier.fillMaxWidth())

            AnkiButton("Salvar configurações", primary = true) {
                if (app.sessions().getCurrentRuntime() != null) {
                    onNotify("Vai estudar, FOCO!!! Encerre a sessão antes de editar a config.")
                } else {
                    try {
                        app.config().updateDailyGoal(dailyGoal.toInt())
                        app.config().updateTimezone(timezone)
                        app.config().updateFocusMinutes(focusMinutes.toInt())
                        app.config().updateShortBreakMinutes(shortBreakMinutes.toInt())
                        app.config().updateFocusCountPerCycle(focusCountPerCycle.toInt())
                        app.config().updateMinSessionMinutes(minSessionMinutes.toInt())
                        app.config().updateLuaDir(luaDir)
                        globalStore.updateDataDir(dataDir)
                        onRefresh()
                        onNotify("Config salva. Reinicie o app para aplicar timer/meta/timezone/pasta.")
                    } catch (e: Exception) {
                        onNotify("Verifique os valores: ${e.message}")
                    }
                }
            }
        }
    }
}
