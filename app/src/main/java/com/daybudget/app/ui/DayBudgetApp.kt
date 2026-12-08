package com.daybudget.app.ui

import android.app.DatePickerDialog
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daybudget.app.model.*
import com.daybudget.app.service.TimerForegroundService
import com.daybudget.app.viewmodel.DayBudgetViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class AppPalette(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val emergency: Color,
    val success: Color,
    val danger: Color
)

fun buildPalette(settings: AppSettings): AppPalette {
    val bg = Color(settings.activeBgHex)
    return if (settings.isDarkMode) {
        AppPalette(
            isDark = true,
            bg = bg,
            card = Color.White.copy(alpha = 0.06f),
            cardBorder = Color.White.copy(alpha = 0.10f),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            accent = Color(0xFF38BDF8),
            emergency = Color(0xFFF59E0B),
            success = Color(0xFF10B981),
            danger = Color(0xFFEF4444)
        )
    } else {
        AppPalette(
            isDark = false,
            bg = bg,
            card = Color.White.copy(alpha = 0.92f),
            cardBorder = Color(0xFF0F172A).copy(alpha = 0.08f),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF64748B),
            accent = Color(0xFF0284C7),
            emergency = Color(0xFFD97706),
            success = Color(0xFF059669),
            danger = Color(0xFFDC2626)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayBudgetApp(
    viewModel: DayBudgetViewModel,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val appData by viewModel.appData.collectAsState()
    val selectedDateKey by viewModel.selectedDateKey.collectAsState()
    val timerState by viewModel.timerState.collectAsState()
    val yesterdayTasks by viewModel.unfinishedFromYesterday.collectAsState()

    val settings = appData.settings
    val palette = remember(settings) { buildPalette(settings) }
    val dayData = appData.days[selectedDateKey] ?: DayData(selectedDateKey, settings.defaultDailyBudgetMinutes)

    val todayKey = viewModel.todayKey()
    val tomorrowKey = viewModel.tomorrowKey()
    val context = LocalContext.current

    var showAddMajorSheet by remember { mutableStateOf(false) }
    var showQuickStartSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var quickTaskInput by remember { mutableStateOf("") }

    // وضع ملء الشاشة الاختياري فقط إذا فتحه المستخدم
    if (timerState.isFullScreen && (timerState.isRunning || timerState.isPaused)) {
        FullScreenCountdownView(
            timerState = timerState,
            palette = palette,
            onTogglePause = { viewModel.sendTimerAction(TimerForegroundService.ACTION_TOGGLE_PAUSE) },
            onComplete = { viewModel.sendTimerAction(TimerForegroundService.ACTION_COMPLETE) },
            onAdd15Min = { viewModel.sendTimerAction(TimerForegroundService.ACTION_ADD_15M) },
            onMinimize = { viewModel.setFullScreenMode(false) }
        )
        return
    }

    val majorTasks = dayData.tasks.filter { it.type == TaskType.MAJOR }
    val emergencyTasks = dayData.tasks.filter { it.type == TaskType.EMERGENCY }
    val quickTasks = dayData.tasks.filter { it.type == TaskType.QUICK }

    val timedMajorMins = majorTasks.sumOf { it.effectiveBudgetMinutes }
    val emergencyMins = emergencyTasks.sumOf { it.effectiveBudgetMinutes }
    val hasTimedTasks = majorTasks.any { it.useTimer } || emergencyTasks.isNotEmpty()
    val totalUsedMins = timedMajorMins + emergencyMins
    val isOvertime = totalUsedMins > dayData.dailyBudgetMinutes

    val openDatePicker = {
        val cal = parseDateKeyToCalendar(selectedDateKey)
        DatePickerDialog(
            context,
            { _, y, m, d ->
                val picked = Calendar.getInstance().apply { set(y, m, d) }
                val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(picked.time)
                viewModel.selectDate(key)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Scaffold(
        containerColor = palette.bg,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showQuickStartSheet = true },
                containerColor = palette.emergency,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("ابدأ الآن", fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
            item { Spacer(Modifier.height(6.dp)) }

            // شريط العنوان والإعدادات
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ميزانية اليوم",
                            color = palette.textPrimary,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = formatArabicDate(selectedDateKey),
                            color = palette.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = {
                                viewModel.updateSettings { it.copy(isDarkMode = !it.isDarkMode) }
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = palette.card,
                                contentColor = palette.accent
                            )
                        ) {
                            Icon(
                                imageVector = if (settings.isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "تبديل الوضع"
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { showSettingsSheet = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = palette.card,
                                contentColor = palette.textPrimary
                            )
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "الإعدادات")
                        }
                    }
                }
            }

            // شريط اختيار التاريخ (اليوم / غداً / اختيار تاريخ)
            item {
                DateSwitcherBar(
                    selectedDateKey = selectedDateKey,
                    todayKey = todayKey,
                    tomorrowKey = tomorrowKey,
                    todayCount = appData.days[todayKey]?.tasks?.count { !it.isCompleted } ?: 0,
                    tomorrowCount = appData.days[tomorrowKey]?.tasks?.count { !it.isCompleted } ?: 0,
                    palette = palette,
                    onSelectToday = { viewModel.selectDate(todayKey) },
                    onSelectTomorrow = { viewModel.selectDate(tomorrowKey) },
                    onPickDate = openDatePicker
                )
            }

            // شريط الميزانية الزمنية (مدمج وهادئ إذا لم توجد مهام بمؤقت)
            item {
                BudgetBarCard(
                    budgetMinutes = dayData.dailyBudgetMinutes,
                    majorMinutes = timedMajorMins,
                    emergencyMinutes = emergencyMins,
                    hasTimedTasks = hasTimedTasks,
                    isOvertime = isOvertime,
                    palette = palette,
                    onOpenSettings = { showSettingsSheet = true }
                )
            }

            // بطاقة المؤقت النشط (تظهر كشريط تحكم سريع، والعد يظهر في شريط التنبيهات عند الخروج)
            if (timerState.isRunning || timerState.isPaused) {
                item {
                    ActiveTimerBanner(
                        timerState = timerState,
                        palette = palette,
                        onTogglePause = { viewModel.sendTimerAction(TimerForegroundService.ACTION_TOGGLE_PAUSE) },
                        onComplete = { viewModel.sendTimerAction(TimerForegroundService.ACTION_COMPLETE) },
                        onOpenFullScreen = { viewModel.setFullScreenMode(true) }
                    )
                }
            }

            // قسم مهام التركيز الكبرى
            item {
                val activeMajor = majorTasks.count { !it.isCompleted }
                val canAddMajor = activeMajor < settings.maxMajorTasks
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.StarOutline, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        Text(
                            text = "مهام التركيز الكبرى ($activeMajor/${settings.maxMajorTasks})",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    FilledTonalButton(
                        onClick = { showAddMajorSheet = true },
                        enabled = canAddMajor,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.accent.copy(alpha = 0.16f),
                            contentColor = palette.accent
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (canAddMajor) "مهمة جديدة" else "الحد الأقصى", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (majorTasks.isEmpty()) {
                item {
                    Surface(
                        color = palette.card,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لا توجد مهام كبرى لهذا اليوم بعد. اضغط "مهمة جديدة" للتخطيط.",
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(majorTasks, key = { it.id }) { task ->
                    TaskRowCard(
                        task = task,
                        palette = palette,
                        onStartTimer = { viewModel.startTimerService(task, selectedDateKey) },
                        onToggleComplete = { viewModel.toggleTaskCompletion(task.id) },
                        onDelete = { viewModel.deleteTask(task.id) }
                    )
                }
            }

            // المهام الطارئة
            if (emergencyTasks.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = palette.emergency, modifier = Modifier.size(18.dp))
                        Text("مهام طارئة اليوم", color = palette.emergency, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
                items(emergencyTasks, key = { it.id }) { task ->
                    TaskRowCard(
                        task = task,
                        palette = palette,
                        onStartTimer = { viewModel.startTimerService(task, selectedDateKey) },
                        onToggleComplete = { viewModel.toggleTaskCompletion(task.id) },
                        onDelete = { viewModel.deleteTask(task.id) }
                    )
                }
            }

            // قسم المهام القصيرة جداً (قائمة شطب وعلامة X بدون وقت)
            item {
                val hasCompletedQuick = quickTasks.any { it.isCompleted }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        Text("مهام قصيرة جداً (قائمة شطب)", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    if (hasCompletedQuick) {
                        TextButton(onClick = { viewModel.clearCompletedQuickTasks() }) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.danger)
                            Spacer(Modifier.width(4.dp))
                            Text("تنظيف المكتمل", color = palette.danger, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = quickTaskInput,
                        onValueChange = { quickTaskInput = it },
                        placeholder = { Text("مكالمة سريعة، إرسال ملف...", color = palette.textSecondary, fontSize = 14.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.cardBorder,
                            focusedContainerColor = palette.card,
                            unfocusedContainerColor = palette.card
                        )
                    )
                    FilledIconButton(
                        onClick = {
                            viewModel.addQuickTask(quickTaskInput)
                            quickTaskInput = ""
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(54.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = palette.accent,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "إضافة")
                    }
                }
            }

            items(quickTasks, key = { it.id }) { task ->
                QuickTaskRow(
                    task = task,
                    palette = palette,
                    onToggle = { viewModel.toggleTaskCompletion(task.id) },
                    onDelete = { viewModel.deleteTask(task.id) }
                )
            }

            item { Spacer(Modifier.height(92.dp)) }
        }
    }

    // نافذة التصفير الصباحي الذكي (تحفظ خطط المستقبل وتعرض مهام الأمس فقط)
    if (yesterdayTasks.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = if (palette.isDark) Color(0xFF1E293B) else Color.White,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("صباح الخير! لديك ${yesterdayTasks.size} مهام من الأمس", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد نقل المهام غير المنجزة من الأمس إلى قائمة اليوم؟ (خططك للأيام القادمة محفوظة بأمان).") },
            confirmButton = {
                Button(
                    onClick = { viewModel.resolveMorningReset(keepUnfinished = true) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                ) { Text("نقلها لليوم", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.resolveMorningReset(keepUnfinished = false) }) {
                    Text("البدء بصفحة نظيفة", color = palette.textSecondary)
                }
            }
        )
    }

    // نافذة إضافة مهمة كبرى (BottomSheet أنيقة)
    if (showAddMajorSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddMajorSheet = false },
            containerColor = if (palette.isDark) Color(0xFF162032) else Color.White,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            AddTaskSheetContent(
                title = "إضافة مهمة تركيز كبرى",
                confirmLabel = "حفظ المهمة",
                forceTimer = false,
                palette = palette,
                onConfirm = { name, cat, useTimer, mins ->
                    viewModel.addMajorTask(name, cat, useTimer, mins)
                    showAddMajorSheet = false
                }
            )
        }
    }

    // نافذة "ابدأ الآن" (مهمة طارئة فورية بمؤقت)
    if (showQuickStartSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQuickStartSheet = false },
            containerColor = if (palette.isDark) Color(0xFF162032) else Color.White,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            AddTaskSheetContent(
                title = "ابدأ جلسة فورية الآن",
                confirmLabel = "ابدأ العد في الإشعارات",
                forceTimer = true,
                palette = palette,
                onConfirm = { name, cat, _, mins ->
                    viewModel.startEmergencyTask(name, cat, mins)
                    showQuickStartSheet = false
                }
            )
        }
    }

    // نافذة الإعدادات وتخصيص المظهر والألوان
    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = if (palette.isDark) Color(0xFF162032) else Color.White,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            SettingsSheetContent(
                settings = settings,
                currentBudgetHours = dayData.dailyBudgetMinutes / 60,
                palette = palette,
                onBudgetHoursChange = { viewModel.setDailyBudgetHoursForSelectedDay(it) },
                onMaxMajorChange = { newMax ->
                    viewModel.updateSettings { it.copy(maxMajorTasks = newMax.coerceIn(1, 7)) }
                },
                onToggleDarkMode = { isDark ->
                    viewModel.updateSettings { it.copy(isDarkMode = isDark) }
                },
                onSelectBgColor = { hex ->
                    viewModel.updateSettings {
                        if (it.isDarkMode) it.copy(darkBgHex = hex) else it.copy(lightBgHex = hex)
                    }
                },
                onExportJson = {
                    showSettingsSheet = false
                    onExportJson()
                },
                onImportJson = {
                    showSettingsSheet = false
                    onImportJson()
                }
            )
        }
    }
}

@Composable
private fun DateSwitcherBar(
    selectedDateKey: String,
    todayKey: String,
    tomorrowKey: String,
    todayCount: Int,
    tomorrowCount: Int,
    palette: AppPalette,
    onSelectToday: () -> Unit,
    onSelectTomorrow: () -> Unit,
    onPickDate: () -> Unit
) {
    val isCustomDate = selectedDateKey != todayKey && selectedDateKey != tomorrowKey
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DateChipButton(
            label = if (todayCount > 0) "اليوم ($todayCount)" else "اليوم",
            selected = selectedDateKey == todayKey,
            palette = palette,
            modifier = Modifier.weight(1f),
            onClick = onSelectToday
        )
        DateChipButton(
            label = if (tomorrowCount > 0) "غداً ($tomorrowCount)" else "غداً",
            selected = selectedDateKey == tomorrowKey,
            palette = palette,
            modifier = Modifier.weight(1f),
            onClick = onSelectTomorrow
        )
        DateChipButton(
            label = if (isCustomDate) selectedDateKey.substring(5) else "تاريخ آخر",
            icon = Icons.Rounded.CalendarMonth,
            selected = isCustomDate,
            palette = palette,
            modifier = Modifier.weight(1f),
            onClick = onPickDate
        )
    }
}

@Composable
private fun DateChipButton(
    label: String,
    selected: Boolean,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) palette.accent else palette.card,
        label = "chipBg"
    )
    val contentColor = if (selected) Color.White else palette.textPrimary

    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = if (selected) null else BorderStroke(1.dp, palette.cardBorder),
        modifier = modifier.height(42.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = contentColor,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BudgetBarCard(
    budgetMinutes: Int,
    majorMinutes: Int,
    emergencyMinutes: Int,
    hasTimedTasks: Boolean,
    isOvertime: Boolean,
    palette: AppPalette,
    onOpenSettings: () -> Unit
) {
    val used = majorMinutes + emergencyMinutes
    val remaining = (budgetMinutes - used).coerceAtLeast(0)
    val overtime = (used - budgetMinutes).coerceAtLeast(0)

    val majorFraction by animateFloatAsState(
        targetValue = (majorMinutes.toFloat() / budgetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f),
        label = "majorFrac"
    )
    val emergencyFraction by animateFloatAsState(
        targetValue = (emergencyMinutes.toFloat() / budgetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f - majorFraction),
        label = "emergFrac"
    )

    Surface(
        onClick = onOpenSettings,
        color = palette.card,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!hasTimedTasks) {
            // عرض مدمج وهادئ عند عدم وجود مهام بمؤقت
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    Text("ميزانية الوقت المتاحة: ${formatMinutesLabel(budgetMinutes)}", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Text("بدون مؤقتات", color = palette.textSecondary, fontSize = 12.sp)
            }
        } else {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isOvertime) "تجاوزت الميزانية بـ ${formatMinutesLabel(overtime)}" else "المتبقي: ${formatMinutesLabel(remaining)}",
                        color = if (isOvertime) palette.danger else palette.success,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "${formatMinutesLabel(used)} / ${formatMinutesLabel(budgetMinutes)}",
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f))
                ) {
                    if (majorFraction > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(majorFraction)
                                .background(if (isOvertime) palette.danger else palette.accent)
                        )
                    }
                    if (emergencyFraction > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(emergencyFraction)
                                .background(palette.emergency)
                        )
                    }
                    val emptyWeight = (1f - majorFraction - emergencyFraction).coerceAtLeast(0f)
                    if (emptyWeight > 0.001f) {
                        Spacer(modifier = Modifier.weight(emptyWeight))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveTimerBanner(
    timerState: ActiveTimerState,
    palette: AppPalette,
    onTogglePause: () -> Unit,
    onComplete: () -> Unit,
    onOpenFullScreen: () -> Unit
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
    val formatted = String.format(Locale.US, "%02d:%02d:%02d", totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(palette.accent.copy(alpha = 0.22f), palette.success.copy(alpha = 0.18f))
                )
            )
            .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(timerState.taskTitle, color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("العد التنازلي ظاهر الآن في شريط التنبيهات", color = palette.textSecondary, fontSize = 11.sp)
                }
                Text(
                    text = formatted,
                    color = if (timerState.isPaused) palette.emergency else palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onComplete,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.success),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text("أنجزتها", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onTogglePause,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.cardBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (timerState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = palette.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                OutlinedButton(
                    onClick = onOpenFullScreen,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.cardBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = "ملء الشاشة", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TaskRowCard(
    task: BudgetTask,
    palette: AppPalette,
    onStartTimer: () -> Unit,
    onToggleComplete: () -> Unit,
    onDelete: () -> Unit
) {
    val catColor = if (task.type == TaskType.EMERGENCY) palette.emergency else Color(DefaultCategories.colorFor(task.category))

    Surface(
        color = palette.card,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = catColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(categoryIcon(task.category), contentDescription = null, tint = catColor, modifier = Modifier.size(13.dp))
                            Text(task.category, color = catColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (task.useTimer) {
                        val timeText = if (task.isCompleted && task.actualMinutes != null) {
                            "أُنجزت في ${formatMinutesLabel(task.actualMinutes)}"
                        } else {
                            formatMinutesLabel(task.plannedMinutes)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(13.dp))
                            Text(timeText, color = palette.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    text = task.title,
                    color = if (task.isCompleted) palette.textSecondary else palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!task.isCompleted) {
                    if (task.useTimer) {
                        FilledTonalButton(
                            onClick = onStartTimer,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = catColor.copy(alpha = 0.2f),
                                contentColor = catColor
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("ابدأ", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    } else {
                        IconButton(onClick = onToggleComplete) {
                            Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = "إنجاز", tint = catColor)
                        }
                    }
                } else {
                    IconButton(onClick = onToggleComplete) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "مكتمل", tint = palette.success)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = palette.textSecondary.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun QuickTaskRow(
    task: BudgetTask,
    palette: AppPalette,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onToggle,
        color = palette.card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (task.isCompleted) palette.danger.copy(alpha = 0.18f) else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (task.isCompleted) palette.danger else palette.textSecondary.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (task.isCompleted) {
                        Icon(Icons.Rounded.Close, contentDescription = "تم الشطب", tint = palette.danger, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = task.title,
                    color = if (task.isCompleted) palette.textSecondary else palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = palette.textSecondary.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AddTaskSheetContent(
    title: String,
    confirmLabel: String,
    forceTimer: Boolean,
    palette: AppPalette,
    onConfirm: (String, String, Boolean, Int) -> Unit
) {
    var taskName by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(DefaultCategories.all.first().label) }
    var useTimer by remember { mutableStateOf(forceTimer) }
    var hours by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(30) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(title, color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = taskName,
            onValueChange = { taskName = it },
            label = { Text("اسم المهمة (اختياري)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary,
                focusedBorderColor = palette.accent,
                unfocusedBorderColor = palette.cardBorder
            )
        )

        // اختيار التصنيف
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("التصنيف", color = palette.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DefaultCategories.all.forEach { preset ->
                    val isSelected = selectedCategory == preset.label
                    val c = Color(preset.colorHex)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedCategory = preset.label
                            if (!forceTimer) useTimer = preset.defaultUseTimer
                        },
                        leadingIcon = {
                            Icon(categoryIcon(preset.label), contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(preset.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.copy(alpha = 0.22f),
                            selectedLabelColor = c,
                            selectedLeadingIconColor = c
                        )
                    )
                }
            }
        }

        if (!forceTimer) {
            Surface(
                color = palette.card,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                        Column {
                            Text("تفعيل المؤقت والوقت المتبقي", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("تلقائي للرياضة والمراجعة، واختياري للبقية", color = palette.textSecondary, fontSize = 11.sp)
                        }
                    }
                    Switch(checked = useTimer, onCheckedChange = { useTimer = it })
                }
            }
        }

        if (useTimer || forceTimer) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { preset ->
                        FilterChip(
                            selected = (hours * 60 + minutes) == preset,
                            onClick = { hours = preset / 60; minutes = preset % 60 },
                            label = { Text(if (preset == 60) "1سا" else "${preset}د") }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    NumberStepper(label = "ساعات", value = hours, onMinus = { if (hours > 0) hours-- }, onPlus = { if (hours < 12) hours++ }, palette = palette)
                    NumberStepper(label = "دقائق", value = minutes, onMinus = { minutes = (minutes - 5).coerceAtLeast(0) }, onPlus = { minutes = (minutes + 5).coerceAtMost(55) }, palette = palette)
                }
            }
        }

        val totalMins = hours * 60 + minutes
        Button(
            onClick = { onConfirm(taskName, selectedCategory, useTimer || forceTimer, totalMins) },
            enabled = !(useTimer || forceTimer) || totalMins > 0,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (forceTimer) palette.emergency else palette.accent),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(confirmLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
private fun SettingsSheetContent(
    settings: AppSettings,
    currentBudgetHours: Int,
    palette: AppPalette,
    onBudgetHoursChange: (Int) -> Unit,
    onMaxMajorChange: (Int) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectBgColor: (Long) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    val colorOptions = if (settings.isDarkMode) BackgroundPalettes.darkOptions else BackgroundPalettes.lightOptions

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("الإعدادات والمظهر", color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)

        // الوضع الليلي والنهاري
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DateChipButton(
                label = "الوضع الليلي",
                icon = Icons.Rounded.DarkMode,
                selected = settings.isDarkMode,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onToggleDarkMode(true) }
            )
            DateChipButton(
                label = "الوضع النهاري",
                icon = Icons.Rounded.LightMode,
                selected = !settings.isDarkMode,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = { onToggleDarkMode(false) }
            )
        }

        // تخصيص لون الخلفية
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Text("تخصيص لون الخلفية", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                colorOptions.forEach { option ->
                    val isSelected = settings.activeBgHex == option.hex
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(option.hex))
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) palette.accent else palette.textSecondary.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .clickable { onSelectBgColor(option.hex) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                        Text(option.name, color = palette.textSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        // تعديل عدد المهام الكبرى وساعات الميزانية
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            NumberStepper(
                label = "عدد المهام الكبرى (1-7)",
                value = settings.maxMajorTasks,
                onMinus = { if (settings.maxMajorTasks > 1) onMaxMajorChange(settings.maxMajorTasks - 1) },
                onPlus = { if (settings.maxMajorTasks < 7) onMaxMajorChange(settings.maxMajorTasks + 1) },
                palette = palette
            )
            NumberStepper(
                label = "ساعات اليوم",
                value = currentBudgetHours,
                onMinus = { if (currentBudgetHours > 1) onBudgetHoursChange(currentBudgetHours - 1) },
                onPlus = { if (currentBudgetHours < 24) onBudgetHoursChange(currentBudgetHours + 1) },
                palette = palette
            )
        }

        // النسخ الاحتياطي والاستعادة
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onExportJson,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.textPrimary)
                Spacer(Modifier.width(6.dp))
                Text("نسخ احتياطي", color = palette.textPrimary, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = onImportJson,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.cardBorder),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.textPrimary)
                Spacer(Modifier.width(6.dp))
                Text("استعادة ملف", color = palette.textPrimary, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun NumberStepper(
    label: String,
    value: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    palette: AppPalette
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = palette.textSecondary, fontSize = 12.sp)
        Surface(
            color = palette.card,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.cardBorder)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                TextButton(onClick = onMinus) { Text("-", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.accent) }
                Text("$value", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                TextButton(onClick = onPlus) { Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.accent) }
            }
        }
    }
}

@Composable
private fun FullScreenCountdownView(
    timerState: ActiveTimerState,
    palette: AppPalette,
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
    val formatted = String.format(Locale.US, "%02d:%02d:%02d", totalSec / 3600, (totalSec % 3600) / 60, totalSec % 60)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = onMinimize, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.CloseFullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("تصغير")
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(timerState.taskTitle, color = palette.textSecondary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(20.dp))
            Text(
                text = formatted,
                color = if (timerState.isPaused) palette.emergency else palette.textPrimary,
                fontSize = 62.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (timerState.isPaused) "متوقف مؤقتاً" else "يعمل في شريط التنبيهات عند الخروج",
                color = palette.textSecondary,
                fontSize = 13.sp
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onComplete,
                colors = ButtonDefaults.buttonColors(containerColor = palette.success),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("أنجزتها (استرداد الوقت المتبقي)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onTogglePause,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(if (timerState.isPaused) "استئناف" else "إيقاف مؤقت", color = palette.textPrimary)
                }
                OutlinedButton(
                    onClick = onAdd15Min,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("+15 دقيقة", color = palette.textPrimary)
                }
            }
        }
    }
}

private fun categoryIcon(category: String): ImageVector = when (category) {
    "رياضة" -> Icons.Rounded.FitnessCenter
    "مراجعة" -> Icons.Rounded.MenuBook
    "عمل" -> Icons.Rounded.WorkOutline
    else -> Icons.Rounded.StarOutline
}

private fun parseDateKeyToCalendar(dateKey: String): Calendar {
    val cal = Calendar.getInstance()
    runCatching {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)
        if (date != null) cal.time = date
    }
    return cal
}

private fun formatArabicDate(dateKey: String): String {
    return runCatching {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey) ?: return dateKey
        SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(date)
    }.getOrDefault(dateKey)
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
