@file:OptIn(ExperimentalMaterial3Api::class)

package com.lab.clock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lab.clock.data.AttendanceRecord
import com.lab.clock.data.ClockRules
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * One dialog for both editing an existing record and adding a backdated one.
 *
 * The caller owns [initialDate] and [existingRecord]; changing the date through
 * [onDateSelected] lets the caller look up that date's record and pass it back in.
 */
@Composable
fun RecordEditDialog(
    initialDate: LocalDate,
    existingRecord: AttendanceRecord?,
    lockDate: Boolean,
    isBusy: Boolean,
    onDismissRequest: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onSave: (
        date: LocalDate,
        clockInMillis: Long?,
        actualClockOutMillis: Long?,
        isTwelveHour: Boolean,
        onResult: (RecordOperationResult) -> Unit,
    ) -> Unit,
    onDelete: (LocalDate, (RecordOperationResult) -> Unit) -> Unit,
) {
    val initialClockInTime = remember(initialDate, existingRecord) {
        existingRecord?.clockInMillis?.let(::millisToLocalTime)
            ?: LocalTime.now().withSecond(0).withNano(0)
    }
    val initialTwelveHour = remember(initialDate, existingRecord) {
        existingRecord?.isTwelveHour == true
    }
    val initialClockOutTime = remember(initialDate, existingRecord) {
        existingRecord?.actualClockOutMillis?.let(::millisToLocalTime)
            ?: run {
                val provisionalIn = ClockRules.combineDateAndTime(initialDate, initialClockInTime)
                val expectedOut = ClockRules.expectedClockOutMillis(
                    provisionalIn,
                    initialTwelveHour,
                )
                millisToLocalTime(expectedOut)
            }
    }

    var clockInHour by remember(initialDate, existingRecord) {
        mutableStateOf(initialClockInTime.hour)
    }
    var clockInMinute by remember(initialDate, existingRecord) {
        mutableStateOf(initialClockInTime.minute)
    }
    var clockOutHour by remember(initialDate, existingRecord) {
        mutableStateOf(initialClockOutTime.hour)
    }
    var clockOutMinute by remember(initialDate, existingRecord) {
        mutableStateOf(initialClockOutTime.minute)
    }
    var useTwelveHour by remember(initialDate, existingRecord) {
        mutableStateOf(initialTwelveHour)
    }
    var useActualClockOut by remember(initialDate, existingRecord) {
        mutableStateOf(existingRecord?.actualClockOutMillis != null)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var isSubmitting by remember(initialDate, existingRecord) { mutableStateOf(false) }
    var formError by remember(initialDate, existingRecord) { mutableStateOf<String?>(null) }

    val canEdit = !isBusy && !isSubmitting
    val previewClockInMillis = ClockRules.combineDateAndTime(
        initialDate,
        LocalTime.of(clockInHour, clockInMinute),
    )
    val previewExpectedOutMillis = ClockRules.expectedClockOutMillis(
        previewClockInMillis,
        useTwelveHour,
    )
    val previewActualOutMillis = if (useActualClockOut) {
        runCatching {
            ClockRules.combineClockOutMillis(
                initialDate,
                previewClockInMillis,
                LocalTime.of(clockOutHour, clockOutMinute),
            )
        }.getOrNull()
    } else {
        null
    }

    val handleSave: () -> Unit = {
        if (canEdit) {
            val validationMessage = when {
                useActualClockOut && previewActualOutMillis == null ->
                    "请输入有效的实际下班时间"

                useActualClockOut &&
                    previewActualOutMillis != null &&
                    previewActualOutMillis <= previewClockInMillis ->
                    "下班时间需晚于上班时间（支持跨零点次日）"

                else -> null
            }
            if (validationMessage != null) {
                formError = validationMessage
            } else {
                isSubmitting = true
                formError = null
                onSave(
                    initialDate,
                    previewClockInMillis,
                    previewActualOutMillis,
                    useTwelveHour,
                ) { result ->
                    isSubmitting = false
                    if (result.success) {
                        onDismissRequest()
                    } else {
                        formError = result.errorMessage ?: "保存失败，请重试"
                    }
                }
            }
        }
    }

    val handleDelete: () -> Unit = {
        if (canEdit && existingRecord != null) {
            isSubmitting = true
            formError = null
            onDelete(initialDate) { result ->
                isSubmitting = false
                if (result.success) {
                    onDismissRequest()
                } else {
                    formError = result.errorMessage ?: "删除失败，请重试"
                }
            }
        }
    }

    if (showDatePicker) {
        val selectableThrough = remember { LocalDate.now() }
        val maxSelectableUtcMillis = remember(selectableThrough) {
            selectableThrough.plusDays(1).toUtcStartOfDayMillis() - 1L
        }
        val maxSelectableYear = selectableThrough.year
        val selectableDates = remember(maxSelectableUtcMillis, maxSelectableYear) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= maxSelectableUtcMillis

                override fun isSelectableYear(year: Int): Boolean =
                    year <= maxSelectableYear
            }
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.toUtcStartOfDayMillis(),
            selectableDates = selectableDates,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedMillis ->
                            onDateSelected(utcMillisToLocalDate(selectedMillis))
                        }
                        showDatePicker = false
                    },
                    enabled = datePickerState.selectedDateMillis != null,
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = { if (canEdit) onDismissRequest() },
        title = {
            Text(
                text = if (existingRecord?.clockInMillis != null) "修改打卡记录" else "补录打卡记录",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DateField(
                    date = initialDate,
                    locked = lockDate,
                    enabled = canEdit,
                    onClick = { if (!lockDate) showDatePicker = true },
                )

                TimeField(
                    label = "上班时间",
                    hour = clockInHour,
                    minute = clockInMinute,
                    enabled = canEdit,
                    onHourChange = {
                        clockInHour = it
                        formError = null
                    },
                    onMinuteChange = {
                        clockInMinute = it
                        formError = null
                    },
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "下班记录方式",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    ChoiceOption(
                        selected = !useActualClockOut,
                        enabled = canEdit,
                        title = "按上班时间自动推算（默认）",
                        supporting = "${ClockRules.requiredHours(useTwelveHour)}h 标准 · 预计 ${
                            ClockRules.formatClockOutWithDayOffset(
                                initialDate.toString(),
                                previewExpectedOutMillis,
                            )
                        } 下班",
                        onClick = {
                            useActualClockOut = false
                            formError = null
                        },
                    )
                    ChoiceOption(
                        selected = useActualClockOut,
                        enabled = canEdit,
                        title = "手动指定实际下班时间",
                        supporting = "可跨零点，系统自动记为次日",
                        onClick = {
                            if (!useActualClockOut) {
                                val expectedTime = millisToLocalTime(previewExpectedOutMillis)
                                clockOutHour = expectedTime.hour
                                clockOutMinute = expectedTime.minute
                            }
                            useActualClockOut = true
                            formError = null
                        },
                    )
                }

                if (useActualClockOut) {
                    TimeField(
                        label = "实际下班时间",
                        hour = clockOutHour,
                        minute = clockOutMinute,
                        enabled = canEdit,
                        onHourChange = {
                            clockOutHour = it
                            formError = null
                        },
                        onMinuteChange = {
                            clockOutMinute = it
                            formError = null
                        },
                    )
                    Text(
                        text = "实际下班：${
                            previewActualOutMillis?.let {
                                ClockRules.formatClockOutWithDayOffset(
                                    initialDate.toString(),
                                    it,
                                )
                            } ?: "--:--"
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "该日使用 12h 额度",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (useTwelveHour) {
                                "单日需在岗 12h，计入本周 2 天额度"
                            } else {
                                "标准单日需在岗 13h"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = useTwelveHour,
                        onCheckedChange = {
                            useTwelveHour = it
                            formError = null
                        },
                        enabled = canEdit,
                    )
                }

                formError?.let { message ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = message,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (existingRecord != null) {
                    TextButton(
                        onClick = handleDelete,
                        enabled = canEdit,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("删除记录")
                    }
                }
                Button(
                    onClick = handleSave,
                    enabled = canEdit && (existingRecord != null || !isBusy),
                ) {
                    Text("保存")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissRequest,
                enabled = canEdit,
            ) {
                Text("取消")
            }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    )
}

@Composable
private fun DateField(
    date: LocalDate,
    locked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    enabled = enabled && !locked,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "日期",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = ClockRules.formatDateWithWeekday(date),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = if (locked) "已锁定" else "更改",
                style = MaterialTheme.typography.labelMedium,
                color = if (locked) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
    }
}

@Composable
private fun ChoiceOption(
    selected: Boolean,
    enabled: Boolean,
    title: String,
    supporting: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .background(
                if (selected) {
                    colors.secondaryContainer.copy(alpha = 0.68f)
                } else {
                    colors.surfaceVariant.copy(alpha = 0.35f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    colors.secondary.copy(alpha = 0.6f)
                } else {
                    colors.outlineVariant
                },
                shape = shape,
            )
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
        )
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) {
                    colors.onSurface
                } else {
                    colors.onSurface.copy(alpha = 0.38f)
                },
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = supporting,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) {
                    colors.onSurfaceVariant
                } else {
                    colors.onSurfaceVariant.copy(alpha = 0.5f)
                },
            )
        }
    }
}

@Composable
private fun TimeField(
    label: String,
    hour: Int,
    minute: Int,
    enabled: Boolean,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TimeUnitStepper(
            value = hour,
            unit = "时",
            range = 0..23,
            enabled = enabled,
            onValueChange = onHourChange,
            accessibilityLabel = "$label 小时",
        )
        TimeUnitStepper(
            value = minute,
            unit = "分",
            range = 0..59,
            enabled = enabled,
            onValueChange = onMinuteChange,
            accessibilityLabel = "$label 分钟",
        )
    }
}

@Composable
private fun TimeUnitStepper(
    value: Int,
    unit: String,
    range: IntRange,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
    accessibilityLabel: String,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = unit,
                modifier = Modifier
                    .padding(start = 14.dp)
                    .width(22.dp),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            IconButton(
                onClick = {
                    onValueChange(
                        if (value <= range.first) range.last else value - 1,
                    )
                },
                enabled = enabled,
                modifier = Modifier.semantics {
                    contentDescription = "$accessibilityLabel 减少"
                },
            ) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f),
                )
            }
            Text(
                text = value.toString().padStart(2, '0'),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
                textAlign = TextAlign.Center,
            )
            IconButton(
                onClick = {
                    onValueChange(
                        if (value >= range.last) range.first else value + 1,
                    )
                },
                enabled = enabled,
                modifier = Modifier.semantics {
                    contentDescription = "$accessibilityLabel 增加"
                },
            ) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f),
                )
            }
        }
    }
}

private fun millisToLocalTime(millis: Long): LocalTime =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .withSecond(0)
        .withNano(0)

private fun LocalDate.toUtcStartOfDayMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun utcMillisToLocalDate(utcMillis: Long): LocalDate =
    Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
