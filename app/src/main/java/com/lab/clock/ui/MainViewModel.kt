package com.lab.clock.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lab.clock.data.AttendanceRecord
import com.lab.clock.data.AttendanceRepository
import com.lab.clock.data.ClockRules
import com.lab.clock.data.QuotaToggleResult
import com.lab.clock.data.WidgetSync
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TICK_INTERVAL_MILLIS = 30_000L
private const val QUOTA_FULL_MESSAGE =
    "本周 2 天 12h 额度已满，请先在下方取消已选日期"
private const val ACTION_FAILED_MESSAGE = "操作失败，请稍后重试"

/**
 * Result returned to the editor dialog so that it can stay open and show an inline
 * error when, for example, the weekly 12h allowance has just been exhausted.
 */
data class RecordOperationResult(
    val success: Boolean,
    val errorMessage: String? = null,
)

data class LabClockUiState(
    val today: LocalDate,
    val nowMillis: Long,
    val activeDate: LocalDate,
    val activeRecord: AttendanceRecord?,
    val weekDates: List<LocalDate>,
    val weekRecords: Map<LocalDate, AttendanceRecord>,
    val history: List<AttendanceRecord>,
    val recordsByDate: Map<String, AttendanceRecord>,
    val isLoading: Boolean,
    val isBusy: Boolean,
) {
    val weekStart: LocalDate
        get() = weekDates.firstOrNull() ?: today

    val weekEnd: LocalDate
        get() = weekDates.lastOrNull() ?: today

    val weekUsedCount: Int
        get() = weekDates.count { date -> weekRecords[date]?.isTwelveHour == true }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AttendanceRepository.getInstance(application)
    private val stateMutex = Mutex()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** One-shot user-facing messages consumed by the screen's SnackbarHost. */
    val messages = _messages.asSharedFlow()

    private var allRecords: List<AttendanceRecord> = emptyList()
    private var currentNow: Long = System.currentTimeMillis()
    private var activeDate: LocalDate = dateOf(currentNow)
    private var activeRecord: AttendanceRecord? = null
    private var isInitialLoading: Boolean = true
    private var isBusy: Boolean = false

    var uiState by mutableStateOf(
        buildUiState(
            nowMillis = currentNow,
            activeDate = activeDate,
            activeRecord = activeRecord,
            allRecords = allRecords,
            isLoading = isInitialLoading,
            isBusy = isBusy,
        ),
    )
        private set

    init {
        viewModelScope.launch {
            repository.observeAllRecords()
                .catch {
                    stateMutex.withLock {
                        isInitialLoading = false
                        publishUi()
                    }
                    notify("读取打卡记录失败，请稍后重试")
                }
                .collect { records ->
                    stateMutex.withLock {
                        allRecords = records
                        synchronizeState(System.currentTimeMillis())
                    }
                }
        }

        // Keep the remaining-time countdown fresh, and notice a date rollover even
        // when the activity stays in the foreground across midnight.
        viewModelScope.launch {
            while (isActive) {
                delay(TICK_INTERVAL_MILLIS)
                stateMutex.withLock {
                    synchronizeState(System.currentTimeMillis())
                }
            }
        }
    }

    /** Called by MainActivity.onResume and by the manual refresh path. */
    fun refreshDate() {
        viewModelScope.launch {
            stateMutex.withLock {
                synchronizeState(System.currentTimeMillis())
            }
        }
    }

    /** Performs the same punch semantics as the home-screen widget. */
    fun punchNow() = launchMutation {
        val before = activeRecord ?: recordFor(activeDate)
        val hadClockIn = before?.clockInMillis != null
        val hadActualClockOut = before?.let(ClockRules::isActualClockOutRecorded) == true
        val now = System.currentTimeMillis()

        repository.handleWidgetPunch(now)
        WidgetSync.requestUpdate(getApplication())
        synchronizeState(now)

        val after = activeRecord ?: recordFor(activeDate)
        val hasClockIn = after?.clockInMillis != null
        val hasActualClockOut = after?.let(ClockRules::isActualClockOutRecorded) == true
        notify(
            when {
                !hadClockIn && hasClockIn -> "上班打卡成功，开始专注科研吧"
                !hadActualClockOut && hasActualClockOut -> "下班打卡成功，辛苦了"
                else -> "打卡已记录，桌面小组件已同步"
            },
        )
    }

    /** Toggles the 12h allowance for the currently active attendance day. */
    fun setActiveDayTwelveHour(enable: Boolean) = launchMutation {
        val date = activeDate
        applyTwelveHourMode(
            date = date,
            enable = enable,
            successMessage = if (enable) {
                "已启用 12h 额度，下班时间与小组件已更新"
            } else {
                "已恢复 13h 标准，下班时间与小组件已更新"
            },
        )
    }

    /** Toggles one day in the current natural week's 12h schedule. */
    fun toggleWeekDay(date: LocalDate) = launchMutation {
        val enabled = recordFor(date)?.isTwelveHour == true
        applyTwelveHourMode(date = date, enable = !enabled, successMessage = null)
    }

    /** Clears a recorded actual clock-out and returns to the automatic estimate. */
    fun restoreAutomaticClockOut() = launchMutation {
        val date = activeDate
        repository.clearActualClockOut(date)
        WidgetSync.requestUpdate(getApplication())
        synchronizeState(System.currentTimeMillis())
        notify("已恢复自动推算下班时间，桌面小组件已同步")
    }

    /**
     * Creates or updates one day's record. The editor's callback runs on the main
     * dispatcher after the repository call, regardless of whether it succeeded.
     */
    fun saveManualRecord(
        date: LocalDate,
        clockInMillis: Long?,
        actualClockOutMillis: Long?,
        isTwelveHour: Boolean,
        onResult: (RecordOperationResult) -> Unit,
    ) {
        if (isBusy) {
            onResult(RecordOperationResult(false, "正在处理上一项操作，请稍候"))
            return
        }
        isBusy = true
        publishUi()
        viewModelScope.launch {
            var outcome = RecordOperationResult(false, "保存失败，请重试")
            try {
                stateMutex.withLock {
                    when (
                        repository.saveManualRecord(
                            date = date,
                            clockInMillis = clockInMillis,
                            actualClockOutMillis = actualClockOutMillis,
                            isTwelveHour = isTwelveHour,
                        )
                    ) {
                        is QuotaToggleResult.Success -> {
                            WidgetSync.requestUpdate(getApplication())
                            synchronizeState(System.currentTimeMillis())
                            notify("打卡记录已保存，桌面小组件已同步")
                            outcome = RecordOperationResult(true)
                        }

                        is QuotaToggleResult.QuotaExceeded -> {
                            notify(QUOTA_FULL_MESSAGE)
                            outcome = RecordOperationResult(false, QUOTA_FULL_MESSAGE)
                        }

                        else -> {
                            notify("额度状态更新失败，请重试")
                            outcome = RecordOperationResult(false, "额度状态更新失败，请重试")
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                notify("保存失败，请稍后重试")
                outcome = RecordOperationResult(false, "保存失败，请稍后重试")
            } finally {
                isBusy = false
                publishUi()
            }
            onResult(outcome)
        }
    }

    /** Deletes a day's record after an editor confirmation. */
    fun deleteRecord(
        date: LocalDate,
        onResult: (RecordOperationResult) -> Unit,
    ) {
        if (isBusy) {
            onResult(RecordOperationResult(false, "正在处理上一项操作，请稍候"))
            return
        }
        isBusy = true
        publishUi()
        viewModelScope.launch {
            var outcome = RecordOperationResult(false, "删除失败，请重试")
            try {
                stateMutex.withLock {
                    repository.deleteRecord(date)
                    WidgetSync.requestUpdate(getApplication())
                    synchronizeState(System.currentTimeMillis())
                }
                notify("已删除该日打卡记录，桌面小组件已同步")
                outcome = RecordOperationResult(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                notify("删除失败，请稍后重试")
                outcome = RecordOperationResult(false, "删除失败，请稍后重试")
            } finally {
                isBusy = false
                publishUi()
            }
            onResult(outcome)
        }
    }

    private suspend fun applyTwelveHourMode(
        date: LocalDate,
        enable: Boolean,
        successMessage: String?,
    ) {
        when (repository.setTwelveHourMode(date, enable)) {
            is QuotaToggleResult.Success -> {
                WidgetSync.requestUpdate(getApplication())
                synchronizeState(System.currentTimeMillis())
                if (successMessage != null) notify(successMessage)
            }

            is QuotaToggleResult.QuotaExceeded -> notify(QUOTA_FULL_MESSAGE)
            else -> notify("额度状态更新失败，请重试")
        }
    }

    private fun launchMutation(block: suspend () -> Unit) {
        if (isBusy) return
        isBusy = true
        publishUi()
        viewModelScope.launch {
            try {
                stateMutex.withLock { block() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                notify(ACTION_FAILED_MESSAGE)
            } finally {
                isBusy = false
                publishUi()
            }
        }
    }

    private suspend fun synchronizeState(now: Long) {
        currentNow = now
        val (date, record) = repository.getActiveWidgetRecord(now)
        activeDate = date
        activeRecord = record
        isInitialLoading = false
        publishUi()
    }

    private fun recordFor(date: LocalDate): AttendanceRecord? =
        allRecords.firstOrNull { it.date == date.toString() }

    private fun publishUi() {
        uiState = buildUiState(
            nowMillis = currentNow,
            activeDate = activeDate,
            activeRecord = activeRecord,
            allRecords = allRecords,
            isLoading = isInitialLoading,
            isBusy = isBusy,
        )
    }

    private fun notify(message: String) {
        _messages.tryEmit(message)
    }
}

private fun dateOf(nowMillis: Long): LocalDate =
    Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate()

private fun buildUiState(
    nowMillis: Long,
    activeDate: LocalDate,
    activeRecord: AttendanceRecord?,
    allRecords: List<AttendanceRecord>,
    isLoading: Boolean,
    isBusy: Boolean,
): LabClockUiState {
    val today = dateOf(nowMillis)
    val weekDates = ClockRules.weekDates(today)
    val recordsByDate = allRecords.associateBy { it.date }
    val weekRecords = weekDates.mapNotNull { date ->
        recordsByDate[date.toString()]?.let { record -> date to record }
    }.toMap()
    val history = allRecords
        .filter { it.clockInMillis != null }
        .sortedByDescending { it.date }

    return LabClockUiState(
        today = today,
        nowMillis = nowMillis,
        activeDate = activeDate,
        activeRecord = activeRecord,
        weekDates = weekDates,
        weekRecords = weekRecords,
        history = history,
        recordsByDate = recordsByDate,
        isLoading = isLoading,
        isBusy = isBusy,
    )
}
