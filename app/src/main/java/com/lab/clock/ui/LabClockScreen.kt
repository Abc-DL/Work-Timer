@file:OptIn(ExperimentalMaterial3Api::class)

package com.lab.clock.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lab.clock.data.AttendanceRecord
import com.lab.clock.data.ClockRules
import com.lab.clock.ui.theme.LocalLabClockColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val WIDGET_FALLBACK_MESSAGE =
    "当前桌面不支持一键添加，请在手机桌面双指捏合，添加“课题组打卡计时”小组件"

private val MonthDayFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM.dd", Locale.ROOT)

private data class RecordDialogTarget(
    val date: LocalDate,
    val lockDate: Boolean,
)

@Composable
fun LabClockScreen(viewModel: MainViewModel) {
    val uiState = viewModel.uiState
    val palette = LocalLabClockColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var dialogTarget by remember { mutableStateOf<RecordDialogTarget?>(null) }
    val activeRecord = uiState.activeRecord ?: uiState.weekRecords[uiState.activeDate]

    LaunchedEffect(viewModel) {
        viewModel.messages.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val requestPinWidget: () -> Unit = {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val pinSupported =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                appWidgetManager.isRequestPinAppWidgetSupported
        if (pinSupported) {
            val provider = ComponentName(
                context.packageName,
                "com.lab.clock.widget.ClockWidgetProvider",
            )
            val requestAccepted =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    appWidgetManager.requestPinAppWidget(provider, null, null)
            if (!requestAccepted) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(WIDGET_FALLBACK_MESSAGE)
                }
            }
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(WIDGET_FALLBACK_MESSAGE)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.pageGradientStart,
                        palette.pageGradientEnd,
                    ),
                ),
            ),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "课题组打卡计时",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    },
                    actions = {
                        TextButton(
                            onClick = requestPinWidget,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("添加小组件", maxLines = 1)
                        }
                        TextButton(
                            onClick = {
                                dialogTarget = RecordDialogTarget(
                                    date = uiState.today,
                                    lockDate = false,
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("补录", maxLines = 1)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(
                            alpha = 0.96f,
                        ),
                    ),
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "hero") {
                    HeroDashboardCard(
                        uiState = uiState,
                        activeRecord = activeRecord,
                        isBusy = uiState.isBusy,
                        onPunch = viewModel::punchNow,
                        onEditActive = {
                            dialogTarget = RecordDialogTarget(
                                date = uiState.activeDate,
                                lockDate = true,
                            )
                        },
                        onRestoreAutomatic = viewModel::restoreAutomaticClockOut,
                        onToggleTwelveHour = viewModel::setActiveDayTwelveHour,
                    )
                }

                item(key = "weekly_quota") {
                    WeeklyQuotaCard(
                        uiState = uiState,
                        isBusy = uiState.isBusy,
                        onDayClick = viewModel::toggleWeekDay,
                    )
                }

                item(key = "history_header") {
                    HistoryHeader(count = uiState.history.size)
                }

                if (uiState.isLoading && uiState.history.isEmpty()) {
                    item(key = "history_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                            )
                        }
                    }
                } else if (uiState.history.isEmpty()) {
                    item(key = "history_empty") {
                        HistoryEmptyState()
                    }
                } else {
                    items(
                        items = uiState.history,
                        key = { record -> record.date },
                    ) { record ->
                        HistoryRecordCard(
                            record = record,
                            onClick = {
                                dialogTarget = RecordDialogTarget(
                                    date = LocalDate.parse(record.date),
                                    lockDate = true,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    dialogTarget?.let { target ->
        val existingRecord = uiState.recordsByDate[target.date.toString()]
        RecordEditDialog(
            initialDate = target.date,
            existingRecord = existingRecord,
            lockDate = target.lockDate,
            isBusy = uiState.isBusy,
            onDismissRequest = { dialogTarget = null },
            onDateSelected = { selectedDate ->
                dialogTarget = target.copy(date = selectedDate)
            },
            onSave = { date, clockInMillis, actualClockOutMillis, isTwelveHour, onResult ->
                viewModel.saveManualRecord(
                    date = date,
                    clockInMillis = clockInMillis,
                    actualClockOutMillis = actualClockOutMillis,
                    isTwelveHour = isTwelveHour,
                    onResult = onResult,
                )
            },
            onDelete = { date, onResult ->
                viewModel.deleteRecord(date = date, onResult = onResult)
            },
        )
    }
}

@Composable
private fun HeroDashboardCard(
    uiState: LabClockUiState,
    activeRecord: AttendanceRecord?,
    isBusy: Boolean,
    onPunch: () -> Unit,
    onEditActive: () -> Unit,
    onRestoreAutomatic: () -> Unit,
    onToggleTwelveHour: (Boolean) -> Unit,
) {
    val palette = LocalLabClockColors.current
    val heroShape = RoundedCornerShape(28.dp)
    val isTwelveHour = activeRecord?.isTwelveHour == true
    val clockInMillis = activeRecord?.clockInMillis
    val actualClockOutRecorded =
        activeRecord != null && ClockRules.isActualClockOutRecorded(activeRecord)
    val effectiveOutMillis = activeRecord?.let(ClockRules::effectiveClockOutMillis)
    val expectedOutMillis = if (clockInMillis != null) {
        ClockRules.expectedClockOutMillis(clockInMillis, isTwelveHour)
    } else {
        null
    }
    val displayedOutMillis = effectiveOutMillis ?: expectedOutMillis
    val requiredMillis = ClockRules.requiredDurationMillis(isTwelveHour)
    val requiredHours = ClockRules.requiredHours(isTwelveHour)

    val clockInText = clockInMillis?.let(ClockRules::formatTime) ?: "--:--"
    val clockOutText = displayedOutMillis?.let(ClockRules::formatTime) ?: "--:--"
    val outLabel = when {
        clockInMillis == null -> "预计下班时间"
        actualClockOutRecorded -> "实际下班时间"
        else -> "应下班时间"
    }
    val outSourceLabel = when {
        clockInMillis == null -> "尚未打卡"
        actualClockOutRecorded -> "实际打卡"
        else -> "默认推算"
    }
    val outDayLabel = displayedOutMillis?.let { outMillis ->
        dayOffsetLabel(
            baseDate = activeRecord?.date?.let(::parseDateOrNull) ?: uiState.activeDate,
            outMillis = outMillis,
        )
    }

    val referenceMillis = if (actualClockOutRecorded && effectiveOutMillis != null) {
        effectiveOutMillis
    } else {
        uiState.nowMillis
    }
    val elapsedMillis = clockInMillis?.let {
        (referenceMillis - it).coerceAtLeast(0L)
    } ?: 0L
    val progress = if (clockInMillis != null) {
        (elapsedMillis.toDouble() / requiredMillis.toDouble())
            .toFloat()
            .coerceIn(0f, 1f)
    } else {
        0f
    }
    val progressMessage = if (clockInMillis != null && expectedOutMillis != null) {
        when {
            actualClockOutRecorded -> {
                if (elapsedMillis >= requiredMillis) {
                    "本班次已结束 · 实际在岗 ${formatCompactDuration(elapsedMillis)}"
                } else {
                    "本班次已结束 · 实际在岗 ${formatCompactDuration(elapsedMillis)}（少 ${
                        formatCompactDuration(requiredMillis - elapsedMillis, roundUp = true)
                    }）"
                }
            }

            elapsedMillis >= requiredMillis -> "已达标！可随时打卡下班"

            else -> {
                val remainingMillis = (requiredMillis - elapsedMillis).coerceAtLeast(0L)
                val expectedLabel = ClockRules.formatClockOutWithDayOffset(
                    uiState.activeDate.toString(),
                    expectedOutMillis,
                )
                "已满 ${formatCompactDuration(elapsedMillis)} · 还差 ${
                    formatCompactDuration(remainingMillis, roundUp = true)
                }（${expectedLabel} 可下班）"
            }
        }
    } else {
        "完成上班打卡后开始计时，当前按 ${requiredHours}h 标准倒计时"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        palette.heroGradientStart,
                        palette.heroGradientEnd,
                    ),
                ),
            )
            .border(1.dp, palette.heroBorder, heroShape)
            .padding(20.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.activeDate == uiState.today) {
                            "今日打卡"
                        } else {
                            "进行中的班次"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.onHeroMuted,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = ClockRules.formatDateWithWeekday(uiState.activeDate),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onHero,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = palette.heroPanel,
                    border = BorderStroke(1.dp, palette.heroBorder),
                ) {
                    Text(
                        text = if (isTwelveHour) "12h 额度" else "13h 标准",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onHero,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroTimeBlock(
                    label = "上班时间",
                    time = clockInText,
                    statusLabel = if (clockInMillis != null) "已打早卡" else "尚未打卡",
                    modifier = Modifier.weight(1f),
                )
                HeroTimeBlock(
                    label = outLabel,
                    time = clockOutText,
                    statusLabel = outSourceLabel,
                    dayLabel = outDayLabel,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(18.dp))

            if (clockInMillis != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = palette.heroProgress,
                    trackColor = palette.heroPanel,
                    strokeCap = StrokeCap.Round,
                )
                Spacer(Modifier.height(10.dp))
            }

            Text(
                text = progressMessage,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (clockInMillis == null) palette.onHeroMuted else palette.onHero,
            )

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = palette.heroBorder)
            Spacer(Modifier.height(16.dp))

            val primaryButtonColors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = palette.heroGradientStart,
                disabledContainerColor = Color.White.copy(alpha = 0.5f),
                disabledContentColor = palette.heroGradientStart.copy(alpha = 0.65f),
            )
            val secondaryButtonColors = ButtonDefaults.outlinedButtonColors(
                contentColor = palette.onHero,
                disabledContentColor = palette.onHero.copy(alpha = 0.45f),
            )
            val secondaryButtonBorder = BorderStroke(
                1.dp,
                palette.onHero.copy(alpha = if (isBusy) 0.25f else 0.55f),
            )
            val buttonShape = RoundedCornerShape(14.dp)
            val buttonPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    clockInMillis == null -> {
                        Button(
                            onClick = onPunch,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = buttonShape,
                            colors = primaryButtonColors,
                            contentPadding = buttonPadding,
                        ) {
                            Text(
                                text = "立即上班打卡",
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        OutlinedButton(
                            onClick = onEditActive,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = buttonShape,
                            colors = secondaryButtonColors,
                            border = secondaryButtonBorder,
                            contentPadding = buttonPadding,
                        ) {
                            Text(
                                text = "手动指定时间",
                                maxLines = 1,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    !actualClockOutRecorded -> {
                        Button(
                            onClick = onPunch,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = buttonShape,
                            colors = primaryButtonColors,
                            contentPadding = buttonPadding,
                        ) {
                            Text(
                                text = "记录实际下班",
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        OutlinedButton(
                            onClick = onEditActive,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = buttonShape,
                            colors = secondaryButtonColors,
                            border = secondaryButtonBorder,
                            contentPadding = buttonPadding,
                        ) {
                            Text(
                                text = "修改时间",
                                maxLines = 1,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    else -> {
                        Button(
                            onClick = onEditActive,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = buttonShape,
                            colors = primaryButtonColors,
                            contentPadding = buttonPadding,
                        ) {
                            Text(
                                text = "修改今日记录",
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        OutlinedButton(
                            onClick = onRestoreAutomatic,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = buttonShape,
                            colors = secondaryButtonColors,
                            border = secondaryButtonBorder,
                            contentPadding = buttonPadding,
                        ) {
                            Text(
                                text = "恢复自动推算下班",
                                maxLines = 1,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = palette.heroBorder)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "今日使用 12h 额度",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onHero,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "本周已用 ${uiState.weekUsedCount}/${
                            ClockRules.MAX_TWELVE_HOUR_DAYS_PER_WEEK
                        } 天",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onHeroMuted,
                    )
                }
                Switch(
                    checked = isTwelveHour,
                    onCheckedChange = onToggleTwelveHour,
                    enabled = !isBusy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.heroGradientStart,
                        checkedTrackColor = Color.White,
                        checkedBorderColor = Color.Transparent,
                        uncheckedThumbColor = palette.onHero,
                        uncheckedTrackColor = palette.heroPanel,
                        uncheckedBorderColor = palette.onHeroMuted.copy(alpha = 0.8f),
                    ),
                )
            }
        }
    }
}

@Composable
private fun HeroTimeBlock(
    label: String,
    time: String,
    statusLabel: String,
    modifier: Modifier = Modifier,
    dayLabel: String? = null,
) {
    val palette = LocalLabClockColors.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.onHeroMuted,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = time,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 34.sp,
                lineHeight = 40.sp,
                fontFeatureSettings = "tnum",
            ),
            fontWeight = FontWeight.Bold,
            color = palette.onHero,
            maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dayLabel != null) {
                HeroBadge(dayLabel)
            }
            HeroBadge(statusLabel)
        }
    }
}

@Composable
private fun HeroBadge(label: String) {
    val palette = LocalLabClockColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.heroPanel,
        border = BorderStroke(1.dp, palette.heroBorder),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = palette.onHero,
            maxLines = 1,
        )
    }
}

@Composable
private fun WeeklyQuotaCard(
    uiState: LabClockUiState,
    isBusy: Boolean,
    onDayClick: (LocalDate) -> Unit,
) {
    val palette = LocalLabClockColors.current
    val maxDays = ClockRules.MAX_TWELVE_HOUR_DAYS_PER_WEEK
    val rangeLabel = "${uiState.weekStart.format(MonthDayFormatter)} - ${
        uiState.weekEnd.format(MonthDayFormatter)
    }"

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "本周 12h 打卡排期",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$rangeLabel · 自然周（周一至周日）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = palette.accentSoft,
            ) {
                Text(
                    text = "${uiState.weekUsedCount} / $maxDays 天",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.onAccentSoft,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            uiState.weekDates.forEach { date ->
                val isTwelveHour = uiState.weekRecords[date]?.isTwelveHour == true
                WeekDayCapsule(
                    date = date,
                    isToday = date == uiState.today,
                    isTwelveHour = isTwelveHour,
                    enabled = !isBusy,
                    onClick = { onDayClick(date) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "点击日期切换 12h / 13h，每周最多 2 天，可提前为本周排期。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WeekDayCapsule(
    date: LocalDate,
    isToday: Boolean,
    isTwelveHour: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val palette = LocalLabClockColors.current
    val shape = RoundedCornerShape(16.dp)
    val background = if (isTwelveHour) colors.primary else colors.surfaceVariant.copy(alpha = 0.38f)
    val contentColor = if (isTwelveHour) colors.onPrimary else colors.onSurface
    val borderColor = when {
        isToday && isTwelveHour -> colors.onPrimary
        isToday -> palette.todayRing
        isTwelveHour -> colors.primary
        else -> colors.outlineVariant
    }
    val borderWidth = if (isToday) 2.dp else 1.dp
    val accessibilityLabel = buildString {
        append(ClockRules.formatDateWithWeekday(date))
        if (isToday) append("，今天")
        append(if (isTwelveHour) "，已选 12h 额度" else "，13h 标准")
    }

    Column(
        modifier = modifier
            .height(96.dp)
            .clip(shape)
            .background(background)
            .border(borderWidth, borderColor, shape)
            .selectable(
                selected = isTwelveHour,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityLabel
            }
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = ClockRules.shortWeekdayLabel(date.dayOfWeek),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (isTwelveHour) {
                colors.onPrimary.copy(alpha = 0.9f)
            } else {
                colors.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        if (isTwelveHour) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = colors.onPrimary.copy(alpha = 0.18f),
            ) {
                Text(
                    text = "12h",
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary,
                    maxLines = 1,
                )
            }
        } else {
            Text(
                text = "13h",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                ),
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HistoryHeader(count: Int) {
    val palette = LocalLabClockColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "历史打卡记录",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(50.dp),
            color = palette.accentSoft,
        ) {
            Text(
                text = "共 $count 天",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.onAccentSoft,
            )
        }
    }
}

@Composable
private fun HistoryEmptyState() {
    val palette = LocalLabClockColors.current
    SectionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = palette.accentSoft,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "空",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.onAccentSoft,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "还没有历史打卡记录",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "完成一次上班打卡，或点击右上角「补录」添加记录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HistoryRecordCard(
    record: AttendanceRecord,
    onClick: () -> Unit,
) {
    val clockInMillis = record.clockInMillis ?: return
    val palette = LocalLabClockColors.current
    val actualClockOut = record.actualClockOutMillis != null
    val effectiveOutMillis = ClockRules.effectiveClockOutMillis(record)
    val outText = effectiveOutMillis?.let {
        ClockRules.formatClockOutWithDayOffset(record.date, it)
    } ?: "--:--"
    val durationText = effectiveOutMillis?.let {
        ClockRules.formatDuration(clockInMillis, it)
    } ?: "--"
    val dateLabel = parseDateOrNull(record.date)?.let(ClockRules::formatDateWithWeekday)
        ?: record.date
    val shape = RoundedCornerShape(22.dp)

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, palette.cardOutline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateLabel,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                ModeBadge(isTwelveHour = record.isTwelveHour)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${ClockRules.formatTime(clockInMillis)} → $outText",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = "总时长 $durationText",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (actualClockOut) {
                                palette.accent
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        ),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (actualClockOut) "实际打卡" else "自动推算",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "编辑",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ModeBadge(isTwelveHour: Boolean) {
    val palette = LocalLabClockColors.current
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isTwelveHour) palette.accentSoft else colors.surfaceVariant.copy(alpha = 0.65f),
    ) {
        Text(
            text = if (isTwelveHour) "12h 额度" else "13h 标准",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isTwelveHour) palette.onAccentSoft else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalLabClockColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, palette.cardOutline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content,
        )
    }
}

private fun formatCompactDuration(millis: Long, roundUp: Boolean = false): String {
    val safeMillis = millis.coerceAtLeast(0L)
    val totalMinutes = if (roundUp) {
        (safeMillis + 59_999L) / 60_000L
    } else {
        safeMillis / 60_000L
    }
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun dayOffsetLabel(baseDate: LocalDate, outMillis: Long): String? {
    val outDate = Instant.ofEpochMilli(outMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    val offset = ChronoUnit.DAYS.between(baseDate, outDate)
    return when {
        offset > 1L -> "第${offset + 1L}天"
        offset == 1L -> "次日"
        else -> null
    }
}

private fun parseDateOrNull(value: String): LocalDate? =
    runCatching { LocalDate.parse(value) }.getOrNull()
