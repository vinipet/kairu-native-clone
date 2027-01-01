import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Card
import androidx.compose.material.Divider
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairu.core.app.KairuApp
import java.time.LocalDate
import java.time.YearMonth
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private val PtBr = Locale.forLanguageTag("pt-BR")

private val TagPalette = listOf(
    Color(0xFF89DCEB),
    Color(0xFF7BA7D7),
    Color(0xFFA3BE8C),
    Color(0xFFD08770),
    Color(0xFFCBA6F7),
    Color(0xFFF9E2AF),
    Color(0xFFF38BA8),
    Color(0xFF94E2D5)
)

internal val MonthShortLabels = listOf("Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez")
private val WeekDayShortLabels = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

private enum class StatsTab(val label: String) {
    OVERVIEW("Overview"),
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year")
}

private data class StatEntry(
    val date: LocalDate,
    val startSecOfDay: Int,
    val durationSec: Long,
    val tag: String
)

private fun loadStatEntries(app: KairuApp, zone: java.time.ZoneId, refreshKey: Int): List<StatEntry> {
    return app.sessionRepository().findAll().map { s ->
        val zdt = s.getStartedAt().atZone(zone)
        StatEntry(
            date = zdt.toLocalDate(),
            startSecOfDay = zdt.toLocalTime().toSecondOfDay(),
            durationSec = s.getTotalDuration().seconds,
            tag = s.getTag().getName()
        )
    }
}

private fun buildTagColors(names: Collection<String>): Map<String, Color> {
    val sorted = names.toSortedSet().toList()
    return sorted.mapIndexed { i, name -> name to TagPalette[i % TagPalette.size] }.toMap()
}

private fun fmtCompactMin(minutes: Long): String {
    if (minutes <= 0L) return "0m"
    if (minutes < 60) return "${minutes}m"
    val h = minutes / 60
    val m = minutes % 60
    if (m == 0L) return "${h}h"
    if (h >= 10) return "${h}h"
    return String.format(Locale.US, "%.1fh", minutes / 60.0).replace(".0h", "h")
}

private fun capFirst(s: String): String = s.replaceFirstChar { if (it.isLowerCase()) it.titlecase(PtBr) else it.toString() }

private fun fullDateLabel(date: LocalDate): String {
    val formatted = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", PtBr).format(date)
    return capFirst(formatted)
}

private fun monthTitle(ym: YearMonth): String {
    val name = capFirst(DateTimeFormatter.ofPattern("MMMM", PtBr).format(ym))
    return "$name ${ym.year}"
}

private fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

@Composable
internal fun StatsScreen(app: KairuApp, refreshKey: Int, onOpenFocus: () -> Unit = {}) {
    var tab by remember { mutableStateOf(StatsTab.OVERVIEW) }

    Column(modifier = Modifier.fillMaxSize().background(KairuBg)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(KairuMantle).padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatsTab.values().forEach { item ->
                val active = item == tab
                Box(
                    modifier = Modifier
                        .background(if (active) KairuSurface else Color.Transparent, RoundedCornerShape(6.dp))
                        .clickable { tab = item }
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = item.label,
                        color = if (active) KairuCyan else KairuSubtext,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 14.sp
                    )
                }
            }
        }
        Divider(color = KairuBorder, thickness = 1.dp)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                StatsTab.OVERVIEW -> StatsOverviewTab(app, refreshKey)
                StatsTab.DAY -> StatsDayTab(app, refreshKey, onOpenFocus)
                StatsTab.WEEK -> StatsWeekTab(app, refreshKey, onOpenFocus)
                StatsTab.MONTH -> StatsMonthTab(app, refreshKey)
                StatsTab.YEAR -> StatsYearTab(app, refreshKey)
            }
        }
    }
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    backgroundColor: Color = KairuMantle,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        backgroundColor = backgroundColor,
        elevation = 0.dp,
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            if (title != null) {
                Text(title, color = KairuText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = KairuMuted, fontSize = 12.sp)
            }
            if (title != null || subtitle != null) Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

internal val HeatmapDayLabels = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

internal fun heatmapTooltipText(date: LocalDate, minutes: Long): String {
    val d = String.format(Locale.ROOT, "%02d/%02d/%04d", date.dayOfMonth, date.monthValue, date.year)
    val weekday = HeatmapDayLabels[date.dayOfWeek.value - 1]
    return "$weekday, $d · ${fmtMinPt(minutes)}"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HeatmapDayCell(
    date: LocalDate,
    minutes: Long,
    cellColor: Color,
    cellSize: Dp,
    empty: Boolean = false
) {
    if (empty) {
        Box(modifier = Modifier.size(cellSize))
        return
    }
    TooltipArea(
        tooltip = {
            Box(
                modifier = Modifier
                    .background(KairuSurface, RoundedCornerShape(4.dp))
                    .border(1.dp, KairuBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(heatmapTooltipText(date, minutes), color = KairuText, fontSize = 11.sp)
            }
        },
        delayMillis = 0,
        modifier = Modifier.size(cellSize)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cellColor, RoundedCornerShape(3.dp))
        )
    }
}

private val YearNavBg = Color(0xFF313D45)

@Composable
internal fun YearNavButtons(
    selectedYear: Int,
    currentYear: Int,
    onYearChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        YearNavSquare(onClick = { onYearChange(selectedYear - 1) }) {
            val strokePx = 2.dp.toPx()
            val tip = Offset(size.width * 0.38f, size.height * 0.5f)
            val top = Offset(size.width * 0.61f, size.height * 0.27f)
            val bottom = Offset(size.width * 0.61f, size.height * 0.73f)
            drawLine(KairuText, start = tip, end = top, strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(KairuText, start = tip, end = bottom, strokeWidth = strokePx, cap = StrokeCap.Round)
        }
        val atCurrent = selectedYear == currentYear
        YearNavSquare(onClick = { onYearChange(currentYear) }, enabled = !atCurrent) {
            drawCircle(
                color = if (atCurrent) KairuMuted else KairuText,
                radius = minOf(size.width, size.height) * 0.19f,
                style = Stroke(width = 1.8.dp.toPx())
            )
        }
        YearNavSquare(onClick = { onYearChange(selectedYear + 1) }) {
            val strokePx = 2.dp.toPx()
            val tip = Offset(size.width * 0.62f, size.height * 0.5f)
            val top = Offset(size.width * 0.39f, size.height * 0.27f)
            val bottom = Offset(size.width * 0.39f, size.height * 0.73f)
            drawLine(KairuText, start = tip, end = top, strokeWidth = strokePx, cap = StrokeCap.Round)
            drawLine(KairuText, start = tip, end = bottom, strokeWidth = strokePx, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun YearNavSquare(
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: DrawScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .width(26.dp)
            .height(22.dp)
            .background(YearNavBg, RoundedCornerShape(3.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize(), onDraw = icon)
    }
}

@Composable
private fun MetricBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = KairuText,
    valueSize: androidx.compose.ui.unit.TextUnit = 24.sp,
    extra: String? = null
) {
    Column(modifier = modifier) {
        Text(label, color = KairuSubtext, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = valueColor, fontSize = valueSize, fontWeight = FontWeight.Bold, maxLines = 1)
        if (extra != null) {
            Spacer(Modifier.height(2.dp))
            Text(extra, color = KairuMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun StatPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 1040.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

@Composable
private fun PeriodNavBar(title: String, onPrev: () -> Unit, onToday: () -> Unit, onNext: () -> Unit, nextEnabled: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = KairuText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AnkiButton("← Anterior", modifier = Modifier.width(120.dp), onClick = onPrev)
            AnkiButton("Hoje", modifier = Modifier.width(84.dp), onClick = onToday)
            AnkiButton("Próximo →", modifier = Modifier.width(120.dp), enabled = nextEnabled, onClick = onNext)
        }
    }
}

@Composable
private fun TagDonut(minutesByTag: List<Pair<String, Long>>, totalMinutes: Long, tagColors: Map<String, Color>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(168.dp)) {
        val stroke = 28.dp.toPx()
        val inset = stroke / 2f
        if (totalMinutes <= 0L) {
            drawArc(
                color = KairuSurface,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke)
            )
            return@Canvas
        }
        var start = -90f
        for ((tag, mins) in minutesByTag) {
            if (mins <= 0L) continue
            val sweep = (mins.toFloat() / totalMinutes.toFloat()) * 360f
            drawArc(
                color = tagColors[tag] ?: KairuBlue,
                startAngle = start,
                sweepAngle = sweep.coerceAtLeast(0.5f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke)
            )
            start += sweep
        }
    }
}

@Composable
private fun TagBreakdownContent(
    entries: List<StatEntry>,
    allTagColors: Map<String, Color>,
    emptyMessage: String,
    onOpenFocus: (() -> Unit)? = null
) {
    val byTag = entries.groupBy { it.tag }.mapValues { e -> e.value.sumOf { it.durationSec } / 60L }
    val ordered = byTag.entries.sortedByDescending { it.value }.map { it.key to it.value }
    val totalMin = ordered.sumOf { it.second }

    if (totalMin <= 0L) {
        Box(modifier = Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(emptyMessage, color = KairuSubtext, fontSize = 14.sp)
                if (onOpenFocus != null) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onOpenFocus) { Text("Ir para Foco", color = KairuCyan, fontSize = 13.sp) }
                }
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TagDonut(minutesByTag = ordered, totalMinutes = totalMin, tagColors = allTagColors)
            Spacer(Modifier.width(24.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ordered.forEach { (tag, mins) ->
                    val pct = ((mins * 100f) / totalMin).roundToInt()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.size(10.dp).background(allTagColors[tag] ?: KairuBlue, CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Text(tag, color = KairuText, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(fmtMinPt(mins), color = KairuSubtext, fontSize = 13.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                        Text("$pct%", color = KairuText, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
                    }
                    LinearProgressIndicator(
                        progress = (mins.toFloat() / totalMin).coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp).height(4.dp),
                        color = allTagColors[tag] ?: KairuBlue,
                        backgroundColor = KairuSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsOverviewTab(app: KairuApp, refreshKey: Int) {
    val config = app.config().current()
    val zone = config.zoneId()
    val dailyGoal = config.dailyGoal()
    val allSessions = remember(refreshKey) { app.sessionRepository().findAll() }
    val entries = remember(refreshKey) { loadStatEntries(app, zone, refreshKey) }

    val today = LocalDate.now(zone)
    val ym = YearMonth.from(today)
    val overviewStats = remember(refreshKey) {
        buildOverviewStats(allSessions, zone, dailyGoal, 0)
    }

    val secsByDay = remember(refreshKey) {
        entries.groupBy { it.date }.mapValues { e -> e.value.sumOf { it.durationSec } }
    }
    val countByDay = remember(refreshKey) {
        entries.groupBy { it.date }.mapValues { it.value.size }
    }

    val todaySecs = secsByDay[today] ?: 0L
    val todayCount = countByDay[today] ?: 0
    val todayGoalMet = goalMetForDay(todaySecs, todayCount, dailyGoal)

    val monthDaysInRange = 1..ym.lengthOfMonth()
    val monthDates = monthDaysInRange.map { ym.atDay(it) }
    val focusedDates = monthDates.filter { (secsByDay[it] ?: 0L) > 0L }
    val monthTotalMin = monthDates.sumOf { (secsByDay[it] ?: 0L) / 60L }
    val avgFocusedDayMin = if (focusedDates.isNotEmpty()) monthDates.filter { (secsByDay[it] ?: 0L) > 0L }.sumOf { (secsByDay[it] ?: 0L) / 60L } / focusedDates.size else 0L
    val activeDaysTotal = secsByDay.keys.count { (secsByDay[it] ?: 0L) > 0L }
    val totalMinAll = entries.sumOf { it.durationSec } / 60L

    StatPage {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(0.40f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(title = "Foco de hoje", subtitle = fullDateLabel(today), modifier = Modifier.fillMaxWidth().height(208.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        MetricBlock("Tempo focado", fmtMinPt(todaySecs / 60), Modifier.weight(1f), valueColor = KairuBlue)
                        MetricBlock("Sessões", todayCount.toString(), Modifier.weight(1f), valueColor = KairuCyan)
                    }
                }

                StatCard(title = "Sequências", modifier = Modifier.fillMaxWidth().height(228.dp)) {
                    if (todayGoalMet) {
                        Text("Meta diária concluída — sequência garantida hoje.", color = KairuGreen, fontSize = 12.sp)
                    } else {
                        val missingSessions = (dailyGoal - todayCount).coerceAtLeast(0)
                        val missingMin = ceil(((dailyGoal * 3600L - todaySecs).coerceAtLeast(0L)) / 60.0).toLong()
                        Text(
                            "Faltam $missingSessions sessões ou $missingMin min para bater a meta hoje.",
                            color = KairuText,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricBlock("Sequência atual", "${overviewStats.currentStreak} dias", Modifier.weight(1f), valueColor = KairuCyan)
                        MetricBlock("Melhor sequência", "${overviewStats.longestStreak} dias", Modifier.weight(1f), valueColor = KairuText)
                    }
                }
            }

            StatCard(
                modifier = Modifier.weight(0.60f).fillMaxWidth().height(452.dp)
            ) {
                Text(monthTitle(ym), color = KairuText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))

                val weekHeaders = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekHeaders.forEach { h ->
                        Text(h, color = KairuBlue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(6.dp))

                val firstOffset = ym.atDay(1).dayOfWeek.value % 7
                val daysInMonth = ym.lengthOfMonth()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (rowIdx in 0 until 6) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (colIdx in 0 until 7) {
                                val dayNumber = rowIdx * 7 + colIdx - firstOffset + 1
                                val valid = dayNumber in 1..daysInMonth
                                if (!valid) {
                                    Box(modifier = Modifier.weight(1f).padding(2.dp).height(32.dp))
                                } else {
                                    val d = ym.atDay(dayNumber)
                                    val future = d.isAfter(today)
                                    val secs = secsByDay[d] ?: 0L
                                    val cnt = countByDay[d] ?: 0
                                    val met = !future && goalMetForDay(secs, cnt, dailyGoal)
                                    val bg = when {
                                        future -> Color.Transparent
                                        met -> KairuBlue
                                        secs > 0L -> Color(0xFF273E63)
                                        else -> KairuBg
                                    }
                                    val txtColor = when {
                                        future -> KairuMuted
                                        met -> KairuMantle
                                        secs > 0L -> KairuText
                                        else -> KairuSubtext
                                    }
                                    val cellModifier = Modifier
                                        .weight(1f)
                                        .padding(2.dp)
                                        .height(32.dp)
                                        .background(bg, RoundedCornerShape(6.dp))
                                    Box(
                                        modifier = if (d == today) cellModifier.border(1.5.dp, KairuCyan, RoundedCornerShape(6.dp)) else cellModifier,
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(dayNumber.toString(), color = txtColor, fontSize = 12.sp, fontWeight = if (met) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Divider(color = KairuBorder)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    MetricBlock("Dias focados", "${focusedDates.size} de $daysInMonth", Modifier.weight(1f), valueColor = KairuText, valueSize = 18.sp)
                    MetricBlock("Média/dia focado", fmtMinPt(avgFocusedDayMin), Modifier.weight(1f), valueColor = KairuText, valueSize = 18.sp)
                    MetricBlock("Total no mês", fmtMinPt(monthTotalMin), Modifier.weight(1f), valueColor = KairuBlue, valueSize = 18.sp)
                }
            }
        }

        StatCard(title = "Foco acumulado", subtitle = "Seus totais desde que começou a usar o PO4", modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceAround) {
                MetricBlock("Tempo total focado", fmtMinPt(totalMinAll), valueColor = KairuBlue)
                MetricBlock("Total de sessões", allSessions.size.toString(), valueColor = KairuCyan)
                MetricBlock("Dias ativos", activeDaysTotal.toString(), valueColor = KairuGreen)
            }
        }
    }
}

@Composable
private fun StatsDayTab(app: KairuApp, refreshKey: Int, onOpenFocus: () -> Unit) {
    val zone = app.config().current().zoneId()
    val allEntries = remember(refreshKey) { loadStatEntries(app, zone, refreshKey) }
    val today = LocalDate.now(zone)
    var selectedDate by remember { mutableStateOf(today) }
    val tagColors = remember(refreshKey) { buildTagColors(allEntries.map { it.tag }) }

    val dayEntries = allEntries.filter { it.date == selectedDate }
    val daySec = dayEntries.sumOf { it.durationSec }
    val avgPerSessionMin = if (dayEntries.isNotEmpty()) (daySec / 60L) / dayEntries.size else 0L

    StatPage {
        PeriodNavBar(
            title = fullDateLabel(selectedDate),
            onPrev = { selectedDate = selectedDate.minusDays(1) },
            onToday = { selectedDate = today },
            onNext = { selectedDate = selectedDate.plusDays(1) }
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(modifier = Modifier.weight(0.32f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(title = "Time Tracked", modifier = Modifier.fillMaxWidth().height(150.dp)) {
                    MetricBlock("Total focado", fmtMinPt(daySec / 60), valueColor = KairuBlue, valueSize = 28.sp)
                }
                StatCard(title = "Sessões", modifier = Modifier.fillMaxWidth().height(166.dp)) {
                    MetricBlock("Total de sessões", dayEntries.size.toString(), valueColor = KairuCyan, valueSize = 28.sp, extra = "Média: ${fmtMinPt(avgPerSessionMin)} por sessão")
                }
            }

            StatCard(
                title = "Tempo por tag",
                subtitle = "Como você distribuiu seu foco entre as tags",
                modifier = Modifier.weight(0.68f).fillMaxWidth().height(332.dp)
            ) {
                TagBreakdownContent(
                    entries = dayEntries,
                    allTagColors = tagColors,
                    emptyMessage = "Nenhuma sessão neste dia.",
                    onOpenFocus = onOpenFocus
                )
            }
        }

        StatCard(title = "Daily Timeline", subtitle = "Distribuição das sessões ao longo das 24 horas", modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(104.dp)) {
                val fullW = maxWidth
                for (h in listOf(0, 3, 6, 9, 12, 15, 18, 21)) {
                    val xPos = fullW * (h / 24f)
                    Box(modifier = Modifier.offset(x = xPos, y = 16.dp).width(1.dp).height(66.dp).background(KairuBorder))
                }
                Box(modifier = Modifier.fillMaxWidth().offset(y = 24.dp).height(50.dp).background(KairuBg, RoundedCornerShape(4.dp)))
                dayEntries.forEach { e ->
                    val startSec = e.startSecOfDay.coerceIn(0, 86399)
                    val durSec = e.durationSec.coerceAtMost((86400 - startSec).toLong()).coerceAtLeast(0L)
                    val startX = fullW * (startSec / 86400f)
                    val widthDp = maxOf(4.dp, fullW * (durSec / 86400f))
                    Box(
                        modifier = Modifier
                            .offset(x = startX, y = 24.dp)
                            .width(widthDp)
                            .height(50.dp)
                            .background(tagColors[e.tag] ?: KairuBlue, RoundedCornerShape(3.dp))
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().offset(y = 80.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("00h", "06h", "12h", "18h", "24h").forEach { lbl ->
                        Text(lbl, color = KairuMuted, fontSize = 11.sp)
                    }
                }
            }

            if (dayEntries.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val fmtTime = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    dayEntries.sortedBy { it.startSecOfDay }.forEach { e ->
                        val startTxt = java.time.LocalTime.ofSecondOfDay(e.startSecOfDay.toLong()).format(fmtTime)
                        val endSec = (e.startSecOfDay + e.durationSec).coerceAtMost(86399L).toInt()
                        val endTxt = java.time.LocalTime.ofSecondOfDay(endSec.toLong()).format(fmtTime)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).background(tagColors[e.tag] ?: KairuBlue, CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text("${e.tag} $startTxt–$endTxt", color = KairuSubtext, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsWeekTab(app: KairuApp, refreshKey: Int, onOpenFocus: () -> Unit) {
    val zone = app.config().current().zoneId()
    val allEntries = remember(refreshKey) { loadStatEntries(app, zone, refreshKey) }
    val today = LocalDate.now(zone)
    var monday by remember { mutableStateOf(mondayOf(today)) }
    val tagColors = remember(refreshKey) { buildTagColors(allEntries.map { it.tag }) }

    val prevMonday = monday.minusWeeks(1)
    val weekEntries = allEntries.filter { !it.date.isBefore(monday) && !it.date.isAfter(monday.plusDays(6)) }
    val prevWeekEntries = allEntries.filter { !it.date.isBefore(prevMonday) && it.date.isBefore(monday) }
    val weekMin = weekEntries.sumOf { it.durationSec } / 60L
    val prevWeekMin = prevWeekEntries.sumOf { it.durationSec } / 60L

    val minByDayAndTag = (0 until 7).associate { i ->
        val d = monday.plusDays(i.toLong())
        val byTag = weekEntries.filter { it.date == d }.groupBy { it.tag }.mapValues { e -> e.value.sumOf { it.durationSec } / 60L }
        d to byTag
    }
    val dayTotalsMin = (0 until 7).map { i -> minByDayAndTag[monday.plusDays(i.toLong())]!!.values.sum() }
    val maxDayMin = (dayTotalsMin.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val weekTags = weekEntries.map { it.tag }.distinct().sortedByDescending { tag -> weekEntries.filter { it.tag == tag }.sumOf { it.durationSec } }

    val titleFmt = DateTimeFormatter.ofPattern("d MMM", PtBr)
    StatPage {
        PeriodNavBar(
            title = "Semana de ${monday.format(titleFmt)} a ${monday.plusDays(6).format(titleFmt)}",
            onPrev = { monday = monday.minusWeeks(1) },
            onToday = { monday = mondayOf(today) },
            onNext = { monday = monday.plusWeeks(1) }
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatCard(title = "Weekly Summary", modifier = Modifier.weight(0.32f).fillMaxWidth().height(296.dp)) {
                MetricBlock("Tempo focado", fmtMinPt(weekMin), valueColor = KairuBlue, valueSize = 30.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Semana anterior: ${fmtMinPt(prevWeekMin)}", color = KairuSubtext, fontSize = 12.sp)
                    if (prevWeekMin > 0L) {
                        val deltaPct = (((weekMin - prevWeekMin) * 100.0) / prevWeekMin).roundToInt()
                        Text(
                            "  (${if (deltaPct >= 0) "+" else ""}$deltaPct%)",
                            color = if (deltaPct >= 0) KairuGreen else KairuOrange,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                MetricBlock("Sessões", weekEntries.size.toString(), valueColor = KairuCyan, valueSize = 26.sp)
            }

            StatCard(title = "Tempo por tag na semana", modifier = Modifier.weight(0.68f).fillMaxWidth().height(296.dp)) {
                if (weekTags.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(210.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Sem foco registrado nesta semana.", color = KairuSubtext, fontSize = 14.sp)
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = onOpenFocus) { Text("Ir para Foco", color = KairuCyan, fontSize = 13.sp) }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        val maxTagMin = (weekTags.maxOf { t -> weekEntries.filter { it.tag == t }.sumOf { it.durationSec } / 60L }).coerceAtLeast(1L)
                        weekTags.take(5).forEach { tag ->
                            val mins = weekEntries.filter { it.tag == tag }.sumOf { it.durationSec } / 60L
                            val pct = ((mins * 100) / (weekMin.coerceAtLeast(1L))).toInt()
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Box(modifier = Modifier.size(9.dp).background(tagColors[tag] ?: KairuBlue, CircleShape))
                                Spacer(Modifier.width(8.dp))
                                Text(tag, color = KairuText, fontSize = 13.sp, modifier = Modifier.width(110.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                LinearProgressIndicator(
                                    progress = (mins.toFloat() / maxTagMin).coerceIn(0f, 1f),
                                    modifier = Modifier.weight(1f).height(8.dp),
                                    color = tagColors[tag] ?: KairuBlue,
                                    backgroundColor = KairuBg
                                )
                                Text(fmtMinPt(mins), color = KairuSubtext, fontSize = 12.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                                Text("$pct%", color = KairuText, fontSize = 12.sp, modifier = Modifier.width(42.dp), textAlign = TextAlign.End)
                            }
                        }
                    }
                }
            }
        }

        StatCard(title = "Foco diário na semana", subtitle = "Minutos por dia, separados por tag", modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val d = monday.plusDays(i.toLong())
                    val byTag = minByDayAndTag[d] ?: emptyMap()
                    val dayTotal = dayTotalsMin[i]
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(fmtCompactMin(dayTotal), color = if (dayTotal > 0L) KairuText else KairuMuted, fontSize = 12.sp, maxLines = 1)
                        Spacer(Modifier.height(6.dp))
                        Canvas(modifier = Modifier.width(52.dp).height(175.dp)) {
                            if (dayTotal <= 0L) {
                                drawRect(
                                    color = KairuBorder,
                                    topLeft = Offset(0f, size.height - 2.dp.toPx()),
                                    size = Size(size.width, 2.dp.toPx())
                                )
                            } else {
                                var yBottom = size.height
                                for ((tag, mins) in byTag.entries.sortedByDescending { it.value }) {
                                    if (mins <= 0L) continue
                                    val h = (mins.toFloat() / maxDayMin.toFloat()) * size.height
                                    val safeH = h.coerceAtLeast(1.5f)
                                    drawRect(
                                        color = tagColors[tag] ?: KairuBlue,
                                        topLeft = Offset(0f, yBottom - safeH),
                                        size = Size(size.width, safeH)
                                    )
                                    yBottom -= h
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(WeekDayShortLabels[i], color = KairuText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(d.format(DateTimeFormatter.ofPattern("dd/MM")), color = KairuMuted, fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Divider(color = KairuBorder)
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (weekTags.isEmpty()) {
                    Text("Sem tags focadas nesta semana", color = KairuMuted, fontSize = 12.sp)
                } else {
                    weekTags.forEach { tag ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(10.dp).background(tagColors[tag] ?: KairuBlue, RoundedCornerShape(2.dp)))
                            Spacer(Modifier.width(6.dp))
                            Text(tag, color = KairuSubtext, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsMonthTab(app: KairuApp, refreshKey: Int) {
    val zone = app.config().current().zoneId()
    val dailyGoal = app.config().current().dailyGoal()
    val allEntries = remember(refreshKey) { loadStatEntries(app, zone, refreshKey) }
    val today = LocalDate.now(zone)
    var selectedYm by remember { mutableStateOf(YearMonth.from(today)) }

    val prevYm = selectedYm.minusMonths(1)
    val monthEntries = allEntries.filter { YearMonth.from(it.date) == selectedYm }
    val prevMonthMin = allEntries.filter { YearMonth.from(it.date) == prevYm }.sumOf { it.durationSec } / 60L
    val monthMin = monthEntries.sumOf { it.durationSec } / 60L

    val daysInMonth = selectedYm.lengthOfMonth()
    val dayMinutes = (1..daysInMonth).associate { d ->
        val date = selectedYm.atDay(d)
        val secs = monthEntries.filter { it.date == date }.sumOf { it.durationSec }
        date to secs
    }
    val focusedDays = dayMinutes.values.count { it > 0L }
    val countByDate = monthEntries.groupingBy { it.date }.eachCount()
    val goalDays = dayMinutes.entries.count { (date, secs) ->
        goalMetForDay(secs, countByDate[date] ?: 0, dailyGoal)
    }
    val elapsedDays = when {
        selectedYm == YearMonth.from(today) -> today.dayOfMonth
        selectedYm.isBefore(YearMonth.from(today)) -> daysInMonth
        else -> 1
    }
    val avgDayMin = monthMin / elapsedDays.coerceAtLeast(1)
    val maxDayMin = dayMinutes.values.maxOrNull()?.div(60L)?.coerceAtLeast(1L) ?: 1L

    StatPage {
        PeriodNavBar(
            title = monthTitle(selectedYm),
            onPrev = { selectedYm = selectedYm.minusMonths(1) },
            onToday = { selectedYm = YearMonth.from(today) },
            onNext = { selectedYm = selectedYm.plusMonths(1) },
            nextEnabled = selectedYm < YearMonth.from(today)
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatCard(title = "Resumo do mês", modifier = Modifier.weight(1f).fillMaxWidth()) {
                MetricBlock("Tempo focado", fmtMinPt(monthMin), valueColor = KairuBlue)
                Spacer(Modifier.height(12.dp))
                MetricBlock("Sessões", monthEntries.size.toString(), valueColor = KairuCyan)
                Spacer(Modifier.height(10.dp))
                Text("Mês anterior: ${fmtMinPt(prevMonthMin)}", color = KairuSubtext, fontSize = 12.sp)
            }

            StatCard(title = "Metas e consistência", modifier = Modifier.weight(1f).fillMaxWidth()) {
                MetricBlock("Dias com foco", "$focusedDays de $daysInMonth", valueColor = KairuText)
                Spacer(Modifier.height(12.dp))
                MetricBlock("Dias com meta batida", "$goalDays de $daysInMonth", valueColor = KairuGreen)
                Spacer(Modifier.height(10.dp))
                Text("Média diária: ${fmtMinPt(avgDayMin)} (meta: $dailyGoal sessões ou ${dailyGoal}h)", color = KairuSubtext, fontSize = 11.sp, maxLines = 2)
            }

            StatCard(title = "Tempo por tag no mês", modifier = Modifier.weight(1f).fillMaxWidth()) {
                val byTag = monthEntries.groupBy { it.tag }.mapValues { e -> e.value.sumOf { it.durationSec } / 60L }.entries.sortedByDescending { it.value }
                val tagColors = buildTagColors(byTag.map { it.key })
                if (byTag.isEmpty()) {
                    Text("Sem foco registrado neste mês.", color = KairuMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(120.dp))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        byTag.take(4).forEach { (tag, mins) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(9.dp).background(tagColors[tag] ?: KairuBlue, CircleShape))
                                Spacer(Modifier.width(8.dp))
                                Text(tag, color = KairuText, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(fmtMinPt(mins), color = KairuSubtext, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        StatCard(
            title = "Ritmo diário do mês",
            subtitle = "Verde = meta diária batida ($dailyGoal sessões ou ${dailyGoal}h)  •  Azul = foco parcial",
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(190.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                for (d in 1..daysInMonth) {
                    val date = selectedYm.atDay(d)
                    val mins = (dayMinutes[date] ?: 0L) / 60L
                    val met = goalMetForDay(dayMinutes[date] ?: 0L, countByDate[date] ?: 0, dailyGoal)
                    val h = if (mins <= 0L) 2.dp else (((mins.toFloat() / maxDayMin.toFloat()) * 150f).coerceAtLeast(4f)).dp
                    val color = when {
                        met -> KairuGreen
                        mins > 0L -> KairuBlue
                        else -> KairuSurface
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Box(modifier = Modifier.fillMaxWidth().height(h).background(color, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.height(6.dp))
                        Text(d.toString(), color = KairuMuted, fontSize = 9.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsYearTab(app: KairuApp, refreshKey: Int) {
    val zone = app.config().current().zoneId()
    val dailyGoal = app.config().current().dailyGoal()
    val allEntries = remember(refreshKey) { loadStatEntries(app, zone, refreshKey) }
    val today = LocalDate.now(zone)
    var selectedYear by remember { mutableStateOf(today.year) }
    val tagColors = remember(refreshKey) { buildTagColors(allEntries.map { it.tag }) }

    val yearStart = LocalDate.of(selectedYear, 1, 1)
    val yearEnd = LocalDate.of(selectedYear, 12, 31)
    val yearEntries = allEntries.filter { !it.date.isBefore(yearStart) && !it.date.isAfter(yearEnd) }
    val yearSec = yearEntries.sumOf { it.durationSec }
    val yearMin = yearSec / 60L
    val activeDays = yearEntries.map { it.date }.distinct().size
    val avgPerSessionMin = if (yearEntries.isNotEmpty()) yearMin / yearEntries.size else 0L

    val minByDay = yearEntries.groupBy { it.date }.mapValues { e -> e.value.sumOf { it.durationSec } / 60L }
    val countByDay = yearEntries.groupBy { it.date }.mapValues { it.value.size }
    val bestDayEntry = minByDay.entries.maxByOrNull { it.value }
    val bestDayMin = bestDayEntry?.value ?: 0L
    val bestDayLabel = bestDayEntry?.takeIf { it.value > 0 }?.key?.format(DateTimeFormatter.ofPattern("dd/MM")) ?: "—"

    val byWeek = yearEntries.groupBy { mondayOf(it.date) }.mapValues { e -> e.value.sumOf { it.durationSec } / 60L }
    val bestWeekMin = byWeek.values.maxOrNull() ?: 0L

    val byMonth = (1..12).associate { m -> m to yearEntries.filter { it.date.monthValue == m }.sumOf { it.durationSec } / 60L }
    val bestMonthEntry = byMonth.entries.maxByOrNull { it.value }
    val bestMonthMin = bestMonthEntry?.value ?: 0L
    val bestMonthLabel = if (bestMonthMin > 0L) MonthShortLabels[bestMonthEntry!!.key - 1] else "—"

    var bestStreak = 0
    var run = 0
    var d = yearStart
    while (!d.isAfter(yearEnd)) {
        val secs = minByDay.getOrDefault(d, 0L) * 60L
        if (goalMetForDay(secs, countByDay[d] ?: 0, dailyGoal)) {
            run++
            if (run > bestStreak) bestStreak = run
        } else {
            run = 0
        }
        d = d.plusDays(1)
    }

    val firstMonday = mondayOf(yearStart)
    val totalSpanDays = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, yearEnd).toInt() + 1
    val numWeeks = (totalSpanDays + 6) / 7

    StatPage {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Análise anual", color = KairuText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(selectedYear.toString(), color = KairuText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                YearNavButtons(selectedYear = selectedYear, currentYear = today.year, onYearChange = { selectedYear = it })
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatCard(modifier = Modifier.weight(0.41f).fillMaxWidth().height(340.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricBlock("Tempo focado", fmtMinPt(yearMin), Modifier.weight(1f), valueColor = KairuBlue, valueSize = 19.sp)
                        MetricBlock("Sessões", yearEntries.size.toString(), Modifier.weight(1f), valueColor = KairuCyan, valueSize = 19.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricBlock("Dias ativos", activeDays.toString(), Modifier.weight(1f), valueSize = 19.sp)
                        MetricBlock("Média por sessão", fmtMinPt(avgPerSessionMin), Modifier.weight(1f), valueSize = 19.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricBlock("Melhor dia", fmtMinPt(bestDayMin), Modifier.weight(1f), valueSize = 19.sp, extra = if (bestDayMin > 0) bestDayLabel else null)
                        MetricBlock("Melhor semana", fmtMinPt(bestWeekMin), Modifier.weight(1f), valueSize = 19.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricBlock("Melhor mês", fmtMinPt(bestMonthMin), Modifier.weight(1f), valueSize = 19.sp, extra = if (bestMonthMin > 0) bestMonthLabel else null)
                        MetricBlock("Melhor sequência", "$bestStreak dias", Modifier.weight(1f), valueColor = KairuGreen, valueSize = 19.sp)
                    }
                }
            }

            StatCard(title = "Tempo por tag no ano", modifier = Modifier.weight(0.59f).fillMaxWidth().height(340.dp)) {
                TagBreakdownContent(entries = yearEntries, allTagColors = tagColors, emptyMessage = "Nenhuma sessão neste ano.")
            }
        }

        val hmCellSize = 10.dp
        val hmGap = 6.dp

        StatCard(
            title = "Mapa de calor do ano",
            subtitle = "Intensidade diária de foco — linhas de segunda a domingo, colunas por semana",
            backgroundColor = KairuBg,
            modifier = Modifier.fillMaxWidth()
        ) {
            val monthStartCols = (1..12).associateWith { m ->
                val firstOfMonth = LocalDate.of(selectedYear, m, 1)
                val daysFromStart = java.time.temporal.ChronoUnit.DAYS.between(firstMonday, firstOfMonth).toInt()
                (daysFromStart / 7).coerceIn(0, numWeeks - 1)
            }

            Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(hmGap), modifier = Modifier.height(16.dp)) {
                        for (w in 0 until numWeeks) {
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
                        for (w in 0 until numWeeks) {
                            Column(verticalArrangement = Arrangement.spacedBy(hmGap)) {
                                for (r in 0 until 7) {
                                    val date = firstMonday.plusDays((w * 7 + r).toLong())
                                    val outsideYear = date.year != selectedYear
                                    val mins = if (outsideYear) 0L else (minByDay[date] ?: 0L)
                                    val level = when {
                                        mins == 0L -> 0
                                        mins < 30 -> 1
                                        mins < 60 -> 2
                                        mins < 120 -> 3
                                        else -> 4
                                    }
                                    HeatmapDayCell(
                                        date = date,
                                        minutes = mins,
                                        cellColor = HeatmapColors[level],
                                        cellSize = hmCellSize,
                                        empty = outsideYear
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(hmGap)) {
                        for (w in 0 until numWeeks) {
                            val monthForCol = monthStartCols.entries.firstOrNull { it.value == w }?.key
                            Box(modifier = Modifier.width(hmCellSize)) {
                                if (monthForCol != null) {
                                    val mMin = byMonth[monthForCol] ?: 0L
                                    Text(
                                        fmtCompactMin(mMin),
                                        color = KairuMuted,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text("menos", color = KairuMuted, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                HeatmapColors.forEach { c ->
                    Box(modifier = Modifier.padding(horizontal = 2.dp).size(11.dp).background(c, RoundedCornerShape(2.dp)))
                }
                Spacer(Modifier.width(6.dp))
                Text("mais", color = KairuMuted, fontSize = 11.sp)
            }
        }
    }
}
