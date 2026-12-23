
package com.focusflow.studentplanner

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import java.util.Calendar
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.unit.sp

enum class AppTab(
    val title: String,
    val icon: String
) {
    HOME("Home", "home"),
    TASKS("Tasks", "tasks"),
    FOCUS("Focus", "timer"),
    CALENDAR("Calendar", "calendar"),
    PROFILE("Profile", "profile")
}

val Context.dataStore by preferencesDataStore(name = "focusflow_tasks")

val TASKS_KEY = stringPreferencesKey("saved_tasks")
val TIMER_END = longPreferencesKey("timer_end")
val TIMER_REMAINING = longPreferencesKey("timer_remaining")
val TIMER_BREAK = booleanPreferencesKey("timer_break")
val TIMER_RUNNING = booleanPreferencesKey("timer_running")
val TIMER_SESSIONS = intPreferencesKey("timer_sessions")
val CUSTOM_FOCUS = longPreferencesKey("custom_focus")
val CUSTOM_BREAK = longPreferencesKey("custom_break")

const val FOCUS_SECONDS = 25 * 60L
const val BREAK_SECONDS = 5 * 60L

private val AppBg = Color(0xFF090B18)
private val AppCard = Color(0xFF171A30)
private val AppPurple = Color(0xFF9B72FF)
private val AppMuted = Color(0xFFAAAAC0)

data class FocusTask(
    val id: Long,
    val title: String,
    val priority: String,
    val done: Boolean
)

private fun decodeTasks(value: String?): List<FocusTask> {
    return try {
        val array = JSONArray(value ?: "[]")
        List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            FocusTask(
                id = obj.optLong("id"),
                title = obj.optString("title"),
                priority = obj.optString("priority", "Medium"),
                done = obj.optBoolean("done")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

private fun encodeTasks(tasks: List<FocusTask>): String {
    val array = JSONArray()
    tasks.forEach { task ->
        array.put(
            JSONObject().apply {
                put("id", task.id)
                put("title", task.title)
                put("priority", task.priority)
                put("done", task.done)
            }
        )
    }
    return array.toString()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (
    android.os.Build.VERSION.SDK_INT >= 33 &&
    checkSelfPermission(
        android.Manifest.permission.POST_NOTIFICATIONS
    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
) {
    requestPermissions(
        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
        101
    )
        }
        setContent {
            FocusFlowApp()
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    cardColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                value,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                color = AppMuted,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusFlowApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var selectedTab by remember {
    mutableStateOf(AppTab.HOME)
    }
    
    val alarmManager = context.getSystemService(
    Context.ALARM_SERVICE
) as AlarmManager

fun scheduleReminder(task: FocusTask, timeInMillis: Long) {

    if (android.os.Build.VERSION.SDK_INT >= 31 &&
        !alarmManager.canScheduleExactAlarms()
    ) {
        val settingsIntent = Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:${context.packageName}")
        )

        context.startActivity(settingsIntent)
        return
    }

    val intent = Intent(context, ReminderReceiver::class.java).apply {
        putExtra("task_title", task.title)
    }

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        task.id.toInt(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    android.util.Log.d(
    "FocusFlow",
    "Reminder scheduled for: $timeInMillis"
    )

    alarmManager.setExactAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP,
        timeInMillis,
        pendingIntent
    )
    android.util.Log.d(
    "FocusFlow",
    "Alarm successfully scheduled"
)
}

    val preferences by context.dataStore.data.collectAsState(
        initial = emptyPreferences()
    )

    val tasks = decodeTasks(preferences[TASKS_KEY])
    .sortedBy { 
        when (it.priority) {
            "High" -> 0
            "Medium" -> 1
            else -> 2
        }
    }
    val customFocus = preferences[CUSTOM_FOCUS] ?: FOCUS_SECONDS
    val customBreak = preferences[CUSTOM_BREAK] ?: BREAK_SECONDS

    var taskName by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("Medium") }
    var reminderTask by remember { mutableStateOf<FocusTask?>(null) }
    var reminderTime by remember { mutableLongStateOf(0L) }
    var editingTask by remember { mutableStateOf<FocusTask?>(null) }
    var editTaskName by remember { mutableStateOf("") }
    var editPriority by remember { mutableStateOf("Medium") }

    var isBreak by remember { mutableStateOf(false) }
    var isRunning by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableLongStateOf(FOCUS_SECONDS) }
    var endTime by remember { mutableLongStateOf(0L) }
    var sessions by remember { mutableIntStateOf(0) }
    var timerReady by remember { mutableStateOf(false) }
    var showCustomTimer by remember { mutableStateOf(false) }
    var focusInput by remember { mutableStateOf("25") }
    var breakInput by remember { mutableStateOf("5") }

    val completed = tasks.count { it.done }
    val progress = if (tasks.isEmpty()) 0f
        else completed.toFloat() / tasks.size

    fun saveTasks(updated: List<FocusTask>) {
        scope.launch {
            context.dataStore.edit {
                it[TASKS_KEY] = encodeTasks(updated)
            }
        }
    }
    
    fun updateTask(updatedTask: FocusTask) {
    saveTasks(
        tasks.map {
            if (it.id == updatedTask.id) updatedTask else it
        }
    )
    }

    fun saveTimer(
        remaining: Long,
        running: Boolean,
        end: Long,
        breakMode: Boolean,
        sessionCount: Int
    ) {
        scope.launch {
            context.dataStore.edit {
                it[TIMER_REMAINING] = remaining
                it[TIMER_RUNNING] = running
                it[TIMER_END] = end
                it[TIMER_BREAK] = breakMode
                it[TIMER_SESSIONS] = sessionCount
            }
        }
    }
    fun scheduleTimerAlarm(endTime: Long) {
    val intent = Intent(context, TimerReceiver::class.java).apply {
        action = "TIMER_COMPLETE"
    }

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        5001,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
    )

    if (
        android.os.Build.VERSION.SDK_INT >= 31 &&
        !alarmManager.canScheduleExactAlarms()
    ) {
        return
    }

    alarmManager.setExactAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP,
        endTime,
        pendingIntent
    )
    }
    
    fun cancelTimerAlarm() {
    val intent = Intent(context, TimerReceiver::class.java).apply {
        action = "TIMER_COMPLETE"
    }

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        5001,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or
            PendingIntent.FLAG_IMMUTABLE
    )

    alarmManager.cancel(pendingIntent)
    }

    LaunchedEffect(Unit) {
        val saved = context.dataStore.data.first()

        isBreak = saved[TIMER_BREAK] ?: false
        sessions = saved[TIMER_SESSIONS] ?: 0

        val savedRunning = saved[TIMER_RUNNING] ?: false
        val savedEnd = saved[TIMER_END] ?: 0L
        val savedRemaining = saved[TIMER_REMAINING]
    ?: if (isBreak) customBreak else customFocus

        if (savedRunning && savedEnd > 0L) {
            secondsLeft = (
                (savedEnd - System.currentTimeMillis() + 999) / 1000
            ).coerceAtLeast(0L)
            endTime = savedEnd
            isRunning = secondsLeft > 0L
        } else {
            secondsLeft = savedRemaining
            endTime = 0L
            isRunning = false
        }

        if (savedRunning && savedEnd > 0L &&
        savedEnd <= System.currentTimeMillis()
        ) {
            val completeIntent = Intent(
                context,
                TimerReceiver::class.java
            ).apply {
                action = "TIMER_COMPLETE"
            }

            context.sendBroadcast(completeIntent)
        }

        timerReady = true
    }

    LaunchedEffect(isRunning, endTime, timerReady) {
        if (isRunning && timerReady) {
            while (true) {
                val remaining = (
                    (endTime - System.currentTimeMillis() + 999) / 1000
                ).coerceAtLeast(0L)

                secondsLeft = remaining

                if (remaining <= 0L) {
                   isRunning = false
                   endTime = 0L
                   break
                }

                delay(250)
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AppPurple,
            background = AppBg,
            surface = AppCard,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = AppBg,
            bottomBar = {
    NavigationBar(
    containerColor = AppCard,
    modifier = Modifier.height(76.dp)
) {
        AppTab.values().forEach { tab ->
            NavigationBarItem(
                selected = selectedTab == tab,
                onClick = {
                    selectedTab = tab
                },
                icon = {
                    Text(
                        when (tab) {
                            AppTab.HOME -> "⌂"
                            AppTab.TASKS -> "☷"
                            AppTab.FOCUS -> "◷"
                            AppTab.CALENDAR -> "▦"
                            AppTab.PROFILE -> "●"
                        },
                        fontSize = 24.sp
                    )
                },
                label = {
                    Text(tab.title)
                }
            )
        }
    }
},
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "FocusFlow",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Make every moment count",
                                color = AppMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = AppBg,
                        titleContentColor = Color.White
                    )
                )
            }
        ) { padding ->
            if (selectedTab == AppTab.HOME) {
            if (editingTask != null) {
    AlertDialog(
        onDismissRequest = { editingTask = null },
        title = { Text("Edit Task") },
        text = {
            Column {
                OutlinedTextField(
                    value = editTaskName,
                    onValueChange = { editTaskName = it },
                    label = { Text("Task name") }
                )
                Spacer(Modifier.height(10.dp))
                listOf("Low", "Medium", "High").forEach {
                    FilterChip(
                        selected = editPriority == it,
                        onClick = { editPriority = it },
                        label = { Text(it) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                editingTask?.let {
                    updateTask(
                        it.copy(
                            title = editTaskName.trim(),
                            priority = editPriority
                        )
                    )
                }
                editingTask = null
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = { editingTask = null }) {
                Text("Cancel")
            }
        }
    )
            }
            if (showCustomTimer) {
    AlertDialog(
        onDismissRequest = { showCustomTimer = false },
        title = { Text("Customize Timer") },
        text = {
            Column {
                OutlinedTextField(
                    value = focusInput,
                    onValueChange = { focusInput = it },
                    label = { Text("Focus time (minutes)") },
                    singleLine = true
                )

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = breakInput,
                    onValueChange = { breakInput = it },
                    label = { Text("Break time (minutes)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val focus = focusInput.toLongOrNull()
                    val breakTime = breakInput.toLongOrNull()

                    if (
                        focus != null &&
                        breakTime != null &&
                        focus in 1..180 &&
                        breakTime in 1..60
                    ) {
                        scope.launch {
                            context.dataStore.edit {
                                it[CUSTOM_FOCUS] = focus * 60L
                                it[CUSTOM_BREAK] = breakTime * 60L
                            }
                        }

                        if (!isRunning) {
                            secondsLeft = if (isBreak)
                                breakTime * 60L
                            else
                                focus * 60L

                            saveTimer(
                                secondsLeft,
                                false,
                                0L,
                                isBreak,
                                sessions
                            )
                        }

                        showCustomTimer = false
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Enter valid time",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { showCustomTimer = false }
            ) {
                Text("Cancel")
            }
        }
    )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Your productivity",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Small steps. Big achievements.",
                        color = AppMuted
                    )
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = AppCard
                        ),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            Text("DAILY PROGRESS", color = AppPurple)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "$completed / ${tasks.size} tasks completed",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(14.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(9.dp),
                                color = AppPurple,
                                trackColor = Color(0xFF30314B)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${(progress * 100).toInt()}% completed",
                                color = AppMuted
                            )
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard(
                            "TOTAL",
                            tasks.size.toString(),
                            AppCard,
                            Modifier.weight(1f)
                        )
                        StatCard(
                            "DONE",
                            completed.toString(),
                            AppCard,
                            Modifier.weight(1f)
                        )
                        StatCard(
                            "PENDING",
                            (tasks.size - completed).toString(),
                            AppCard,
                            Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF211B40)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                if (isBreak) "BREAK TIME" else "FOCUS SESSION",
                                color = Color(0xFFB99AFF),
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "%02d:%02d".format(
                                    secondsLeft / 60,
                                    secondsLeft % 60
                                ),
                                style = MaterialTheme.typography.displayLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )

                            Text(
                                if (isRunning) "Stay focused..."
                                else "Session $sessions completed",
                                color = AppMuted
                            )

                            Spacer(Modifier.height(18.dp))

                            LinearProgressIndicator(
                                progress = {
                                    val total = if (isBreak)
                                         customBreak else customFocus
                                    1f - (secondsLeft.toFloat() / total)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = AppPurple,
                                trackColor = Color(0xFF40345E)
                            )

                            Spacer(Modifier.height(18.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    enabled = timerReady,
                                    onClick = {
                                        if (isRunning) {
                                            val remaining = (
                                                (endTime - System.currentTimeMillis() + 999) / 1000
                                            ).coerceAtLeast(0L)

                                            secondsLeft = remaining
                                            isRunning = false
                                            endTime = 0L

                                            cancelTimerAlarm()

                                            saveTimer(
                                                remaining,
                                                false,
                                                0L,
                                                isBreak,
                                                sessions
                                            )
                                        } else if (secondsLeft > 0L) {
                                            endTime =
                                                System.currentTimeMillis() +
                                                secondsLeft * 1000L

                                            isRunning = true
                                            
                                            scheduleTimerAlarm(endTime)

                                            saveTimer(
                                                secondsLeft,
                                                true,
                                                endTime,
                                                isBreak,
                                                sessions
                                            )
                                        }
                                    }
                                ) {
                                    Text(if (isRunning) "Pause" else "Start")
                                }

                                OutlinedButton(
                                    enabled = timerReady,
                                    onClick = {
                                        isRunning = false
                                        endTime = 0L
                                        secondsLeft = if (isBreak)
                                          customBreak else customFocus

                                        cancelTimerAlarm()

                                        saveTimer(
                                            secondsLeft,
                                            false,
                                            0L,
                                            isBreak,
                                            sessions
                                        )
                                    }
                                ) {
                                    Text("Reset")
                                }
                            }

                            TextButton(
                                enabled = timerReady && !isRunning,
                                onClick = {
                                    isBreak = !isBreak
                                    cancelTimerAlarm()
                                    
                                    secondsLeft = if (isBreak)
                                       customBreak else customFocus

                                    saveTimer(
                                        secondsLeft,
                                        false,
                                        0L,
                                        isBreak,
                                        sessions
                                    )
                                }
                            ) {
                                Text(
                                    if (isBreak) "Switch to Focus"
                                    else "Switch to Break",
                                    color = Color(0xFFB99AFF)
                                )
                            }
                        }
                    }
                }
                                item {
                    TextButton(
                        enabled = timerReady && !isRunning,
                        onClick = {
                            focusInput = (customFocus / 60L).toString()
                            breakInput = (customBreak / 60L).toString()
                            showCustomTimer = true
                        }
                    ) {
                        Text(
                            "⚙ Customize Timer",
                            color = AppPurple
                        )
                    }
                                }

                item {
                    Text(
                        "Add a new task",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = taskName,
                        onValueChange = { taskName = it },
                        placeholder = { Text("What do you want to do?") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true
                    )

                    Spacer(Modifier.height(10.dp))
                    Text("Priority", color = AppMuted)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Low", "Medium", "High").forEach {
                            FilterChip(
                                selected = priority == it,
                                onClick = { priority = it },
                                label = { Text(it) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = {
                            if (taskName.isNotBlank()) {
                                val newTask = FocusTask(
                                    id = System.currentTimeMillis(),
                                    title = taskName.trim(),
                                    priority = priority,
                                    done = false
                                )
                                saveTasks(tasks + newTask)
                                taskName = ""
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("＋  Add Task", fontWeight = FontWeight.Bold)
                    }
                }

                item {
                    Text(
                        "My Tasks",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (tasks.isEmpty()) {
                    item {
                        Text(
                            "No tasks yet. Add your first task!",
                            color = AppMuted
                        )
                    }
                } else {
                    items(tasks, key = { it.id }) { task ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = AppCard
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = task.done,
                                    onCheckedChange = { checked ->
                                        saveTasks(
                                            tasks.map {
                                                if (it.id == task.id)
                                                    it.copy(done = checked)
                                                else it
                                            }
                                        )
                                    }
                                )

                                Text(
                                    task.title,
                                    modifier = Modifier.weight(1f),
                                    color = Color.White
                                )
                                
                                TextButton(
                                    onClick = {
                                        editingTask = task
                                        editTaskName = task.title
                                        editPriority = task.priority
                                    }
                                ) {
                                  Text("Edit", color = AppPurple)
                                }
                                TextButton(
    onClick = {
        val calendar = Calendar.getInstance()

        DatePickerDialog(
            context,
            { _, year, month, day ->
                calendar.set(year, month, day)

                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        calendar.set(
                            year, month, day,
                            hour, minute, 0
                        )
                        calendar.set(Calendar.MILLISECOND, 0)

                        if (calendar.timeInMillis > System.currentTimeMillis()) {
                            scheduleReminder(
                                task,
                                calendar.timeInMillis
                            )

                            android.widget.Toast.makeText(
                                context,
                                "Reminder set successfully!",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            android.widget.Toast.makeText(
                                context,
                                "Please select a future time",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    false
                ).show()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }
) {
    Text("Reminder", color = AppPurple)
                                }

                                TextButton(
                                    onClick = {
                                        saveTasks(
                                            tasks.filterNot { it.id == task.id }
                                        )
                                    }
                                ) {
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "Stay consistent. Keep growing.",
                        color = AppMuted
                    )
                }
            }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(selectedTab.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    when (selectedTab) {
                        AppTab.HOME -> Unit
                        AppTab.TASKS -> {
                            Text("Add and manage your tasks", color = AppMuted)
                            OutlinedTextField(
                                value = taskName,
                                onValueChange = { taskName = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("What do you need to do?") },
                                singleLine = true
                            )
                            Text("Priority", color = AppMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Low", "Medium", "High").forEach { level ->
                                    FilterChip(
                                        selected = priority == level,
                                        onClick = { priority = level },
                                        label = { Text(level) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    if (taskName.isNotBlank()) {
                                        saveTasks(tasks + FocusTask(
                                            id = System.currentTimeMillis(),
                                            title = taskName.trim(),
                                            priority = priority,
                                            done = false
                                        ))
                                        taskName = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = taskName.isNotBlank()
                            ) {
                                Text("＋  Add Task")
                            }
                            Text(
                                "Total: ${tasks.size}  •  Completed: $completed  •  Pending: ${tasks.size - completed}",
                                color = AppMuted
                            )
                            if (tasks.isEmpty()) {
                                Text("No tasks yet. Add your first task!", color = AppMuted)
                            } else {
                                tasks.forEach { task ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = AppCard),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = task.done,
                                                onCheckedChange = { updateTask(task.copy(done = it)) }
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    task.title,
                                                    color = if (task.done) AppMuted else Color.White
                                                )
                                                Text(task.priority + " priority", color = AppMuted, style = MaterialTheme.typography.labelSmall)
                                            }
                                            TextButton(
                                                onClick = { saveTasks(tasks.filterNot { it.id == task.id }) }
                                            ) {
                                                Text("Delete")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        AppTab.FOCUS -> {
                            Text(if (isBreak) "BREAK TIME" else "FOCUS SESSION", color = AppPurple)
                            Text("%02d:%02d".format(secondsLeft / 60, secondsLeft % 60), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                            Text("Sessions completed: " + sessions, color = AppMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(enabled = timerReady, onClick = {
                                    if (isRunning) {
                                        val remaining = ((endTime - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0L)
                                        secondsLeft = remaining; isRunning = false; endTime = 0L; cancelTimerAlarm()
                                        saveTimer(remaining, false, 0L, isBreak, sessions)
                                    } else if (secondsLeft > 0L) {
                                        endTime = System.currentTimeMillis() + secondsLeft * 1000L; isRunning = true
                                        scheduleTimerAlarm(endTime); saveTimer(secondsLeft, true, endTime, isBreak, sessions)
                                    }
                                }) { Text(if (isRunning) "Pause" else "Start") }
                                OutlinedButton(enabled = timerReady, onClick = {
                                    isRunning = false; endTime = 0L; secondsLeft = if (isBreak) customBreak else customFocus
                                    cancelTimerAlarm(); saveTimer(secondsLeft, false, 0L, isBreak, sessions)
                                }) { Text("Reset") }
                            }
                            TextButton(enabled = timerReady && !isRunning, onClick = {
                                isBreak = !isBreak; secondsLeft = if (isBreak) customBreak else customFocus
                                saveTimer(secondsLeft, false, 0L, isBreak, sessions)
                            }) { Text(if (isBreak) "Switch to Focus" else "Switch to Break") }
                            TextButton(enabled = timerReady && !isRunning, onClick = {
                                focusInput = (customFocus / 60L).toString(); breakInput = (customBreak / 60L).toString(); showCustomTimer = true
                            }) { Text("Customize Timer") }
                        }
                        AppTab.CALENDAR -> {
                            Text("Calendar planning", color = AppMuted)
                            Text("Use the reminder option on a task to schedule it for a date and time.")
                        }
                        AppTab.PROFILE -> {
                            Text("Your productivity overview", color = AppMuted)
                            StatCard("TOTAL TASKS", tasks.size.toString(), AppCard, Modifier.fillMaxWidth())
                            StatCard("COMPLETED", completed.toString(), AppCard, Modifier.fillMaxWidth())
                            StatCard("FOCUS SESSIONS", sessions.toString(), AppCard, Modifier.fillMaxWidth())
                            Text("FocusFlow Student Planner  •  Version 1.0", color = AppMuted)
                        }
                    }
                }
            }
        }
    }
}
