
package com.focusflow.studentplanner

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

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
val APP_LANGUAGE = stringPreferencesKey("app_language")
val APP_HAPTICS = booleanPreferencesKey("app_haptics")
val DAILY_SESSION_GOAL = intPreferencesKey("daily_session_goal")

const val FOCUS_SECONDS = 25 * 60L
const val BREAK_SECONDS = 5 * 60L

private val AppBg = Color(0xFF090914)
private val AppCard = Color(0xFF1B1A31)
private val AppPurple = Color(0xFFA78BFA)
private val AppMuted = Color(0xFFB8B4CC)

private fun performBackVibration(context: Context, confirmation: Boolean = false) {
    val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
    } ?: return

    if (!vibrator.hasVibrator()) return

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        val timings = if (confirmation) longArrayOf(0, 65, 70, 75) else longArrayOf(0, 60)
        val amplitudes = if (confirmation) intArrayOf(0, 225, 0, 255) else intArrayOf(0, 230)
        vibrator.vibrate(
            android.os.VibrationEffect.createWaveform(timings, amplitudes, -1)
        )
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(if (confirmation) 110L else 45L)
    }
}

data class FocusTask(
    val id: Long,
    val title: String,
    val priority: String,
    val done: Boolean,
    val reminderAt: Long? = null
)

private fun decodeTasks(value: String?): List<FocusTask> {
    return try {
        val array = JSONArray(value ?: "[]")
        List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            FocusTask(
                id = obj.optLong("id"),
                title = normalizeTaskTitle(obj.optString("title")),
                priority = normalizeTaskPriority(obj.optString("priority", "Medium")),
                done = obj.optBoolean("done"),
                reminderAt = obj.optLong("reminderAt").takeIf { it > 0L }
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

private fun formatTaskReminder(timestamp: Long): String {
    val formatted = java.text.SimpleDateFormat("EEE, dd MMM • h:mm a", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    return "Reminder • $formatted"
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
                put("reminderAt", task.reminderAt ?: 0L)
            }
        )
    }
    return array.toString()
}

private fun buildSmartReply(
    question: String,
    tasks: List<FocusTask>,
    sessions: Int
): String {
    val query = question.lowercase(java.util.Locale.ROOT)
    val pending = tasks.filterNot { it.done }
    val priorityOrder: (String) -> Int = ::priorityRank
    val now = System.currentTimeMillis()
    val orderedTasks = pending.sortedWith(
        compareBy<FocusTask> { task ->
            when {
                task.reminderAt != null && task.reminderAt < now -> 0
                task.reminderAt != null -> 1
                else -> 2
            }
        }.thenBy { it.reminderAt ?: Long.MAX_VALUE }
            .thenBy { priorityOrder(it.priority) }
    )

    return when {
        query.contains("plan") || query.contains("today") || query.contains("schedule") -> {
            if (orderedTasks.isEmpty()) {
                if (tasks.isEmpty()) {
                    "Your task list is empty. Add 2–3 study tasks first, then ask me to make a plan.\n\nSuggested start: 25 minutes of focused study, followed by a 5-minute break."
                } else {
                    "All your saved tasks are completed. Great work! Pick one small learning goal for your next focus session.\n\nTry: 25 minutes of study + 5 minutes of rest."
                }
            } else {
                val plannedTasks = orderedTasks.take(4)
                val focusMinutes: Int = plannedTasks.fold(0) { total, task ->
                    total + if (task.priority.equals("High", true)) 30 else 25
                }
                val breakMinutes = (plannedTasks.size - 1).coerceAtLeast(0) * 5
                val plan = plannedTasks.mapIndexed { index, task ->
                    val duration = if (task.priority.equals("High", true)) 30 else 25
                    val deadline = task.reminderAt?.let { reminder ->
                        val label = java.text.SimpleDateFormat("dd MMM, h:mm a", java.util.Locale.getDefault())
                            .format(java.util.Date(reminder))
                        if (reminder < now) " • overdue: $label" else " • due: $label"
                    } ?: ""
                    "${index + 1}. ${task.title} — ${task.priority} priority, about ${duration} min$deadline"
                }.joinToString("\n")
                "Here is a simple plan based on your pending tasks:\n\n$plan\n\nEstimated focus time: $focusMinutes min\nPlanned breaks: $breakMinutes min\nTotal planned time: ${focusMinutes + breakMinutes} min\n\nTake a 5-minute break between focus blocks. Start with the first task and adjust the timing if a topic needs more time."
            }
        }
        query.contains("what should i study next") || query.contains("what next") ||
            query.contains("next task") || query.contains("start now") -> {
            val now = System.currentTimeMillis()
            val nextTask = pending.sortedWith(
                compareBy<FocusTask> { task ->
                    when {
                        task.reminderAt != null && task.reminderAt < now -> 0
                        task.reminderAt != null -> 1
                        else -> 2
                    }
                }.thenBy { it.reminderAt ?: Long.MAX_VALUE }
                    .thenBy { priorityOrder(it.priority) }
            ).firstOrNull()
            if (nextTask == null) {
                if (tasks.isEmpty()) {
                    "You haven't added any study tasks yet. Add a subject or chapter in the Tasks tab, then ask me what to study next."
                } else {
                    "All your saved tasks are complete. Add your next chapter or learning goal when you're ready."
                }
            } else {
                val timing = when {
                    nextTask.reminderAt != null && nextTask.reminderAt < now -> "Its reminder is overdue, so review the deadline first."
                    nextTask.reminderAt != null -> "It has your nearest upcoming reminder."
                    else -> "No reminder is set, so this is the highest-priority task available."
                }
                val duration = if (nextTask.priority.equals("High", true)) 30 else 25
                "Your recommended next task is: ${nextTask.title} (${nextTask.priority} priority).\n\n$timing\nStart with a $duration-minute focus session, then take a 5-minute break."
            }
        }
        query.contains("priorit") || query.contains("important") -> {
            if (orderedTasks.isEmpty()) {
                "You have no pending tasks right now. Add your next study tasks and set their priority to High, Medium, or Low."
            } else {
                "Start with these tasks in order:\n\n" + orderedTasks.take(5).mapIndexed { index, task ->
                    "${index + 1}. ${task.title} (${task.priority})"
                }.joinToString("\n") + "\n\nFinish one task before switching to the next."
            }
        }
        query.contains("overdue") || query.contains("late task") || query.contains("missed deadline") -> {
            val now = System.currentTimeMillis()
            val overdue = pending.filter { task -> task.reminderAt?.let { it < now } == true }
                .sortedBy { it.reminderAt }
            if (overdue.isEmpty()) {
                "You have no overdue reminders in FocusFlow. Keep checking your upcoming reminders and start with your highest-priority pending task."
            } else {
                val details = overdue.take(5).mapIndexed { index, task ->
                    val date = java.text.SimpleDateFormat("dd MMM, h:mm a", java.util.Locale.getDefault())
                        .format(java.util.Date(task.reminderAt!!))
                    "${index + 1}. ${task.title} — reminder was ${date}"
                }.joinToString("\n")
                "These pending tasks have reminders in the past:\n\n$details\n\nChoose one realistic next step and update its reminder if the timing has changed."
            }
        }
        query.contains("upcoming reminder") || query.contains("upcoming task") || query.contains("due") || query.contains("reminder") -> {
            val now = System.currentTimeMillis()
            val upcoming = pending.filter { task -> task.reminderAt?.let { it >= now } == true }
                .sortedBy { it.reminderAt }
            if (upcoming.isEmpty()) {
                "You have no upcoming task reminders saved. Add a reminder to a task in the Tasks tab and I can help you review it here."
            } else {
                val details = upcoming.take(5).mapIndexed { index, task ->
                    val date = java.text.SimpleDateFormat("EEE, dd MMM • h:mm a", java.util.Locale.getDefault())
                        .format(java.util.Date(task.reminderAt!!))
                    "${index + 1}. ${task.title} — ${date}"
                }.joinToString("\n")
                "Here are your next pending reminders:\n\n$details\n\nPrepare the materials for the next task before its reminder."
            }
        }
        query.contains("break") || query.contains("rest") -> {
            "Try a 5-minute screen-free break: stand up, stretch gently, drink some water, and let your eyes rest. When the break ends, return to one clearly defined task."
        }
        query.contains("progress") || query.contains("summary") || query.contains("report") || query.contains("how am i") -> {
            val completed = tasks.count { it.done }
            val total = tasks.size
            val completion = if (total == 0) 0 else completed * 100 / total
            when {
                total == 0 -> "Your progress report is ready once you add a few study tasks. Add your subjects or chapters, then I can help you track your progress."
                pending.isEmpty() -> "Your progress: $completed of $total tasks completed (100%). Excellent consistency! Add your next learning goals to keep moving forward.\n\nFocus sessions completed: $sessions."
                else -> "Your progress so far:\n• Tasks completed: $completed of $total ($completion%)\n• Tasks remaining: ${pending.size}\n• Focus sessions: $sessions\n\nNext step: start with ${orderedTasks.first().title} (${orderedTasks.first().priority} priority). Small, consistent sessions will move your progress forward."
            }
        }
        query.contains("focus") || query.contains("distract") || query.contains("concentrat") -> {
            "A simple focus routine:\n1. Choose one specific task.\n2. Keep only the materials you need nearby.\n3. Start a 25-minute focus session.\n4. Note distractions to handle later.\n5. Take a 5-minute break.\n\nYou've completed $sessions focus sessions in FocusFlow so far."
        }
        else -> {
            "I can currently help offline with a study plan, task priorities, focus routines, and short breaks. For topic explanations and chapter MCQs, the secure live-AI connection still needs to be integrated.\n\nTry asking: “Make a study plan for today” or “Help me prioritize my tasks.”"
        }
    }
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
private fun TabHeroIllustration(tab: AppTab, modifier: Modifier = Modifier) {
    // Keep the decorative hero artwork static: all five pager pages stay composed,
    // so per-page infinite animations were doing unnecessary work off-screen.
    val heroGlow = 0.96f
    val heroScale = 1.0f
    val heroFloat = 0f
    val heroSparkle = 0.82f
    Box(
        modifier = modifier.size(width = 124.dp, height = 112.dp)
            .graphicsLayer { translationY = heroFloat },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(106.dp).align(Alignment.Center)
                .graphicsLayer { alpha = heroGlow; scaleX = heroScale; scaleY = heroScale }
                .background(Color(0x338E70D5), RoundedCornerShape(32.dp))
        )
        Box(
            Modifier.size(80.dp).align(Alignment.TopEnd).offset(x = (-1).dp, y = 1.dp)
                .background(Color(0x22FFFFFF), RoundedCornerShape(25.dp))
        )
        when (tab) {
            AppTab.TASKS -> {
                Box(
                    Modifier.size(width = 58.dp, height = 70.dp).align(Alignment.Center)
                        .offset(x = (-4).dp, y = 5.dp)
                        .background(Color(0xFFFFDDA6), RoundedCornerShape(9.dp))
                        .padding(9.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        repeat(3) { index ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(8.dp).background(Color(0xFF8B6BCE), RoundedCornerShape(3.dp)))
                                Box(Modifier.fillMaxWidth(if (index == 1) 0.72f else 1f).height(4.dp).background(Color(0xFFB7865B), RoundedCornerShape(3.dp)))
                            }
                        }
                    }
                }
                Box(Modifier.size(28.dp).align(Alignment.BottomEnd).offset(x = (-2).dp, y = (-4).dp).background(Color(0xFF8E70D5), CircleShape), contentAlignment = Alignment.Center) {
                    Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            }
            AppTab.FOCUS -> {
                Box(Modifier.size(70.dp).background(Color(0xFF211A3E), CircleShape).border(5.dp, Color(0xFFC4A7FF), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(3.dp).height(22.dp).align(Alignment.TopCenter).offset(y = 13.dp).background(Color(0xFFFFD98A), RoundedCornerShape(2.dp)))
                    Box(Modifier.width(19.dp).height(3.dp).align(Alignment.CenterEnd).offset(x = (-13).dp).background(Color(0xFFFFD98A), RoundedCornerShape(2.dp)))
                    Box(Modifier.size(8.dp).background(Color(0xFFFFD98A), CircleShape))
                }
            }
            AppTab.CALENDAR -> {
                Box(Modifier.size(width = 68.dp, height = 66.dp).background(Color(0xFF211A3E), RoundedCornerShape(12.dp)).padding(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().height(8.dp).background(Color(0xFF9B72FF), RoundedCornerShape(4.dp)))
                        repeat(3) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                repeat(3) { Box(Modifier.weight(1f).height(7.dp).background(Color(0xFFB99AFF), RoundedCornerShape(3.dp))) }
                            }
                        }
                    }
                }
            }
            AppTab.PROFILE -> {
                Box(Modifier.size(68.dp).background(Color(0xFF211A3E), RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(25.dp).align(Alignment.TopCenter).offset(y = 9.dp).background(Color(0xFFFFDDA6), CircleShape))
                    Box(Modifier.size(width = 44.dp, height = 24.dp).align(Alignment.BottomCenter).offset(y = (-7).dp).background(Color(0xFFB99AFF), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp)))
                }
            }
            AppTab.HOME -> WorkspaceIllustration()
        }
        Text(
            "✦",
            modifier = Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 3.dp)
                .graphicsLayer { alpha = heroSparkle; scaleX = 0.82f + heroSparkle * 0.18f; scaleY = 0.82f + heroSparkle * 0.18f },
            color = Color(0xFFFFD98A),
            fontSize = 17.sp
        )
    }
}
@Composable
private fun WorkspaceIllustration(modifier: Modifier = Modifier) {
    // A still workspace illustration keeps the home page lightweight while
    // retaining its layered, premium-looking artwork.
    val floatY = 0f
    val sparkle = 0.9f
    val pageShimmer = 0f
    Box(
        modifier = modifier
            .size(width = 126.dp, height = 138.dp)
            .graphicsLayer { translationY = floatY },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                 .align(Alignment.BottomEnd)
                .size(width = 108.dp, height = 74.dp)
                .background(Color(0xFF8B6BCE), RoundedCornerShape(12.dp))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 11.dp)
                .size(width = 88.dp, height = 54.dp)
                 .background(Color(0xFFFFF0D8), RoundedCornerShape(7.dp))
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.72f).height(4.dp).background(Color(0xFF8B6BCE).copy(alpha = sparkle), RoundedCornerShape(4.dp)))
                Box(Modifier.fillMaxWidth(0.92f).height(3.dp).background(Color(0xFF51436F), RoundedCornerShape(4.dp)))
                Box(Modifier.fillMaxWidth(0.58f).height(3.dp).background(Color(0xFF51436F), RoundedCornerShape(4.dp)))
            }
            Box(
                Modifier.width(2.dp).height(34.dp).align(Alignment.CenterEnd)
                    .offset(x = pageShimmer.dp)
                    .background(Color.White.copy(alpha = 0.24f), RoundedCornerShape(2.dp))
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 3.dp, top = 2.dp)
                .size(width = 47.dp, height = 67.dp)
                .background(Color(0xFFFFDDA6), RoundedCornerShape(topStart = 5.dp, topEnd = 9.dp, bottomEnd = 7.dp, bottomStart = 5.dp))
        ) {
            Box(
                Modifier.width(4.dp).fillMaxHeight()
                    .background(Color(0xFFB7865B), RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp))
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0xFF8B5E3C), RoundedCornerShape(3.dp)))
                Box(Modifier.fillMaxWidth(0.82f).height(3.dp).background(Color(0xFFB7865B), RoundedCornerShape(3.dp)))
                Box(Modifier.fillMaxWidth(0.9f).height(3.dp).background(Color(0xFFB7865B), RoundedCornerShape(3.dp)))
                Box(Modifier.fillMaxWidth(0.65f).height(3.dp).background(Color(0xFFB7865B), RoundedCornerShape(3.dp)))
            }
            Box(
                Modifier.width(7.dp).height(18.dp).align(Alignment.TopEnd)
                    .background(Color(0xFF8B6BCE), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
            )
        }
        Text(
            "✦",
            modifier = Modifier.align(Alignment.TopEnd).offset(x = (-5).dp, y = (floatY * 0.7f).dp).graphicsLayer { alpha = sparkle; scaleX = 0.88f + sparkle * 0.12f; scaleY = 0.88f + sparkle * 0.12f },
            color = Color(0xFFFFD98A),
            fontSize = 23.sp
        )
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
        modifier = modifier.animateContentSize(),
        shape = RoundedCornerShape(22.dp),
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

@Composable
private fun BrainGymCard(isBreak: Boolean) {
    val hapticFeedback = LocalHapticFeedback.current
    var gameOpen by remember { mutableStateOf(false) }
    var cards by remember { mutableStateOf(listOf("🍀", "⭐", "🌙", "🔥", "🍀", "⭐", "🌙", "🔥").shuffled()) }
    var opened by remember { mutableStateOf(listOf<Int>()) }
    var matched by remember { mutableStateOf(setOf<Int>()) }
    var moves by remember { mutableIntStateOf(0) }
    var bestMoves by remember { mutableIntStateOf(Int.MAX_VALUE) }

    LaunchedEffect(opened) {
        if (opened.size == 2) {
            if (cards[opened[0]] == cards[opened[1]]) {
                val nextMatched = matched + opened
                matched = nextMatched
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (nextMatched.size == cards.size) {
                    bestMoves = minOf(bestMoves, moves)
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                opened = emptyList()
            } else {
                delay(650)
                opened = emptyList()
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF19243A))
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("🧠  FOCUSFLOW BRAIN GYM", color = Color(0xFFB99AFF), fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                if (isBreak) "Give your mind a fun little workout." else "Mini mind games unlock during your break.",
                color = AppMuted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { gameOpen = true },
                enabled = isBreak,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isBreak) "Play Memory Match" else "Available in Break Mode")
            }
        }
    }

    if (gameOpen) {
        AlertDialog(
            onDismissRequest = { gameOpen = false },
            title = {
                Column {
                    Text("Memory Match 🧠")
                    Text("Find all matching pairs • Moves: $moves", color = AppMuted, style = MaterialTheme.typography.labelMedium)
                    Text(
                        if (bestMoves == Int.MAX_VALUE) "Best: —" else "Best: $bestMoves moves",
                        color = Color(0xFFB99AFF),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cards.chunked(4).forEachIndexed { rowIndex, rowCards ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowCards.forEachIndexed { columnIndex, emoji ->
                                val index = rowIndex * 4 + columnIndex
                                val cardScale by animateFloatAsState(
                                    targetValue = if (index in opened || index in matched) 1.035f else 1f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "memoryCardScale"
                                )
                                Card(
                                    onClick = {
                                        if (index !in matched && index !in opened && opened.size < 2) {
                                            moves++
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            opened = opened + index
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(58.dp).graphicsLayer { scaleX = cardScale; scaleY = cardScale }.semantics { contentDescription = if (index in matched) "Matched ${index + 1}, $emoji" else if (index in opened) "Card ${index + 1}, showing $emoji" else "Card ${index + 1}, face down" },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (index in matched) Color(0xFF24513F)
                                            else if (index in opened) Color(0xFF40345E) else AppCard
                                    )
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(if (index in matched || index in opened) emoji else "?", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    if (matched.size == cards.size) {
                        Text("Brilliant! All pairs found in $moves moves 🎉", color = Color(0xFF75D6B0), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    cards = listOf("🍀", "⭐", "🌙", "🔥", "🍀", "⭐", "🌙", "🔥").shuffled()
                    opened = emptyList()
                    matched = emptySet()
                    moves = 0
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                }) { Text(if (matched.size == cards.size) "Play Again" else "Restart") }
            },
            dismissButton = {
                TextButton(onClick = { gameOpen = false }) { Text("Close") }
            }
        )
    }
}


@Composable
private fun FocusTimerReadout(
    initialSeconds: Long,
    isRunning: Boolean,
    endTime: Long,
    totalSeconds: Long,
    appLanguage: String
) {
    val timerMotion = rememberInfiniteTransition(label = "focusTimerPulse")
    val haloScale by timerMotion.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1250), repeatMode = RepeatMode.Reverse),
        label = "timerHaloScale"
    )
    val haloAlpha by timerMotion.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(tween(1250), repeatMode = RepeatMode.Reverse),
        label = "timerHaloAlpha"
    )
    var displayedSeconds by remember { mutableLongStateOf(initialSeconds) }
    LaunchedEffect(isRunning, endTime, initialSeconds) {
        if (!isRunning) {
            displayedSeconds = initialSeconds
        } else {
            while (true) {
                displayedSeconds = ((endTime - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0L)
                if (displayedSeconds <= 0L) break
                delay(1000)
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(236.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(220.dp).graphicsLayer { scaleX = haloScale; scaleY = haloScale; alpha = haloAlpha }
                    .background(Color(0xFFB99AFF), CircleShape)
            )
            val rawTimerProgress = if (totalSeconds > 0L) (displayedSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
            val timerProgress by animateFloatAsState(
                targetValue = rawTimerProgress,
                animationSpec = tween(durationMillis = 700),
                label = "timerRingProgress"
            )
            CircularProgressIndicator(
                progress = { timerProgress },
                modifier = Modifier.fillMaxSize(),
                strokeWidth = 11.dp,
                color = Color(0xFFB99AFF),
                trackColor = Color(0xFF40345E)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.animation.AnimatedContent(
                    targetState = "%02d:%02d".format(displayedSeconds / 60, displayedSeconds % 60),
                    label = "timerDigitTransition"
                ) { timerText ->
                    Text(
                    timerText,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 1.sp
                    )
                }
                Text(if (isRunning) localizedUiText(appLanguage, "IN PROGRESS", "जारी है") else localizedUiText(appLanguage, "READY WHEN YOU ARE", "शुरू करने के लिए तैयार"), color = AppMuted, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
        val progress = if (totalSeconds > 0L) 1f - displayedSeconds.toFloat() / totalSeconds else 0f
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = AppPurple,
            trackColor = Color(0xFF40345E)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusFlowApp() {
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val preferences by context.dataStore.data.collectAsState(initial = emptyPreferences())
    val appHapticsEnabled = preferences[APP_HAPTICS] ?: true
    val dailySessionGoal = normalizeDailySessionGoal(preferences[DAILY_SESSION_GOAL])

    var selectedTab by remember {
    mutableStateOf(AppTab.HOME)
    }
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { AppTab.values().size })
    var exitBackPressedOnce by remember { mutableStateOf(false) }
    BackHandler {
        // Do not let a rapid second Back press exit while a tab swipe or
        // the return-to-Home animation is still in progress.
        val isAwayFromSettledHome =
            selectedTab != AppTab.HOME ||
            pagerState.currentPage != 0 ||
            pagerState.isScrollInProgress

        if (isAwayFromSettledHome) {
            if (appHapticsEnabled) performBackVibration(context)
            selectedTab = AppTab.HOME
            exitBackPressedOnce = false
            scope.launch {
                pagerState.animateScrollToPage(0)
            }
        } else if (exitBackPressedOnce) {
            if (appHapticsEnabled) performBackVibration(context, confirmation = true)
            (context as? android.app.Activity)?.finish()
        } else {
            if (appHapticsEnabled) performBackVibration(context)
            exitBackPressedOnce = true
            android.widget.Toast.makeText(
                context,
                "Press back again to exit",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    LaunchedEffect(exitBackPressedOnce) {
        if (exitBackPressedOnce) {
            delay(2000)
            exitBackPressedOnce = false
        }
    }
    LaunchedEffect(selectedTab) {
        val targetPage = AppTab.values().indexOf(selectedTab)
        if (pagerState.currentPage != targetPage) pagerState.animateScrollToPage(targetPage)
    }
    LaunchedEffect(pagerState, appHapticsEnabled) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val tab = AppTab.values().getOrNull(page)
            if (tab != null && selectedTab != tab) {
                selectedTab = tab
                // Use the device vibrator directly for a more noticeable tab-change
                // confirmation on phones where Compose selection haptics feel too subtle.
                if (appHapticsEnabled) performBackVibration(context)
            }
        }
    }
    
    val alarmManager = context.getSystemService(
    Context.ALARM_SERVICE
) as AlarmManager

fun scheduleReminder(task: FocusTask, timeInMillis: Long) {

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

    val canScheduleExact = android.os.Build.VERSION.SDK_INT < 31 ||
        alarmManager.canScheduleExactAlarms()

    if (canScheduleExact) {
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            timeInMillis,
            pendingIntent
        )
    } else {
        // Keep reminders functional when exact-alarm access is unavailable.
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            timeInMillis,
            pendingIntent
        )
        android.widget.Toast.makeText(
            context,
            "Reminder set. Delivery time may be slightly delayed.",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
    android.util.Log.d(
    "FocusFlow",
    "Alarm successfully scheduled"
)
}

    val appLanguage = normalizeAppLanguage(preferences[APP_LANGUAGE])
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Preserve the user's saved order. The "Priority first" control in
    // task search is responsible for sorting when the user explicitly asks.
    val tasks = remember(preferences[TASKS_KEY]) {
        decodeTasks(preferences[TASKS_KEY])
    }
    val customFocus = preferences[CUSTOM_FOCUS] ?: FOCUS_SECONDS
    val customBreak = preferences[CUSTOM_BREAK] ?: BREAK_SECONDS

    var taskName by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("Medium") }
    var taskSearch by remember { mutableStateOf("") }
    var taskFilter by remember { mutableStateOf("All") }
    var sortHighPriorityFirst by remember { mutableStateOf(false) }
    var isTaskSearchActive by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (selectedTab != AppTab.TASKS) {
            isTaskSearchActive = false
            taskSearch = ""
        }
    }

    // Keep the task search panel scoped to the Tasks tab.
    var reminderTask by remember { mutableStateOf<FocusTask?>(null) }
    var reminderTime by remember { mutableLongStateOf(0L) }
    var editingTask by remember { mutableStateOf<FocusTask?>(null) }
    var editTaskName by remember { mutableStateOf("") }
    var editPriority by remember { mutableStateOf("Medium") }
    var taskPendingDelete by remember { mutableStateOf<FocusTask?>(null) }
    var showClearCompletedConfirm by remember { mutableStateOf(false) }
    var showAssistant by remember { mutableStateOf(false) }
    var calendarDateMillis by remember { mutableLongStateOf(Calendar.getInstance().timeInMillis) }
    var currentTimeTick by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            currentTimeTick = System.currentTimeMillis()
        }
    }
    var assistantDraft by remember { mutableStateOf("") }
    val assistantMessages = remember { mutableStateListOf<Pair<Boolean, String>>() }

    var isBreak by remember { mutableStateOf(false) }
    var isRunning by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableLongStateOf(FOCUS_SECONDS) }
    var endTime by remember { mutableLongStateOf(0L) }
    var sessions by remember { mutableIntStateOf(0) }
    var timerReady by remember { mutableStateOf(false) }
    var showCustomTimer by remember { mutableStateOf(false) }
    var focusInput by remember { mutableStateOf("25") }
    var breakInput by remember { mutableStateOf("5") }

    LaunchedEffect(
        selectedTab,
        showAssistant,
        showCustomTimer,
        editingTask,
        reminderTask,
        taskPendingDelete,
        showClearCompletedConfirm
    ) {
        val anotherScreenOrDialogOpened =
            selectedTab != AppTab.TASKS ||
            showAssistant ||
            showCustomTimer ||
            editingTask != null ||
            reminderTask != null ||
            taskPendingDelete != null ||
            showClearCompletedConfirm
        if (anotherScreenOrDialogOpened && isTaskSearchActive) {
            isTaskSearchActive = false
            taskSearch = ""
            taskFilter = "All"
        }
    }

    val completed = remember(tasks) { tasks.count { it.done } }
    // Build searchable text only when task data changes, not on every keystroke.
    val taskSearchIndex = remember(tasks) {
        tasks.associate { task ->
            task.id to "${task.title} ${task.priority}".lowercase(java.util.Locale.ROOT)
        }
    }
    val normalizedTaskSearch = normalizeTaskSearch(taskSearch)
    val visibleTasks = remember(tasks, taskSearchIndex, normalizedTaskSearch, taskFilter, sortHighPriorityFirst, currentTimeTick) {
        val filtered = tasks.filter { task ->
            val matchesSearch = normalizedTaskSearch.isBlank() ||
                taskSearchIndex[task.id]?.contains(normalizedTaskSearch) == true
            val matchesFilter = when (taskFilter) {
                "Pending" -> !task.done
                "Completed" -> task.done
                "High" -> task.priority.trim().equals("High", ignoreCase = true)
                "Reminders" -> task.reminderAt != null
                "Overdue" -> isTaskOverdue(task, currentTimeTick)
                else -> true
            }
            matchesSearch && matchesFilter
        }
        if (sortHighPriorityFirst) sortTasksByPriority(filtered) else filtered
    }
    val progress = remember(tasks, completed) {
        if (tasks.isEmpty()) 0f else completed.toFloat() / tasks.size
    }
    val pendingTasks = remember(tasks) { tasks.filterNot { it.done } }
    val homePreviewTasks = remember(tasks) {
        tasks.sortedWith(compareBy<FocusTask> { it.done }.thenBy { priorityRank(it.priority) }).take(4)
    }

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
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            endTime,
            pendingIntent
        )
    } else {
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            endTime,
            pendingIntent
        )
    }
    }
    
    fun cancelTimerAlarm() {
    val intent = Intent(context, TimerReceiver::class.java).apply {
        action = "TIMER_COMPLETE"
    }

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        5001,        intent,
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
            // TimerReceiver atomically records the completed session.
        }

        timerReady = true
    }

    LaunchedEffect(Unit) {
        context.dataStore.data.collect { saved ->
            sessions = saved[TIMER_SESSIONS] ?: 0
        }
    }

    LaunchedEffect(isRunning, endTime, timerReady) {
        if (isRunning && timerReady) {
            while (true) {
                val remaining = (
                    (endTime - System.currentTimeMillis() + 999) / 1000
                ).coerceAtLeast(0L)


                if (remaining <= 0L) {
                    secondsLeft = 0L
                    isRunning = false
                    endTime = 0L
                    // Keep the alarm active: TimerReceiver atomically saves completion
                    // and updates the session count, even while the app is open.
                    break
                }

                delay(1000)
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AppPurple,
            secondary = Color(0xFFC4B5FD),
            tertiary = Color(0xFF75D6B0),
            background = AppBg,
            surface = AppCard,
            surfaceVariant = Color(0xFF24213D),
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color(0xFFD0CBE0)
        ),
        typography = Typography(
            headlineLarge = TextStyle(
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            ),
            headlineMedium = TextStyle(
                fontSize = 25.sp,
                lineHeight = 31.sp,
                fontWeight = FontWeight.Bold
            ),
            titleLarge = TextStyle(
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold
            ),
            titleMedium = TextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold
            ),
            bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
            labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.25.sp)
        ),
        shapes = Shapes(
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(30.dp)
        )
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = AppBg,
            bottomBar = {
    NavigationBar(
    containerColor = Color(0xFF151326),
    modifier = Modifier.height(78.dp).animateContentSize(),
    tonalElevation = 0.dp,
    windowInsets = WindowInsets(0, 0, 0, 0)
) {
        AppTab.values().forEach { tab ->
            NavigationBarItem(
                modifier = Modifier.semantics {
                    contentDescription = "${tab.title} tab"
                },
                selected = selectedTab == tab,
                onClick = {
                    if (selectedTab != tab) {
                        if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = tab
                    }
                },
                icon = {
                    val iconScale by animateFloatAsState(
                        targetValue = if (selectedTab == tab) 1.12f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "navigationIconScale"
                    )
                    Box(
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        when (tab) {
                            AppTab.HOME -> Icon(Icons.Filled.Home, contentDescription = tab.title)
                            AppTab.TASKS -> Icon(Icons.Filled.List, contentDescription = tab.title)
                            AppTab.FOCUS -> Text("◷", fontSize = 25.sp, modifier = Modifier.semantics { contentDescription = "Focus tab" })
                            AppTab.CALENDAR -> Text("▦", fontSize = 23.sp, modifier = Modifier.semantics { contentDescription = "Calendar tab" })
                            AppTab.PROFILE -> Icon(Icons.Filled.Person, contentDescription = tab.title)
                        }
                    }
                },
                label = {
                    val labelSize by animateFloatAsState(
                        targetValue = if (selectedTab == tab) 11.5f else 11f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "navigationLabelSize"
                    )
                    Text(
                        localizedUiText(
                            appLanguage,
                            tab.title,
                            when (tab) {
                                AppTab.HOME -> "होम"
                                AppTab.TASKS -> "कार्य"
                                AppTab.FOCUS -> "फोकस"
                                AppTab.CALENDAR -> "कैलेंडर"
                                AppTab.PROFILE -> "प्रोफ़ाइल"
                            }
                        ),
                        fontSize = labelSize.sp,
                        fontWeight = if (selectedTab == tab) FontWeight.SemiBold else FontWeight.Medium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = AppPurple,
                    selectedTextColor = AppPurple,
                    indicatorColor = Color(0xFF3A2D60),
                    unselectedIconColor = AppMuted,
                    unselectedTextColor = AppMuted
                )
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
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.2.sp
                            )
                            Text(
                                when (selectedTab) {
                                    AppTab.HOME -> "Your day, organized"
                                    AppTab.TASKS -> "Turn plans into progress"
                                    AppTab.FOCUS -> "Protect your focus time"
                                    AppTab.CALENDAR -> "See what is coming up"
                                    AppTab.PROFILE -> "Your productivity overview"
                                },
                                modifier = Modifier.animateContentSize(),
                                color = AppMuted,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    },
                    actions = {
                        if (!(selectedTab == AppTab.TASKS && isTaskSearchActive)) {
                            IconButton(
                                onClick = {
                                    selectedTab = AppTab.TASKS
                                    isTaskSearchActive = true
                                }
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = "Search tasks", tint = AppPurple)
                            }
                            IconButton(onClick = { showAssistant = true }) {
                                Text("✦", fontSize = 22.sp, color = AppPurple)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = AppBg,
                        titleContentColor = Color.White
                    )
                )
            }
        ) { padding ->
            if (showAssistant) {
                AlertDialog(
                    onDismissRequest = { showAssistant = false },
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("✦ FocusFlow Study Assistant")
                            Text("YOUR STUDY COMPANION", color = AppPurple, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF262044)),
                                shape = RoundedCornerShape(22.dp)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Your personal study companion", color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text("Get instant offline help using your saved tasks and reminders. Topic explanations and chapter quizzes need a future live-AI connection.", color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (assistantMessages.isEmpty()) "QUICK START" else "YOUR CHAT",
                                    color = AppPurple,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                if (assistantMessages.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            assistantMessages.clear()
                                            assistantDraft = ""
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) { Text("Clear chat") }
                                }
                            }
                            if (assistantMessages.isEmpty()) {
                                listOf(
                                    "Make a study plan for today",
                                    "What should I study next?",
                                    "Help me prioritize my tasks",
                                    "Show my upcoming reminders",
                                    "Do I have any overdue tasks?",
                                    "Show my study progress",
                                    "Suggest a 5-minute break",
                                    "Give me focus tips"
                                ).forEach { suggestion ->
                                    OutlinedButton(
                                        onClick = { assistantDraft = suggestion },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(suggestion) }
                                }
                            }
                            assistantMessages.forEach { message ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (message.first) Arrangement.End else Arrangement.Start
                                ) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(0.88f),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (message.first) Color(0xFF40345E) else AppCard
                                        ),
                                        shape = RoundedCornerShape(22.dp)
                                    ) {
                                        Text(
                                            message.second,
                                            modifier = Modifier.padding(12.dp),
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                            Text(
                                "Try: Make a study plan · What should I study next? · Show my progress",
                                color = AppMuted,
                                style = MaterialTheme.typography.labelSmall
                            )
                            OutlinedTextField(
                                value = assistantDraft,
                                onValueChange = { assistantDraft = it.take(500) },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Type your study question…") },
                                supportingText = { Text("${assistantDraft.length}/500 characters") },
                                minLines = 1,
                                maxLines = 3
                            )
                            Button(
                                onClick = {
                                    val question = assistantDraft.trim()
                                    if (question.isNotEmpty()) {
                                        assistantMessages.add(true to question)
                                        assistantMessages.add(false to buildSmartReply(question, tasks, sessions))
                                        assistantDraft = ""
                                    }
                                },
                                enabled = assistantDraft.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send message")
                            }
                            Text("Offline assistant · Replies use your saved FocusFlow data.", color = AppMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showAssistant = false }) { Text("Close") }
                    },
                    containerColor = AppCard,
                    titleContentColor = Color.White
                )
            }
            if (showCustomTimer) {
    AlertDialog(
        onDismissRequest = { showCustomTimer = false },
        title = { Text(localizedUiText(appLanguage, "Customize Timer", "टाइमर अनुकूलित करें")) },
        text = {
            Column {
                OutlinedTextField(
                    value = focusInput,
                    onValueChange = { focusInput = it.filter(Char::isDigit).take(3) },
                    label = { Text(localizedUiText(appLanguage, "Focus time (minutes, 1–300)", "फोकस समय (मिनट, 1–300)")) },
                    singleLine = true
                )

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = breakInput,
                    onValueChange = { breakInput = it.filter(Char::isDigit).take(2) },
                    label = { Text(localizedUiText(appLanguage, "Break time (minutes, 1–60)", "ब्रेक समय (मिनट, 1–60)")) },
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
                        focus in 1..300 &&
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
                Text(localizedUiText(appLanguage, "Save", "सेव करें"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { showCustomTimer = false }
            ) {
                Text(localizedUiText(appLanguage, "Cancel", "रद्द करें"))
            }
        }
    )
            }
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                // Keep the neighboring tabs composed so the first swipe does not
                // have to wait for a full page composition while the gesture is moving.
                beyondViewportPageCount = 1,
                pageSpacing = 0.dp,
                key = { page -> AppTab.values()[page].name },
                // Keep the pager surface on the app's dark canvas so a page
                // never exposes a bright/white frame while adjacent content moves.
                modifier = Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF101126),
                            AppBg,
                            Color(0xFF111020)
                        )
                    )
                ),
                userScrollEnabled = !showAssistant &&
                    !showCustomTimer &&
                    editingTask == null &&
                    reminderTask == null &&
                    taskPendingDelete == null &&
                    !showClearCompletedConfirm
            ) { page ->
                val pageTab = AppTab.values()[page]
                // A restrained depth transition makes every tab swipe visible
                // without adding a heavy shadow or a second animation system.
                val pageMotion = Modifier.graphicsLayer {
                    val pageOffset = (pagerState.currentPage - page) +
                        pagerState.currentPageOffsetFraction
                    val distance = kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                    val pageProgress = 1f - distance
                    alpha = 0.90f + (0.10f * pageProgress)
                    scaleX = 0.972f + (0.028f * pageProgress)
                    scaleY = 0.972f + (0.028f * pageProgress)
                }
                if (pageTab == AppTab.HOME) {
            if (editingTask != null) {
    AlertDialog(
        onDismissRequest = { editingTask = null },
        title = { Text(localizedUiText(appLanguage, "Edit Task", "कार्य संपादित करें")) },
        text = {
            Column {
                OutlinedTextField(
                    value = editTaskName,
                    onValueChange = { editTaskName = it.take(80) },
                    label = { Text(localizedUiText(appLanguage, "Task name", "कार्य का नाम")) },
                    supportingText = { Text("${editTaskName.length}/80 characters") },
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                listOf("Low", "Medium", "High").forEach {
                    FilterChip(
                        selected = editPriority == it,
                        onClick = { editPriority = it },
                        label = { Text(localizedPriorityLabel(it, appLanguage)) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = editTaskName.isNotBlank(),
                onClick = {
                    val currentTask = editingTask
                    val cleanName = normalizeTaskTitle(editTaskName)
                    if (currentTask != null && cleanName.isNotEmpty()) {
                        val duplicate = hasDuplicateTaskTitle(tasks, cleanName, excludingTaskId = currentTask.id)
                        if (duplicate) {
                            android.widget.Toast.makeText(
                                context,
                                "This task already exists.",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            updateTask(currentTask.copy(title = cleanName, priority = editPriority))
                            editingTask = null
                        }
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = { editingTask = null }) {
                Text(localizedUiText(appLanguage, "Cancel", "रद्द करें"))
            }
        }
    )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .then(pageMotion)
                    .padding(padding)
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF211A3B))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 174.dp)
                                .background(
                                    androidx.compose.ui.graphics.Brush.linearGradient(
                                        colors = listOf(Color(0xFF30204F), Color(0xFF171B35), Color(0xFF242044))
                                    )
                                )
                                .padding(20.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(142.dp)
                                    .align(Alignment.CenterEnd)
                                    .offset(x = 24.dp, y = 22.dp)
                                    .background(Color(0x229B72FF), RoundedCornerShape(36.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-8).dp, y = (-12).dp)
                                    .background(Color(0x18FFFFFF), RoundedCornerShape(28.dp))
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(0.72f),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    "YOUR PRODUCTIVITY SPACE  ✦",
                                    color = Color(0xFFD0BFFF),
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    "Make today\ncount.",
                                    color = Color.White,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 35.sp
                                )
                                Text(
                                    java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault()).format(Calendar.getInstance().time),
                                    color = Color(0xFFE0D5FF),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    "Small steps. Clear mind. Real progress.",
                                    color = Color(0xFFC0B8D7),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            WorkspaceIllustration(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 2.dp)
                            )
                        }
                    }
                }

                item {
                    val animatedHomeProgress by animateFloatAsState(
                        targetValue = progress.coerceIn(0f, 1f),
                        animationSpec = spring(stiffness = Spring.StiffnessLow),
                        label = "homeProgress"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF29204B)),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                    ) {
                        Column(Modifier.padding(22.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(localizedUiText(appLanguage, "YOUR DAILY MOMENTUM", "आज की प्रगति"), color = Color(0xFFD0BFFF), fontWeight = FontWeight.Bold, letterSpacing = 1.sp, style = MaterialTheme.typography.labelMedium)
                                    Spacer(Modifier.height(10.dp))
                                    Text("$completed of ${tasks.size}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                                    Text(localizedUiText(appLanguage, "tasks completed", "कार्य पूरे"), color = Color(0xFFD0C9E5))
                                }
                                Box(
                                    modifier = Modifier.size(76.dp).semantics {
                                        contentDescription = "Task completion progress: $completed of ${tasks.size} tasks, ${(animatedHomeProgress * 100).toInt()} percent"
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        progress = { animatedHomeProgress },
                                        modifier = Modifier.fillMaxSize(),
                                        strokeWidth = 8.dp,
                                        color = Color(0xFFC4A7FF),
                                        trackColor = Color(0xFF51436F)
                                    )
                                    Text("${(animatedHomeProgress * 100).toInt()}%", fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            LinearProgressIndicator(
                                progress = { animatedHomeProgress },
                                modifier = Modifier.fillMaxWidth().height(7.dp),
                                color = Color(0xFFC4A7FF),
                                trackColor = Color(0xFF51436F)
                            )
                            Text(
                                if (tasks.isEmpty()) "Start with one small task today." else if (progress >= 1f) "Everything is complete. Great work!" else "${tasks.size - completed} tasks left to keep your momentum.",
                                color = Color(0xFFD0C9E5),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { selectedTab = AppTab.TASKS },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(22.dp)
                                ) { Text(localizedUiText(appLanguage, "＋ Add task", "＋ कार्य जोड़ें")) }
                                OutlinedButton(
                                    onClick = { selectedTab = AppTab.FOCUS },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) { Text(localizedUiText(appLanguage, "◷ Focus now", "◷ अभी फोकस करें")) }
                            }
                        }
                    }
                }

                item {
                    if (tasks.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2038))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "YOUR FIRST 3 STEPS",
                                    color = AppPurple,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    "Set up your study flow in a minute.",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "1. Add a subject or chapter as a task.\n2. Choose a priority and set a reminder.\n3. Start a focus session and track your progress.",
                                    color = AppMuted,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Button(
                                    onClick = { selectedTab = AppTab.TASKS },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp)
                                ) {
                                    Text("＋ Add your first task")
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { selectedTab = AppTab.FOCUS },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(22.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                    ) { Text("Try focus timer") }
                                    OutlinedButton(
                                        onClick = { showAssistant = true },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(22.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                    ) { Text("Study help ✦") }
                                }
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(localizedUiText(appLanguage, "TODAY AT A GLANCE", "आज की झलक"), color = AppMuted, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard(
                            "TOTAL",
                            tasks.size.toString(),                            AppCard,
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
                }

                item {
                    val overdueCount = tasks.count {
                        !it.done && it.reminderAt != null && it.reminderAt < System.currentTimeMillis()
                    }
                    val nextReminder = tasks
                        .filter { !it.done && it.reminderAt != null && it.reminderAt >= System.currentTimeMillis() }
                        .minByOrNull { it.reminderAt ?: Long.MAX_VALUE }

                    Card(
                        modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = AppCard)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("REMINDER CHECK", color = AppPurple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, style = MaterialTheme.typography.labelSmall)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        when {
                                            overdueCount > 0 -> "$overdueCount overdue reminder(s)"
                                            nextReminder != null -> "Your next reminder is coming up"
                                            else -> "No upcoming reminders"
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        when {
                                            overdueCount > 0 -> "Review overdue tasks and update their schedule."
                                            nextReminder != null -> nextReminder.title + " • " + formatTaskReminder(nextReminder.reminderAt!!).removePrefix("Reminder • ")
                                            else -> "Add reminders to important tasks so nothing slips."
                                        },
                                        color = AppMuted,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text(
                                    if (overdueCount > 0) "!" else if (nextReminder != null) "◷" else "✓",
                                    color = if (overdueCount > 0) Color(0xFFFFC66D) else Color(0xFF75D6B0),
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            TextButton(
                                onClick = {
                                    taskFilter = "Reminders"
                                    selectedTab = AppTab.TASKS
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("View reminders →", color = AppPurple, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1D2038))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(Modifier.size(54.dp).background(Color(0xFF35285B), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                                Text("◷", color = Color(0xFFC4A7FF), fontSize = 34.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(localizedUiText(appLanguage, "FOCUS SNAPSHOT", "फोकस सारांश"), color = Color(0xFFC4A7FF), fontWeight = FontWeight.Bold, letterSpacing = 1.sp, style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(4.dp))
                                Text("$sessions sessions completed", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Your next session: ${customFocus / 60L} min", color = AppMuted, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { selectedTab = AppTab.FOCUS }) {
                                Text(localizedUiText(appLanguage, "Open", "खोलें"), color = AppPurple, fontWeight = FontWeight.Bold)
                            }
                        }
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
                        onValueChange = { taskName = it.take(80) },
                        placeholder = { Text("What do you want to do?") },
                        supportingText = { Text("${taskName.length}/80 characters") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        singleLine = true
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(localizedUiText(appLanguage, "Priority", "प्राथमिकता"), color = AppMuted)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Low", "Medium", "High").forEach {
                            FilterChip(
                                selected = priority == it,
                                onClick = {
                                    if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    priority = it
                                },
                                label = { Text(localizedPriorityLabel(it, appLanguage)) }
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = {
                            val cleanTitle = normalizeTaskTitle(taskName)
                            if (cleanTitle.isNotEmpty()) {
                                val alreadyExists = hasDuplicateTaskTitle(tasks, cleanTitle)
                                if (alreadyExists) {
                                    if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    android.widget.Toast.makeText(
                                        context,
                                        "This task already exists.",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    val newTask = FocusTask(
                                        id = maxOf(System.currentTimeMillis(), (tasks.maxOfOrNull { it.id } ?: 0L) + 1L),
                                        title = cleanTitle,
                                        priority = priority,
                                        done = false
                                    )
                                    if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                    saveTasks(tasks + newTask)
                                    taskName = ""
                                    priority = "Medium"
                                    android.widget.Toast.makeText(
                                        context,
                                        "Task added successfully",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = taskName.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(22.dp)
                    ) {
                        Text(localizedUiText(appLanguage, "＋  Add Task", "＋  कार्य जोड़ें"), fontWeight = FontWeight.Bold)
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "My Tasks",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(localizedUiText(appLanguage, "Pending tasks first • priority sorted", "अधूरे कार्य पहले • प्राथमिकता के अनुसार"), color = AppMuted, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { selectedTab = AppTab.TASKS }) {
                            Text(localizedUiText(appLanguage, "View all  →", "सभी देखें  →"), color = AppPurple, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (tasks.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = AppCard)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("A fresh start ✨", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Add one small task to give your day a clear direction.", color = AppMuted, style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { selectedTab = AppTab.TASKS }) {
                                    Text("Create your first task  →", color = AppPurple, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    items(homePreviewTasks, key = { it.id }) { task ->
                        Card(
                            modifier = Modifier.fillMaxWidth().animateContentSize(),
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
                                        if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        saveTasks(
                                            tasks.map {
                                                if (it.id == task.id)
                                                    it.copy(done = checked)
                                                else it
                                            }
                                        )
                                    },
                                    modifier = Modifier.semantics {
                                        contentDescription = if (task.done) {
                                            "Mark ${task.title} as not completed"
                                        } else {
                                            "Mark ${task.title} as completed"
                                        }
                                    }
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        task.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            task.priority.uppercase(),
                                            color = when (task.priority) {
                                                "High" -> Color(0xFFFF8585)
                                                "Medium" -> Color(0xFFFFC66D)
                                                else -> Color(0xFF75D6B0)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (task.reminderAt != null) {
                                            Text(
                                                "• " + formatTaskReminder(task.reminderAt).removePrefix("Reminder • "),
                                                color = if (!task.done && task.reminderAt < System.currentTimeMillis()) Color(0xFFFFC66D) else AppMuted,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                                
                                TextButton(
                                    onClick = {
                                        editingTask = task
                                        editTaskName = task.title
                                        editPriority = task.priority
                                    }
                                ) {
                                  Text(localizedUiText(appLanguage, "Edit", "संपादित करें"), color = AppPurple)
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

                        if (isFutureReminder(calendar.timeInMillis, System.currentTimeMillis())) {
                            scheduleReminder(
                                task,
                                calendar.timeInMillis
                            )
                            updateTask(task.copy(reminderAt = calendar.timeInMillis))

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
    Text(localizedUiText(appLanguage, "Reminder", "रिमाइंडर"), color = AppPurple)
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

                if (tasks.size > 4) {
                    item {
                        OutlinedButton(
                            onClick = { selectedTab = AppTab.TASKS },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Text("View all ${tasks.size} tasks  →", color = AppPurple, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Stay consistent. Keep growing.",
                        color = AppMuted
                    )
                }
            }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(pageMotion)
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                        .animateContentSize(
                            animationSpec = spring(
                                stiffness = Spring.StiffnessMediumLow,
                                dampingRatio = Spring.DampingRatioNoBouncy
                            )
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (pageTab == AppTab.TASKS && isTaskSearchActive) {
                        // Search mode stays focused on results and filters.
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF211A3B)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(28.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        androidx.compose.ui.graphics.Brush.linearGradient(
                                            colors = listOf(Color(0xFF7650B5), Color(0xFF49347F), Color(0xFF29254F), Color(0xFF191B38))
                                        )
                                    )
                                    .padding(18.dp)
                            ) {
                                Box(
                                    Modifier.size(116.dp).align(Alignment.CenterEnd)
                                        .background(Color(0x229B72FF), RoundedCornerShape(36.dp))
                                )
                                Box(
                                    Modifier.size(76.dp).align(Alignment.TopEnd).offset(x = (-12).dp, y = (-8).dp)
                                        .background(Color(0x20FFFFFF), RoundedCornerShape(26.dp))
                                )
                                TabHeroIllustration(
                                    tab = pageTab,
                                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(0.68f),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Text(
                                        when (pageTab) {
                                            AppTab.TASKS -> "YOUR WORKSPACE  ✦"
                                            AppTab.FOCUS -> "DEEP WORK MODE  ✦"
                                            AppTab.CALENDAR -> "PLAN AHEAD  ✦"
                                            AppTab.PROFILE -> "YOUR JOURNEY  ✦"
                                            AppTab.HOME -> "FOCUSFLOW  ✦"
                                        },
                                        color = Color(0xFFE0D2FF),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.3.sp
                                    )
                                    Text(
                                        when (pageTab) {
                                            AppTab.TASKS -> "Make every task count."
                                            AppTab.FOCUS -> "One thing at a time."
                                            AppTab.CALENDAR -> "Your time, in view."
                                            AppTab.PROFILE -> "Progress worth celebrating."
                                            AppTab.HOME -> "Your day, your momentum."
                                        },
                                        color = Color.White,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 32.sp
                                    )
                                    Text(
                                        when (pageTab) {
                                            AppTab.TASKS -> "Keep work, study and personal plans moving."
                                            AppTab.FOCUS -> "Set a session, settle in, and protect your attention."
                                            AppTab.CALENDAR -> "Keep upcoming plans and important dates together."
                                            AppTab.PROFILE -> "A simple overview of the progress you are building."
                                            AppTab.HOME -> "Small steps. Clear mind. Real progress."
                                        },
                                        color = Color(0xFFE0D9F0),
                                        style = MaterialTheme.typography.bodyMedium,
                                        lineHeight = 20.sp
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val heroTags = when (pageTab) {
                                            AppTab.TASKS -> listOf("PLAN", "PRIORITISE")
                                            AppTab.FOCUS -> listOf("DEEP WORK", "BREAKS")
                                            AppTab.CALENDAR -> listOf("SCHEDULE", "UPCOMING")
                                            AppTab.PROFILE -> listOf("INSIGHTS", "MILESTONES")
                                            AppTab.HOME -> listOf("PLAN", "FOCUS")
                                        }
                                        heroTags.forEach { tag ->
                                            Box(
                                                modifier = Modifier
                                                    .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                                                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
                                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    tag,
                                                    color = Color(0xFFF1EAFE),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.45.sp
                                                )
                                            }
                                        }
                                    }
                                }

                            }
                        }
                    }
                    if (pageTab == AppTab.TASKS) {
                        // Keep task metrics in their own cards, separate from the hero header.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            listOf(
                                Triple("ALL TASKS", tasks.size.toString(), Color(0xFFC4A7FF)),
                                Triple("COMPLETED", completed.toString(), Color(0xFF75D6B0)),
                                Triple("TO DO", (tasks.size - completed).toString(), Color(0xFFFFC66D))
                            ).forEach { stat ->
                                Card(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = AppCard)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(stat.first, color = AppMuted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                        Text(stat.second, color = stat.third, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                    }
                    when (pageTab) {
                        AppTab.HOME -> Unit
                        AppTab.TASKS -> {
                            if (taskPendingDelete != null) {
                                AlertDialog(
                                    onDismissRequest = { taskPendingDelete = null },
                                    title = { Text(localizedUiText(appLanguage, "Delete task?", "कार्य हटाएँ?")) },
                                    text = { Text(localizedUiText(appLanguage, "This task will be permanently removed from your list.", "यह कार्य आपकी सूची से हट जाएगा।")) },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            taskPendingDelete?.let { task ->
                                                saveTasks(tasks.filterNot { it.id == task.id })
                                            }
                                            taskPendingDelete = null
                                        }) { Text(localizedUiText(appLanguage, "Delete", "हटाएँ"), color = Color(0xFFFF9292)) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { taskPendingDelete = null }) { Text(localizedUiText(appLanguage, "Cancel", "रद्द करें")) }
                                    }
                                )
                            }
                            if (showClearCompletedConfirm) {
                                AlertDialog(
                                    onDismissRequest = { showClearCompletedConfirm = false },
                                    title = { Text(localizedUiText(appLanguage, "Clear completed tasks?", "पूरे हुए कार्य हटाएँ?")) },
                                    text = { Text("All $completed completed tasks will be removed. Pending tasks will stay safe.") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            saveTasks(tasks.filterNot { it.done })
                                            showClearCompletedConfirm = false
                                        }) { Text(localizedUiText(appLanguage, "Clear tasks", "कार्य हटाएँ"), color = Color(0xFFFF9292)) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showClearCompletedConfirm = false }) { Text(localizedUiText(appLanguage, "Keep tasks", "कार्य रहने दें")) }
                                    }
                                )
                            }
                            if (editingTask != null) {
                                AlertDialog(
                                    onDismissRequest = { editingTask = null },
                                    title = { Text(localizedUiText(appLanguage, "Edit Task", "कार्य संपादित करें")) },
                                    text = {
                                        Column {
                                            OutlinedTextField(
                                                value = editTaskName,
                                                onValueChange = { editTaskName = it.take(80) },
                                                label = { Text(localizedUiText(appLanguage, "Task name", "कार्य का नाम")) },
                                                supportingText = { Text("${editTaskName.length}/80") },
                                                singleLine = true
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            Text(localizedUiText(appLanguage, "Priority", "प्राथमिकता"), color = AppMuted)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf("Low", "Medium", "High").forEach { level ->
                                                    FilterChip(
                                                        selected = editPriority == level,
                                                        onClick = { editPriority = level },
                                                        label = { Text(localizedPriorityLabel(level, appLanguage)) }
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(
                                            enabled = editTaskName.isNotBlank(),
                                            onClick = {
                                                val currentTask = editingTask
                                                val cleanName = editTaskName.trim()
                                                if (currentTask != null && cleanName.isNotEmpty()) {
                                                    val duplicate = tasks.any {
                                                        it.id != currentTask.id && it.title.equals(cleanName, ignoreCase = true)
                                                    }
                                                    if (duplicate) {
                                                        android.widget.Toast.makeText(
                                                            context,
                                                            "This task already exists.",
                                                            android.widget.Toast.LENGTH_SHORT
                                                        ).show()
                                                    } else {
                                                        updateTask(currentTask.copy(title = cleanName, priority = editPriority))
                                                        editingTask = null
                                                    }
                                                }
                                            }
                                        ) { Text("Save") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { editingTask = null }) { Text(localizedUiText(appLanguage, "Cancel", "रद्द करें")) }
                                    }
                                )
                            }
                            if (isTaskSearchActive) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = taskSearch,
                                        onValueChange = { taskSearch = it },
                                        modifier = Modifier.weight(1f),
                                        label = { Text(localizedUiText(appLanguage, "Search tasks", "कार्य खोजें")) },
                                        placeholder = { Text(localizedUiText(appLanguage, "Search by title or priority", "नाम या प्राथमिकता से खोजें")) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(22.dp)
                                    )
                                    if (taskSearch.isNotEmpty()) {
                                        TextButton(onClick = { taskSearch = "" }) {
                                            Text("Clear", color = AppPurple)
                                        }
                                    }
                                    TextButton(onClick = {
                                        isTaskSearchActive = false
                                        taskSearch = ""
                                        taskFilter = "All"
                                    }) { Text("Close", color = AppPurple) }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("All", "Pending", "Completed", "High", "Reminders", "Overdue").forEach { filter ->
                                        FilterChip(
                                            selected = taskFilter == filter,
                                            onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                taskFilter = filter
                                            },
                                            label = { Text(localizedUiText(appLanguage, filter, when (filter) { "All" -> "सभी"; "Pending" -> "बाकी"; "Completed" -> "पूरे"; "High" -> "उच्च"; "Reminders" -> "रिमाइंडर"; "Overdue" -> "समय बीता"; else -> filter }), fontSize = 12.sp) }
                                        )
                                    }

                                    FilterChip(
                                        selected = sortHighPriorityFirst,
                                        onClick = {
                                            if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            sortHighPriorityFirst = !sortHighPriorityFirst
                                        },
                                        label = { Text(localizedUiText(appLanguage, "Priority first", "प्राथमिकता पहले"), fontSize = 12.sp) }
                                    )
                                }
                                Text(
                                    "${visibleTasks.size} matching ${if (visibleTasks.size == 1) "task" else "tasks"}",
                                    color = AppMuted,
                                    modifier = Modifier.semantics {
                                        contentDescription = "${visibleTasks.size} ${if (visibleTasks.size == 1) "task" else "tasks"} shown"
                                    }
                                )
                                if (visibleTasks.isEmpty()) {
                                    if (tasks.isEmpty()) {
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(22.dp),
                                            colors = CardDefaults.cardColors(
                                                containerColor = Color(0xFF262044)
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text("✦", color = Color(0xFFB99AFF), fontSize = 42.sp)
                                                Spacer(Modifier.height(10.dp))
                                                Text(
                                                    "A fresh start begins here",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    "Your task list is clear. Add one small goal and build momentum.",
                                                    color = AppMuted,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                Spacer(Modifier.height(16.dp))
                                                Button(
                                                    onClick = {
                                                        // Return to the Tasks workspace so the task
                                                        // creation form is immediately visible.
                                                        isTaskSearchActive = false
                                                        taskSearch = ""
                                                        taskFilter = "All"
                                                        sortHighPriorityFirst = false
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text("Create your first task")
                                                }
                                            }
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                "No matching tasks",
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "Try a different keyword or clear the current filters.",
                                                color = AppMuted,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            TextButton(onClick = {
                                                taskSearch = ""
                                                taskFilter = "All"
                                                sortHighPriorityFirst = false
                                            }) {
                                                Text("Clear search & filters", color = AppPurple)
                                            }
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(visibleTasks, key = { it.id }) { task ->
                                            Card(
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (task.done) Color(0xFF202A35) else AppCard
                                            ),
                                            modifier = Modifier.fillMaxWidth().animateContentSize(),
                                            shape = RoundedCornerShape(22.dp)
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Checkbox(
                                                    checked = task.done,
                                                    onCheckedChange = {
                                                        if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        updateTask(task.copy(done = it))
                                                    },
                                                    modifier = Modifier.semantics {
                                                        contentDescription = if (task.done) {
                                                            "Mark ${task.title} as not completed"
                                                        } else {
                                                            "Mark ${task.title} as completed"
                                                        }
                                                    }
                                                )
                                                Column(Modifier.weight(1f)) {
                                                    Text(task.title, color = if (task.done) AppMuted else Color.White, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        if (task.done) "✓ COMPLETED" else "● ${task.priority} priority",
                                                        color = if (task.done) Color(0xFF75D6B0) else when (task.priority) {
                                                            "High" -> Color(0xFFFF8585)
                                                            "Medium" -> Color(0xFFFFC66D)
                                                            else -> Color(0xFF75D6B0)
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    task.reminderAt?.let { reminder ->
                                                        if (!task.done && reminder < System.currentTimeMillis()) {
                                                            Text(localizedUiText(appLanguage, "⚠ Reminder time passed", "⚠ रिमाइंडर का समय बीत गया"), color = Color(0xFFFFA36B), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                                        }
                                                        Text(formatTaskReminder(reminder), color = AppMuted, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                                TextButton(onClick = {
                                                    editingTask = task
                                                    editTaskName = task.title
                                                    editPriority = task.priority
                                                }) {
                                                    Text(localizedUiText(appLanguage, "Edit", "संपादित करें"), color = AppPurple)
                                                }
                                                TextButton(onClick = {
                                                        if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        taskPendingDelete = task
                                                    }) {
                                                    Text(localizedUiText(appLanguage, "Delete", "हटाएँ"), color = Color(0xFFFF9292))
                                                }
                                            }
                                        }
                                        }
                                    }
                                }
                            } else {
                                // Search is launched only from the global top-bar search action.
                                Text(localizedUiText(appLanguage, "Keep your work, study and personal plans in one place.", "अपने काम, पढ़ाई और निजी योजनाएँ एक जगह रखें।"), color = AppMuted)
                                if (tasks.isNotEmpty()) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(22.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF262044))
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(localizedUiText(appLanguage, "YOUR PROGRESS", "आपकी प्रगति"), color = Color(0xFFC4A7FF), fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                                Text("${(progress * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                            Spacer(Modifier.height(10.dp))
                                            LinearProgressIndicator(
                                                progress = progress,
                                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                                color = Color(0xFFB99AFF),
                                                trackColor = Color(0xFF393253)
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                if (completed == tasks.size) localizedUiText(appLanguage, "Amazing! Every task is complete.", "शानदार! सभी कार्य पूरे हो गए।") else localizedUiText(appLanguage, "$completed of ${tasks.size} tasks completed — keep going!", "$completed में से ${tasks.size} कार्य पूरे — आगे बढ़ते रहें!"),
                                                color = AppMuted,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                                if (completed > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(localizedUiText(appLanguage, "$completed completed task(s)", "$completed कार्य पूरे"), color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                        TextButton(onClick = { showClearCompletedConfirm = true }) {
                                            Text(localizedUiText(appLanguage, "Clear completed", "पूरे कार्य हटाएँ"), color = Color(0xFFFF9292))
                                        }
                                    }
                                }
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = AppCard)
                                ) {
                                    Column(Modifier.padding(18.dp)) {
                                        Text(localizedUiText(appLanguage, "CREATE A TASK", "नया कार्य बनाएँ"), color = AppPurple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                        Spacer(Modifier.height(12.dp))
                                        OutlinedTextField(
                                            value = taskName,
                                            onValueChange = { taskName = it.take(80) },
                                            modifier = Modifier.fillMaxWidth(),
                                            label = { Text(localizedUiText(appLanguage, "Task title", "कार्य का नाम")) },
                                            placeholder = { Text(localizedUiText(appLanguage, "What do you need to do?", "आपको क्या करना है?")) },
                                            supportingText = { Text("${taskName.length}/80 characters") },
                                            shape = RoundedCornerShape(22.dp),
                                            singleLine = true
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(localizedUiText(appLanguage, "Priority", "प्राथमिकता"), color = AppMuted, style = MaterialTheme.typography.labelLarge)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf("Low", "Medium", "High").forEach { level ->
                                                FilterChip(
                                                    selected = priority == level,
                                                    onClick = { priority = level },
                                                    label = { Text(localizedPriorityLabel(level, appLanguage)) }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                val cleanTaskName = normalizeTaskTitle(taskName)
                                                if (cleanTaskName.isNotEmpty()) {
                                                    val alreadyExists = hasDuplicateTaskTitle(tasks, cleanTaskName)
                                                    if (alreadyExists) {
                                                        android.widget.Toast.makeText(context, "This task already exists.", android.widget.Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                         saveTasks(tasks + FocusTask(
                                                            id = maxOf(System.currentTimeMillis(), (tasks.maxOfOrNull { it.id } ?: 0L) + 1L),
                                                            title = cleanTaskName,
                                                            priority = priority,
                                                            done = false
                                                        ))
                                                        taskName = ""
                                                        priority = "Medium"
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().height(50.dp),
                                            shape = RoundedCornerShape(22.dp),
                                            enabled = taskName.isNotBlank()
                                        ) { Text(localizedUiText(appLanguage, "＋  Add Task", "＋  कार्य जोड़ें"), fontWeight = FontWeight.Bold) }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(localizedUiText(appLanguage, "YOUR TASKS", "आपके कार्य"), color = AppPurple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                        Text(localizedUiText(appLanguage, "${tasks.size - completed} pending • $completed completed", "${tasks.size - completed} बाकी • $completed पूरे"), color = AppMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (completed > 0) {
                                        TextButton(onClick = { showClearCompletedConfirm = true }) {
                                            Text(localizedUiText(appLanguage, "Clear completed", "पूरे कार्य हटाएँ"), color = Color(0xFFFF9292), fontSize = 11.sp)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("All", "Pending", "Completed", "High", "Reminders", "Overdue").forEach { filter ->
                                        FilterChip(
                                            selected = taskFilter == filter,
                                            onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                taskFilter = filter
                                            },
                                            label = { Text(filter, fontSize = 12.sp) }
                                        )
                                    }

                                    FilterChip(
                                        selected = sortHighPriorityFirst,
                                        onClick = {
                                            if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            sortHighPriorityFirst = !sortHighPriorityFirst
                                        },
                                        label = { Text("Priority first", fontSize = 12.sp) }
                                    )
                                }
                                Text(localizedUiText(appLanguage, "${visibleTasks.size} tasks shown", "${visibleTasks.size} कार्य दिख रहे हैं"), color = AppMuted, style = MaterialTheme.typography.labelSmall)
                                if (tasks.isEmpty()) {
                                    Text("Nothing on your list yet. Add your first task above.", color = AppMuted)
                                } else if (visibleTasks.isEmpty()) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(localizedUiText(appLanguage, "No matching tasks", "कोई मिलता-जुलता कार्य नहीं"), color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Try another keyword or clear the current filters.",
                                            color = AppMuted,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        TextButton(onClick = {
                                            taskSearch = ""
                                            taskFilter = "All"
                                            sortHighPriorityFirst = false
                                            isTaskSearchActive = false
                                        }) {
                                            Text("Clear search & filters", color = AppPurple)
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(visibleTasks, key = { it.id }) { task ->
                                            val taskSurface by animateColorAsState(
                                                targetValue = if (task.done) Color(0xFF202A35) else AppCard,
                                                animationSpec = tween(280),
                                                label = "taskSurfaceColor"
                                            )
                                            val taskTitleColor by animateColorAsState(
                                                targetValue = if (task.done) AppMuted else Color.White,
                                                animationSpec = tween(220),
                                                label = "taskTitleColor"
                                            )
                                            val taskPriorityColor = when (task.priority) {
                                                "High" -> Color(0xFFFF8585)
                                                "Medium" -> Color(0xFFFFC66D)
                                                else -> Color(0xFF75D6B0)
                                            }
                                            val taskBorderColor by animateColorAsState(
                                                targetValue = if (task.done) Color(0xFF75D6B0).copy(alpha = 0.28f) else taskPriorityColor.copy(alpha = 0.32f),
                                                animationSpec = tween(260),
                                                label = "taskBorderColor"
                                            )
                                            Card(
                                            colors = CardDefaults.cardColors(containerColor = taskSurface),
                                            modifier = Modifier.fillMaxWidth()
                                                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                                                .border(1.dp, taskBorderColor, RoundedCornerShape(22.dp)),
                                            shape = RoundedCornerShape(22.dp),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                                        ) {
                                            Column(
                                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = task.done,
                                                        onCheckedChange = {
                                                            if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            updateTask(task.copy(done = it))
                                                        },
                                                        modifier = Modifier.semantics {
                                                            contentDescription = if (task.done) {
                                                                "Mark ${task.title} as not completed"
                                                            } else {
                                                                "Mark ${task.title} as completed"
                                                            }
                                                        }
                                                    )
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            task.title,
                                                            color = taskTitleColor,
                                                            fontWeight = FontWeight.SemiBold,
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            maxLines = 2,
                                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                        )
                                                        Spacer(Modifier.height(3.dp))
                                                        Text(
                                                            if (task.done) "✓ COMPLETED" else "● ${task.priority} priority",
                                                            color = if (task.done) Color(0xFF75D6B0) else taskPriorityColor,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        task.reminderAt?.let { reminder ->
                                                            Text(
                                                                (if (!task.done && reminder < System.currentTimeMillis()) "⚠ " else "◷ ") +
                                                                    formatTaskReminder(reminder).removePrefix("Reminder • "),
                                                                color = if (!task.done && reminder < System.currentTimeMillis()) Color(0xFFFFA36B) else AppMuted,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                maxLines = 1,
                                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    TextButton(onClick = {
                                                        if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        editingTask = task
                                                        editTaskName = task.title
                                                        editPriority = task.priority
                                                    }) {
                                                        Text(localizedUiText(appLanguage, "Edit", "संपादित करें"), color = AppPurple)
                                                    }
                                                    TextButton(onClick = {
                                                        if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        taskPendingDelete = task
                                                    }) {
                                                        Text(localizedUiText(appLanguage, "Delete", "हटाएँ"), color = Color(0xFFFF9292))
                                                    }
                                                }
                                            }
                                        }
                                        }
                                    }
                                }
                            }
                        }
                        AppTab.FOCUS -> {
                            Card(
                                modifier = Modifier.fillMaxWidth().animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                                shape = RoundedCornerShape(28.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF262044)
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        if (isBreak) "☕  BREAK TIME" else "✦  FOCUS SESSION",
                                        color = Color(0xFFB99AFF),
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    FocusTimerReadout(
                                        initialSeconds = secondsLeft,
                                        isRunning = isRunning,
                                        endTime = endTime,
                                        totalSeconds = if (isBreak) customBreak else customFocus,
                                        appLanguage = appLanguage
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    val sessionTotal = (if (isBreak) customBreak else customFocus).coerceAtLeast(1L)
                                    val rawSessionProgress = ((sessionTotal - secondsLeft.coerceIn(0L, sessionTotal)).toFloat() / sessionTotal.toFloat()).coerceIn(0f, 1f)
                                    val sessionProgress by animateFloatAsState(
                                        targetValue = rawSessionProgress,
                                        animationSpec = tween(durationMillis = 450),
                                        label = "focusSessionProgress"
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isBreak) "BREAK PROGRESS" else "FOCUS PROGRESS",
                                            color = Color(0xFFD0BFFF),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        )
                                        Text(
                                            "${(sessionProgress * 100).toInt()}%",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    LinearProgressIndicator(
                                        progress = { sessionProgress },
                                        modifier = Modifier.fillMaxWidth().height(7.dp),
                                        color = Color(0xFFC4A7FF),
                                        trackColor = Color(0xFF51436F)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        if (isRunning) "Stay focused..." else "Session $sessions completed",
                                        color = AppMuted
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        when {
                                            isRunning -> "One step at a time. You've got this."
                                            sessions == 0 -> "Your first completed session starts your momentum."
                                            sessions < 4 -> "Nice start — keep building your focus habit."
                                            sessions < 10 -> "Great consistency. You're building real momentum."
                                            else -> "Amazing dedication. Keep protecting your focus time."
                                        },
                                        color = Color(0xFFC9B7F5),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Spacer(Modifier.height(24.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Button(
                                            enabled = timerReady,
                                            modifier = Modifier.weight(1f).height(52.dp),
                                            onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (isRunning) {
                                                    val remaining = ((endTime - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0L)
                                                    secondsLeft = remaining
                                                    isRunning = false
                                                    endTime = 0L
                                                    cancelTimerAlarm()
                                                    saveTimer(remaining, false, 0L, isBreak, sessions)
                                                } else if (secondsLeft > 0L) {
                                                    endTime = System.currentTimeMillis() + secondsLeft * 1000L
                                                    isRunning = true
                                                    scheduleTimerAlarm(endTime)
                                                    saveTimer(secondsLeft, true, endTime, isBreak, sessions)
                                                }
                                            }
                                        ) {
                                            Text(if (isRunning) localizedUiText(appLanguage, "Pause", "रोकें") else localizedUiText(appLanguage, "Start", "शुरू करें"))
                                        }
                                        OutlinedButton(
                                            enabled = timerReady,
                                            modifier = Modifier.weight(1f).height(52.dp),
                                            onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                isRunning = false
                                                endTime = 0L
                                                secondsLeft = if (isBreak) customBreak else customFocus
                                                cancelTimerAlarm()
                                                saveTimer(secondsLeft, false, 0L, isBreak, sessions)
                                            }
                                        ) {
                                            Text(localizedUiText(appLanguage, "Reset", "रीसेट"))
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    TextButton(
                                        enabled = timerReady && !isRunning,
                                        onClick = {
                                            if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            isBreak = !isBreak
                                            cancelTimerAlarm()
                                            secondsLeft = if (isBreak) customBreak else customFocus
                                            saveTimer(secondsLeft, false, 0L, isBreak, sessions)
                                        }
                                    ) {
                                        Text(if (isBreak) "Switch to Focus" else "Switch to Break")
                                    }
                                    if (!isBreak) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(localizedUiText(appLanguage, "QUICK FOCUS PRESETS", "त्वरित फोकस विकल्प"), color = AppMuted, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(25L, 50L, 90L, 120L, 150L, 180L, 210L, 240L, 270L, 300L).forEach { minutes ->
                                                FilterChip(
                                                    selected = customFocus == minutes * 60L,
                                                    onClick = {
                                                        if (timerReady && !isRunning) {
                                                            if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            val duration = minutes * 60L
                                                            scope.launch {
                                                                context.dataStore.edit { it[CUSTOM_FOCUS] = duration }
                                                            }
                                                            secondsLeft = duration
                                                            endTime = 0L
                                                            saveTimer(duration, false, 0L, false, sessions)
                                                        }
                                                    },
                                                    enabled = timerReady && !isRunning,
                                                    label = { Text("${minutes} min") }
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.height(8.dp))
                                        Text(localizedUiText(appLanguage, "QUICK BREAK PRESETS", "त्वरित ब्रेक विकल्प"), color = AppMuted, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(5L, 10L, 15L, 20L, 30L, 45L, 60L).forEach { minutes ->
                                                FilterChip(
                                                    selected = customBreak == minutes * 60L,
                                                    onClick = {
                                                        if (timerReady && !isRunning) {
                                                            if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            val duration = minutes * 60L
                                                            scope.launch {
                                                                context.dataStore.edit { it[CUSTOM_BREAK] = duration }
                                                            }
                                                            secondsLeft = duration
                                                            endTime = 0L
                                                            saveTimer(duration, false, 0L, true, sessions)
                                                        }
                                                    },
                                                    enabled = timerReady && !isRunning,
                                                    label = { Text("${minutes} min") }
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        enabled = timerReady && !isRunning,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            focusInput = (customFocus / 60L).toString()
                                            breakInput = (customBreak / 60L).toString()
                                            showCustomTimer = true
                                        }
                                    ) {
                                        Text(localizedUiText(appLanguage, "⚙  Customize Timer", "⚙  टाइमर सेट करें"))
                                    }
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            BrainGymCard(isBreak = isBreak)
                        }
                        AppTab.CALENDAR -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "PLAN WITH CLARITY",
                                    color = AppPurple,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    "Your schedule,\nin one place.",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 36.sp
                                )
                                Text(
                                    java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(
                                        Calendar.getInstance().apply { timeInMillis = calendarDateMillis }.time
                                    ),
                                    color = Color(0xFFC9B7F5),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            val selectedDay = Calendar.getInstance().apply {
                                timeInMillis = calendarDateMillis
                                set(Calendar.HOUR_OF_DAY, 0)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            val monthCalendar = (selectedDay.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                            val monthTitle = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(monthCalendar.time)
                            val firstWeekday = (monthCalendar.get(Calendar.DAY_OF_WEEK) - monthCalendar.firstDayOfWeek + 7) % 7
                            val daysInMonth = monthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
                            val daysWithReminders = remember(tasks, calendarDateMillis) {
                                tasks.mapNotNull { task ->
                                    task.reminderAt?.let { reminder ->
                                        Calendar.getInstance().apply { timeInMillis = reminder }
                                            .takeIf { it.get(Calendar.YEAR) == selectedDay.get(Calendar.YEAR) && it.get(Calendar.MONTH) == selectedDay.get(Calendar.MONTH) }
                                            ?.get(Calendar.DAY_OF_MONTH)
                                    }
                                }.toSet()
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF262044))
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(monthTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val moved = Calendar.getInstance().apply { timeInMillis = calendarDateMillis; add(Calendar.MONTH, -1) }
                                                calendarDateMillis = moved.timeInMillis
                                            }) { Text("‹", color = Color(0xFFD8C5FF), fontSize = 22.sp) }
                                            TextButton(onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val moved = Calendar.getInstance().apply { timeInMillis = calendarDateMillis; add(Calendar.MONTH, 1) }
                                                calendarDateMillis = moved.timeInMillis
                                            }) { Text("›", color = Color(0xFFD8C5FF), fontSize = 22.sp) }
                                        }
                                    }
                                    Row {
                                        listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa").forEach { day ->
                                            Text(day, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = AppMuted, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    val cells = ((firstWeekday + daysInMonth + 6) / 7) * 7
                                    repeat(cells / 7) { week ->
                                        Row {
                                            repeat(7) { weekday ->
                                                val dayNumber = week * 7 + weekday - firstWeekday + 1
                                                if (dayNumber in 1..daysInMonth) {
                                                    val isSelected = selectedDay.get(Calendar.DAY_OF_MONTH) == dayNumber
                                                    val hasReminder = dayNumber in daysWithReminders
                                                    Box(
                                                        modifier = Modifier.weight(1f).height(40.dp)
                                                            .padding(2.dp)
                                                            .background(
                                                                if (isSelected) Color(0xFF8F68E8) else if (hasReminder) Color(0x333FBD9B) else Color.Transparent,
                                                                RoundedCornerShape(13.dp)
                                                            )
                                                            .semantics {
                                                                contentDescription = buildString {
                                                                    append("Select $dayNumber in $monthTitle")
                                                                    if (hasReminder) append(", reminders scheduled")
                                                                    if (isSelected) append(", currently selected")
                                                                }
                                                            }
                                                            .then(Modifier.clickable {
                                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                val chosen = Calendar.getInstance().apply {
                                                                    timeInMillis = calendarDateMillis
                                                                    set(Calendar.DAY_OF_MONTH, dayNumber)
                                                                    set(Calendar.HOUR_OF_DAY, 0)
                                                                    set(Calendar.MINUTE, 0)
                                                                    set(Calendar.SECOND, 0)
                                                                    set(Calendar.MILLISECOND, 0)
                                                                }
                                                                calendarDateMillis = chosen.timeInMillis
                                                            }),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                            Text(dayNumber.toString(), color = if (isSelected) Color.White else Color(0xFFE9E3F7), fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
                                                            if (hasReminder) Box(Modifier.size(4.dp).background(if (isSelected) Color.White else Color(0xFF75D6B0), RoundedCornerShape(50)))
                                                        }
                                                    }
                                                } else {
                                                    Spacer(Modifier.weight(1f).height(40.dp))
                                                }
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(7.dp).background(Color(0xFF75D6B0), RoundedCornerShape(50)))
                                        Text(localizedUiText(appLanguage, "Days with scheduled reminders", "रिमाइंडर वाले दिन"), color = AppMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            val selectedDayStart = selectedDay.timeInMillis
                            val selectedDayEnd = (selectedDay.clone() as Calendar).apply {
                                add(Calendar.DAY_OF_MONTH, 1)
                            }.timeInMillis
                            val selectedDateTasks = remember(tasks, selectedDayStart, selectedDayEnd) {
                                tasks.filter { task ->
                                    val reminder = task.reminderAt
                                    reminder != null && reminder >= selectedDayStart && reminder < selectedDayEnd
                                }.sortedBy { it.reminderAt }
                            }
                            val dateLabel = java.text.SimpleDateFormat("EEEE, dd MMMM yyyy", java.util.Locale.getDefault()).format(selectedDay.time)
                            val selectedDayCompleted = remember(selectedDateTasks) {
                                selectedDateTasks.count { it.done }
                            }
                            val selectedDayProgress = remember(selectedDateTasks, selectedDayCompleted) {
                                if (selectedDateTasks.isEmpty()) 0f else selectedDayCompleted.toFloat() / selectedDateTasks.size
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF262044))
                            ) {
                                Column(Modifier.padding(22.dp)) {
                                    Text(localizedUiText(appLanguage, "SELECTED DATE", "चुनी गई तारीख"), color = Color(0xFFB99AFF), fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text(dateLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(6.dp))
                                    Text(localizedUiText(appLanguage, "Small steps. Meaningful progress.", "छोटे कदम, सार्थक प्रगति।"), color = AppMuted)
                                    if (selectedDateTasks.isEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            "No tasks have reminders on this date yet. Add a reminder in the Tasks tab to see your daily plan here.",
                                            color = AppMuted,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(localizedUiText(appLanguage, "This day's task completion", "इस दिन के पूरे हुए कार्य"), color = AppMuted, style = MaterialTheme.typography.labelMedium)
                                        Text("${(selectedDayProgress * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        "$selectedDayCompleted of ${selectedDateTasks.size} scheduled tasks completed",
                                        color = AppMuted,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = selectedDayProgress,
                                        modifier = Modifier.fillMaxWidth().height(8.dp),
                                        color = Color(0xFFB99AFF),
                                        trackColor = Color(0xFF393253)
                                    )
                                }
                            }
                            Text(localizedUiText(appLanguage, "YOUR DAY AT A GLANCE", "आपके दिन की झलक"), color = AppPurple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatCard("SCHEDULED", selectedDateTasks.size.toString(), AppCard, Modifier.weight(1f))
                                StatCard("DONE", selectedDayCompleted.toString(), AppCard, Modifier.weight(1f))
                                StatCard("PENDING", (selectedDateTasks.size - selectedDayCompleted).toString(), AppCard, Modifier.weight(1f))
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = AppCard)
                            ) {
                                Column(Modifier.padding(18.dp)) {
                                    Text(localizedUiText(appLanguage, "Choose a day", "दिन चुनें"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Pick a date to see tasks with reminders scheduled for that day. Set or change a reminder from any task in the Tasks tab.",
                                        color = AppMuted
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                calendarDateMillis = Calendar.getInstance().timeInMillis
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(localizedUiText(appLanguage, "Today", "आज")) }
                                        OutlinedButton(
                                            onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val previous = Calendar.getInstance().apply {
                                                    timeInMillis = calendarDateMillis
                                                    add(Calendar.DAY_OF_MONTH, -1)
                                                }
                                                calendarDateMillis = previous.timeInMillis
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(localizedUiText(appLanguage, "Previous day", "पिछला दिन")) }
                                        OutlinedButton(
                                            onClick = {
                                                if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val next = Calendar.getInstance().apply {
                                                    timeInMillis = calendarDateMillis
                                                    add(Calendar.DAY_OF_MONTH, 1)
                                                }
                                                calendarDateMillis = next.timeInMillis
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(localizedUiText(appLanguage, "Next day", "अगला दिन")) }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                DatePickerDialog(
                                                    context,
                                                    { _, year, month, day ->
                                                        val chosen = Calendar.getInstance().apply {
                                                            set(year, month, day, 0, 0, 0)
                                                            set(Calendar.MILLISECOND, 0)
                                                        }
                                                        calendarDateMillis = chosen.timeInMillis
                                                    },
                                                    selectedDay.get(Calendar.YEAR),
                                                    selectedDay.get(Calendar.MONTH),
                                                    selectedDay.get(Calendar.DAY_OF_MONTH)
                                                ).show()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(localizedUiText(appLanguage, "Choose date", "तारीख चुनें")) }
                                        OutlinedButton(
                                            onClick = { selectedTab = AppTab.TASKS },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(localizedUiText(appLanguage, "Go to Tasks", "कार्यों पर जाएँ")) }
                                    }
                                }
                            }
                            Text(localizedUiText(appLanguage, "TASKS ON THIS DATE", "इस तारीख के कार्य"), color = AppPurple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            if (selectedDateTasks.isEmpty()) {
                                Text(localizedUiText(appLanguage, "No reminders scheduled for this date yet. Set a reminder on a task to see it here.", "इस तारीख के लिए कोई रिमाइंडर नहीं है। यहाँ देखने के लिए किसी कार्य पर रिमाइंडर सेट करें।"), color = AppMuted)
                            } else {
                                selectedDateTasks.forEach { task ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(22.dp),
                                        colors = CardDefaults.cardColors(containerColor = AppCard)
                                    ) {
                                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(task.title, fontWeight = FontWeight.SemiBold)
                                                task.reminderAt?.let { reminder ->
                                                    Text(
                                                        formatTaskReminder(reminder),
                                                        color = AppMuted,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                                Text(
                                                        if (task.done) "✓ COMPLETED" else "● ${task.priority} priority",
                                                        color = if (task.done) Color(0xFF75D6B0) else when (task.priority) {
                                                            "High" -> Color(0xFFFF8585)
                                                            "Medium" -> Color(0xFFFFC66D)
                                                            else -> Color(0xFF75D6B0)
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                            }
                                            Checkbox(
                                                checked = task.done,
                                                onCheckedChange = {
                                                    if (appHapticsEnabled) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    updateTask(task.copy(done = it))
                                                },
                                                modifier = Modifier.semantics {
                                                    contentDescription = if (task.done) {
                                                        "Mark ${task.title} as not completed"
                                                    } else {
                                                        "Mark ${task.title} as completed"
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        AppTab.PROFILE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "YOUR JOURNEY",
                                    color = AppPurple,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    "Progress looks\ngood on you.",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 36.sp
                                )
                                Text(
                                    "Every completed task is a step forward.",
                                    color = AppMuted,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            val animatedProfileProgress by animateFloatAsState(
                                targetValue = progress.coerceIn(0f, 1f),
                                animationSpec = tween(durationMillis = 650),
                                label = "profileProgress"
                            )
                            Card(
                                modifier = Modifier.fillMaxWidth().animateContentSize(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF262044))
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("✦", color = Color(0xFFB99AFF), fontSize = 42.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text(localizedUiText(appLanguage, "Your productivity", "आपकी उत्पादकता"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(localizedUiText(appLanguage, "Consistency beats intensity.", "निरंतरता, तीव्रता से बेहतर है।"), color = AppMuted)
                                    Spacer(Modifier.height(16.dp))
                                    Text("${(animatedProfileProgress * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                                    Text(localizedUiText(appLanguage, "OVERALL COMPLETION", "कुल पूर्णता"), color = AppMuted, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { animatedProfileProgress },
                                        modifier = Modifier.fillMaxWidth().height(8.dp),
                                        color = AppPurple,
                                        trackColor = Color(0xFF34304A)
                                    )
                                }
                            }
                            Text(localizedUiText(appLanguage, "YOUR OVERVIEW", "आपका सारांश"), color = AppPurple, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            val highPriorityCount = tasks.count { it.priority == "High" && !it.done }
                            val mediumPriorityCount = tasks.count { it.priority == "Medium" && !it.done }
                            val lowPriorityCount = tasks.count { it.priority == "Low" && !it.done }
                            val reminderCount = tasks.count { it.reminderAt != null && !it.done }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = AppCard)
                            ) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(localizedUiText(appLanguage, "PENDING TASK MIX", "बाकी कार्यों का विवरण"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                        Text(localizedUiText(appLanguage, "$reminderCount reminders", "$reminderCount रिमाइंडर"), color = AppMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatCard("HIGH", highPriorityCount.toString(), Color(0xFF392632), Modifier.weight(1f))
                                        StatCard("MEDIUM", mediumPriorityCount.toString(), Color(0xFF393326), Modifier.weight(1f))
                                        StatCard("LOW", lowPriorityCount.toString(), Color(0xFF20372F), Modifier.weight(1f))
                                    }
                                    val pendingMixTotal = (highPriorityCount + mediumPriorityCount + lowPriorityCount).coerceAtLeast(1)
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("High" to highPriorityCount, "Medium" to mediumPriorityCount, "Low" to lowPriorityCount).forEach { (label, count) ->
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(label, color = AppMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(54.dp))
                                                LinearProgressIndicator(
                                                    progress = { count.toFloat() / pendingMixTotal },
                                                    modifier = Modifier.weight(1f).height(7.dp),
                                                    color = when (label) { "High" -> Color(0xFFFF8585); "Medium" -> Color(0xFFFFC66D); else -> Color(0xFF75D6B0) },
                                                    trackColor = Color(0xFF34304A)
                                                )
                                                Text("${count * 100 / pendingMixTotal}%", color = AppMuted, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                    Text(
                                        when {
                                            tasks.isEmpty() -> "Add tasks to see how your workload is distributed."
                                            tasks.none { !it.done } -> "Everything is completed. Add a new goal when you're ready."
                                            highPriorityCount > 0 -> "Start with a high-priority task, then work through the rest."
                                            reminderCount > 0 -> "Your pending reminders are ready to guide your next steps."
                                            else -> "Your pending tasks are organized. Pick one and get started."
                                        },
                                        color = AppMuted,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatCard("TOTAL TASKS", tasks.size.toString(), AppCard, Modifier.weight(1f))
                                StatCard("COMPLETED", completed.toString(), AppCard, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatCard("FOCUS SESSIONS", sessions.toString(), AppCard, Modifier.weight(1f))
                                StatCard("PENDING", (tasks.size - completed).toString(), AppCard, Modifier.weight(1f))
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = AppCard)
                            ) {
                                Column(Modifier.padding(18.dp)) {
                                    Text("Keep your momentum", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        when {
                                            tasks.isEmpty() -> "Create your first task and start building a routine."
                                            completed == tasks.size -> "All tasks completed. Great work—plan your next step."
                                            else -> "You have ${tasks.size - completed} task(s) left. One step at a time."
                                        },
                                        color = AppMuted
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { selectedTab = AppTab.TASKS },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Open Tasks") }
                                        OutlinedButton(
                                            onClick = { selectedTab = AppTab.FOCUS },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Focus") }
                                    }
                                }
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { showSettingsDialog = true },
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = AppCard)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        Modifier.size(46.dp).background(Color(0xFF30264D), RoundedCornerShape(15.dp)),
                                        contentAlignment = Alignment.Center
                                    ) { Text("⚙", color = Color(0xFFD2BEFF), fontSize = 24.sp) }
                                    Column(Modifier.weight(1f)) {
                                        Text(localizedUiText(appLanguage, "Settings", "सेटिंग्स"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                        Text(localizedUiText(appLanguage, "Language, notifications and app preferences", "भाषा, सूचनाएँ और ऐप की प्राथमिकताएँ"), color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("›", color = AppPurple, fontSize = 28.sp)
                                }
                            }
                            if (showSettingsDialog) {
                                AlertDialog(
                                    onDismissRequest = { showSettingsDialog = false },
                                    containerColor = Color(0xFF211D36),
                                    title = { Text(localizedUiText(appLanguage, "Settings", "सेटिंग्स"), color = Color.White, fontWeight = FontWeight.Bold) },
                                    text = {
                                        Column(
                                            modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Text(localizedUiText(appLanguage, "APP LANGUAGE", "ऐप की भाषा"), color = AppPurple, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            listOf("English", "हिंदी").forEach { language ->
                                                Row(
                                                    Modifier.fillMaxWidth().clickable {
                                                        scope.launch { context.dataStore.edit { it[APP_LANGUAGE] = language } }
                                                    }.padding(vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    RadioButton(
                                                        selected = appLanguage == language,
                                                        onClick = {
                                                            scope.launch { context.dataStore.edit { it[APP_LANGUAGE] = language } }
                                                        },
                                                        colors = RadioButtonDefaults.colors(selectedColor = AppPurple)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(if (language == "English") "English" else "हिंदी (Hindi)", color = Color.White)
                                                    if (appLanguage == language) {
                                                        Spacer(Modifier.weight(1f))
                                                        Text(localizedUiText(appLanguage, "Selected", "चुनी गई"), color = AppPurple, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                            HorizontalDivider(color = Color(0xFF403858))
                                            Text(localizedUiText(appLanguage, "APP FEEDBACK", "ऐप प्रतिक्रिया"), color = AppPurple, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(localizedUiText(appLanguage, "Vibration feedback", "वाइब्रेशन प्रतिक्रिया"), color = Color.White, fontWeight = FontWeight.SemiBold)
                                                    Text(localizedUiText(appLanguage, "Use gentle vibration for tab changes and Back actions.", "टैब बदलने और Back दबाने पर हल्का वाइब्रेशन होगा।"), color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                                }
                                                Switch(
                                                    checked = appHapticsEnabled,
                                                    onCheckedChange = { enabled ->
                                                        scope.launch { context.dataStore.edit { it[APP_HAPTICS] = enabled } }
                                                    },
                                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AppPurple)
                                                )
                                            }
                                            HorizontalDivider(color = Color(0xFF403858))
                                            Text(localizedUiText(appLanguage, "DAILY FOCUS GOAL", "दैनिक फोकस लक्ष्य"), color = AppPurple, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(localizedUiText(appLanguage, "$dailySessionGoal sessions per day", "प्रतिदिन $dailySessionGoal फोकस सत्र"), color = Color.White, fontWeight = FontWeight.SemiBold)
                                                    Text(localizedUiText(appLanguage, "Choose a realistic daily focus target (1–20).", "अपना दैनिक फोकस लक्ष्य चुनें (1–20)।"), color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            scope.launch { context.dataStore.edit { it[DAILY_SESSION_GOAL] = (dailySessionGoal - 1).coerceAtLeast(1) } }
                                                        },
                                                        enabled = dailySessionGoal > 1
                                                    ) { Text("−", color = Color.White, fontSize = 22.sp) }
                                                    IconButton(
                                                        onClick = {
                                                            scope.launch { context.dataStore.edit { it[DAILY_SESSION_GOAL] = (dailySessionGoal + 1).coerceAtMost(20) } }
                                                        },
                                                        enabled = dailySessionGoal < 20
                                                    ) { Text("+", color = Color.White, fontSize = 22.sp) }
                                                }
                                            }
                                            HorizontalDivider(color = Color(0xFF403858))
                                            Text(localizedUiText(appLanguage, "NOTIFICATIONS", "सूचनाएँ"), color = AppPurple, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            Text(localizedUiText(appLanguage, "Manage FocusFlow notification permission and reminder alerts in your phone settings.", "फोन की सेटिंग्स में FocusFlow की सूचनाओं और रिमाइंडर की अनुमति बदलें।"), color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                            OutlinedButton(
                                                onClick = {
                                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                    }
                                                    context.startActivity(intent)
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text(localizedUiText(appLanguage, "Notification settings", "सूचना सेटिंग्स")) }
                                            HorizontalDivider(color = Color(0xFF403858))
                                            Text(localizedUiText(appLanguage, "APPEARANCE", "दिखावट"), color = AppPurple, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            Text(localizedUiText(appLanguage, "FocusFlow currently uses its signature dark purple theme.", "FocusFlow में अभी इसका खास डार्क पर्पल थीम है।"), color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                            Text(localizedUiText(appLanguage, "ABOUT", "ऐप के बारे में"), color = AppPurple, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            Text(localizedUiText(appLanguage, "FocusFlow helps organize work, study, personal goals and focused time.", "FocusFlow काम, पढ़ाई, निजी लक्ष्यों और फोकस समय को व्यवस्थित करने में मदद करता है।"), color = AppMuted, style = MaterialTheme.typography.bodySmall)
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = { showSettingsDialog = false }) { Text(localizedUiText(appLanguage, "Done", "हो गया"), color = AppPurple) }
                                    }
                                )
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = AppCard)
                            ) {
                                Column(Modifier.padding(18.dp)) {
                                    Text(localizedUiText(appLanguage, "About FocusFlow", "FocusFlow के बारे में"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(8.dp))
                                    Text(localizedUiText(appLanguage, "A productivity space to organize work, study, personal goals and focused time.", "काम, पढ़ाई, निजी लक्ष्य और फोकस समय व्यवस्थित करने की जगह।"), color = AppMuted)
                                    Spacer(Modifier.height(14.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(localizedUiText(appLanguage, "App version", "ऐप संस्करण"), color = AppMuted)
                                        Text("1.0.0", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}