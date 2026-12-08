package com.daybudget.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daybudget.app.model.ActiveTimerState
import com.daybudget.app.model.BudgetTask
import com.daybudget.app.model.TaskType
import com.daybudget.app.service.TimerForegroundService
import com.daybudget.app.viewmodel.DayBudgetViewModel
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun DayBudgetApp(
    viewModel: DayBudgetViewModel,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val dayState by viewModel.dayState.collectAsState()
    val timerState by viewModel.timerState.collectAsState()
    val yesterdayTasks by viewModel.unfinishedFromYesterday.collectAsState()

    var showAddMajorDialog by remember { mutableStateOf(false) }
    var showQuickStartDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var quickTaskInput by remember { mutableStateOf("") }

    if (timerState.isFullScreen && (timerState.isRunning || timerState.isPaused)) {
        FullScreenCountdownView(
            timerState = timerState,
            onTogglePause = { viewModel.sendTimerAction(TimerForegroundService.ACTION_TOGGLE_PAUSE) },
            onComplete = { viewModel.sendTimerAction(TimerForegroundService.ACTION_COMPLETE) },
            onAdd15Min = { viewModel.sendTimerAction(TimerForegroundService.ACTION_ADD_15M) },
            onMinimize = { viewModel.setFullScreenMode(false) }
        )
        return
    }

    val majorTasks = dayState.tasks.filter { it.type == TaskType.MAJOR }
    val emergencyTasks = dayState.tasks.filter { it.type == TaskType.EMERGENCY }
    val quickTasks = dayState.tasks.filter { it.type == TaskType.QUICK }

    val plannedMajorMins = majorTasks.sumOf { it.effectiveBudgetMinutes }
    val emergencyMins = emergencyTasks.sumOf { it.effectiveBudgetMinutes }
    val totalUsedMins = plannedMajorMins + emergencyMins
    val isOvertime = totalUsedMins > dayState.dailyBudgetMinutes

    Scaffold(
        containerColor = Color(0xFF121212),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showQuickStartDialog = true },
                containerColor = Color(0xFFFF9800),
                contentColor = Color.Black
            ) {
                Text("▶ ابدأ الآن", fontWeight = FontWeight.Bold)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(Modifier.height(8.dp)) }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ميزانية اليوم", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { showBudgetDialog = true }) {
                            Text("${dayState.dailyBudgetMinutes / 60} سا", color = Color(0xFF90CAF9))
                        }
                        TextButton(onClick = onExportJson) { Text("نسخ", color = Color.Gray) }
                        TextButton(onClick = onImportJson) { Text("استعادة", color = Color.Gray) }
                    }
                }
            }

            item {
                BudgetBarCard(
                    budgetMinutes = dayState.dailyBudgetMinutes,
                    majorMinutes = plannedMajorMins,
                    emergencyMinutes = emergencyMins,
                    isOvertime = isOvertime
                )
            }

            if (timerState.isRunning || timerState.isPaused) {
                item {
                    Card(
                        onClick = { viewModel.setFullScreenMode(true) },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E3A2F)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("جارٍ التنفيذ: ${timerState.taskTitle}", color = Color.White, fontWeight = FontWeight.Bold)
                            Text("فتح ملء الشاشة ↗", color = Color(0xFF81C784), fontSize = 13.sp)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مهام التركيز الكبرى (${majorTasks.count { !it.isCompleted }}/3)", color = Color.White, fontWeight = FontWeight.SemiBold)
                    val canAddMajor = majorTasks.count { !it.isCompleted } < 3
                    TextButton(onClick = { showAddMajorDialog = true }, enabled = canAddMajor) {
                        Text(if (canAddMajor) "+ إضافة مهمة" else "الحد الأقصى (3)", color = if (canAddMajor) Color(0xFF64B5F6) else Color.Gray)
                    }
                }
            }

            items(majorTasks, key = { it.id }) { task ->
                TaskRowCard(
                    task = task,
                    accentColor = Color(0xFF42A5F5),
                    onStart = { viewModel.startTimerService(task) },
                    onDelete = { viewModel.deleteTask(task.id) }
                )
            }

            if (emergencyTasks.isNotEmpty()) {
                item {
                    Text("مهام طارئة اليوم", color = Color(0xFFFFB74D), fontWeight = FontWeight.SemiBold)
                }
                items(emergencyTasks, key = { it.id }) { task ->
                    TaskRowCard(
                        task = task,
                        accentColor = Color(0xFFFF9800),
                        onStart = { viewModel.startTimerService(task) },
                        onDelete = { viewModel.deleteTask(task.id) }
                    )
                }
            }

            item {
                Text("مهام سريعة (أقل من 5 دقائق)", color = Color.LightGray, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = quickTaskInput,
                        onValueChange = { quickTaskInput = it },
                        placeholder = { Text("مكالمة، إرسال ملف...", color = Color.Gray) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    Button(onClick = {
                        viewModel.addQuickTask(quickTaskInput)
                        quickTaskInput = ""
                    }) { Text("أضف") }
                }
            }

            items(quickTasks, key = { it.id }) { task ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = task.isCompleted, onCheckedChange = { viewModel.toggleQuickTask(task.id) })
                        Text(
                            text = task.title,
                            color = if (task.isCompleted) Color.Gray else Color.White,
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        )
                    }
                    TextButton(onClick = { viewModel.deleteTask(task.id) }) {
                        Text("حذف", color = Color(0xFFE57373), fontSize = 12.sp)
                    }
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    if (yesterdayTasks.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("صباح الخير! لديك ${yesterdayTasks.size} مهام من الأمس") },
            text = { Text("هل تريد نقل المهام غير المنجزة إلى ميزانية اليوم أم البدء بصفحة نظيفة؟") },
            confirmButton = {
                Button(onClick = { viewModel.resolveMorningReset(keepUnfinished = true) }) { Text("نقلها لليوم") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.resolveMorningReset(keepUnfinished = false) }) { Text("حذفها والبدء من جديد") }
            }
        )
    }

    if (showAddMajorDialog) {
        TaskInputDialog(
            dialogTitle = "إضافة مهمة تركيز كبرى",
            confirmLabel = "إضافة",
            onDismiss = { showAddMajorDialog = false },
            onConfirm = { name, mins ->
                viewModel.addMajorTask(name, mins)
                showAddMajorDialog = false
            }
        )
    }

    if (showQuickStartDialog) {
        TaskInputDialog(
            dialogTitle = "ابدأ مهمة فورية الآن",
            confirmLabel = "ابدأ العد",
            onDismiss = { showQuickStartDialog = false },
            onConfirm = { name, mins ->
                viewModel.startEmergencyTask(name, mins)
                showQuickStartDialog = false
            }
        )
    }

    if (showBudgetDialog) {
        var hours by remember { mutableIntStateOf(dayState.dailyBudgetMinutes / 60) }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("ساعات عملك المتاحة اليوم") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(onClick = { if (hours > 1) hours-- }) { Text("-") }
                    Text("$hours ساعات", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Button(onClick = { if (hours < 24) hours++ }) { Text("+") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setDailyBudgetHours(hours)
                    showBudgetDialog = false
                }) { Text("حفظ") }
            }
        )
    }
}

@Composable
private fun BudgetBarCard(budgetMinutes: Int, majorMinutes: Int, emergencyMinutes: Int, isOvertime: Boolean) {
    val used = majorMinutes + emergencyMinutes
    val remaining = (budgetMinutes - used).coerceAtLeast(0)
    val overtime = (used - budgetMinutes).coerceAtLeast(0)

    val majorFraction = (majorMinutes.toFloat() / budgetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
    val emergencyFraction = (emergencyMinutes.toFloat() / budgetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f - majorFraction)

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = if (isOvertime) "تجاوزت الميزانية بـ ${formatMinutesLabel(overtime)}" else "المتبقي: ${formatMinutesLabel(remaining)}",
                    color = if (isOvertime) Color(0xFFEF5350) else Color(0xFF81C784),
                    fontWeight = FontWeight.Bold
                )
                Text("المستخدم: ${formatMinutesLabel(used)}", color = Color.LightGray, fontSize = 13.sp)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF2E2E2E))
            ) {
                if (majorFraction > 0f) {
                    Box(modifier = Modifier.fillMaxHeight().weight(majorFraction).background(if (isOvertime) Color(0xFFE53935) else Color(0xFF42A5F5)))
                }
                if (emergencyFraction > 0f) {
                    Box(modifier = Modifier.fillMaxHeight().weight(emergencyFraction).background(Color(0xFFFF9800)))
                }
                val emptyWeight = (1f - majorFraction - emergencyFraction).coerceAtLeast(0f)
                if (emptyWeight > 0f) {
                    Spacer(modifier = Modifier.weight(emptyWeight))
                }
            }
        }
    }
}

@Composable
private fun TaskRowCard(task: BudgetTask, accentColor: Color, onStart: () -> Unit, onDelete: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    color = if (task.isCompleted) Color.Gray else Color.White,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                val timeLabel = if (task.isCompleted && task.actualMinutes != null) {
                    "أُنجزت في ${formatMinutesLabel(task.actualMinutes)} (المخطط: ${formatMinutesLabel(task.plannedMinutes)})"
                } else {
                    formatMinutesLabel(task.plannedMinutes)
                }
                Text(timeLabel, color = accentColor, fontSize = 13.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!task.isCompleted) {
                    Button(
                        onClick = onStart,
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) { Text("ابدأ", color = Color.Black, fontWeight = FontWeight.Bold) }
                }
                TextButton(onClick = onDelete) { Text("✕", color = Color.Gray) }
            }
        }
    }
}

@Composable
private fun TaskInputDialog(
    dialogTitle: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var hours by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(30) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("اسم المهمة (اختياري)") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60).forEach { preset ->
                        FilterChip(
                            selected = (hours * 60 + minutes) == preset,
                            onClick = { hours = preset / 60; minutes = preset % 60 },
                            label = { Text(if (preset == 60) "1سا" else "${preset}د") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ساعات", fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { if (hours > 0) hours-- }) { Text("-") }
                            Text("$hours", fontWeight = FontWeight.Bold)
                            TextButton(onClick = { if (hours < 12) hours++ }) { Text("+") }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("دقائق", fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { minutes = (minutes - 5).coerceAtLeast(0) }) { Text("-") }
                            Text("$minutes", fontWeight = FontWeight.Bold)
                            TextButton(onClick = { minutes = (minutes + 5).coerceAtMost(55) }) { Text("+") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val totalMins = hours * 60 + minutes
            Button(
                onClick = { onConfirm(title, totalMins) },
                enabled = totalMins > 0
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun FullScreenCountdownView(
    timerState: ActiveTimerState,
    onTogglePause: () -> Unit,
    onComplete: () -> Unit,
    onAdd15Min: () -> Unit,
    onMinimize: () -> Unit
) {
    var displayMillis by remember { mutableLongStateOf(timerState.remainingMillis) }

    LaunchedEffect(timerState.isRunning, timerState.endTimeEpochMillis, timerState.remainingMillis) {
        if (timerState.isRunning) {
            while (true) {
                displayMillis = (timerState.endTimeEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                delay(250L)
            }
        } else {
            displayMillis = timerState.remainingMillis
        }
    }

    val totalSec = displayMillis / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    val formatted = String.format(Locale.US, "%02d:%02d:%02d", h, m, s)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onMinimize) { Text("تصغير ↓", color = Color.Gray) }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(timerState.taskTitle, color = Color(0xFFB0BEC5), fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(20.dp))
            Text(
                text = formatted,
                color = if (timerState.isPaused) Color(0xFFFFB74D) else Color.White,
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold
            )
            if (timerState.isPaused) {
                Text("متوقف مؤقتاً", color = Color(0xFFFFB74D), fontSize = 14.sp)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onComplete,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50)),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Text("أنجزتها ✓ (استرداد الوقت المتبقي)", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onTogglePause, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text(if (timerState.isPaused) "استئناف" else "إيقاف مؤقت", color = Color.White)
                }
                OutlinedButton(onClick = onAdd15Min, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("+15 دقيقة", color = Color.White)
                }
            }
        }
    }
}

private fun formatMinutesLabel(totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> "${h}سا ${m}د"
        h > 0 -> "${h}سا"
        else -> "${m}د"
    }
}
