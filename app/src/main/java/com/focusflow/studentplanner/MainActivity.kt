
package com.focusflow.studentplanner

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.material3.ExperimentalMaterial3Api

private val Context.dataStore by preferencesDataStore(name = "focusflow_tasks")
private val TASKS_KEY = stringPreferencesKey("saved_tasks")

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
        setContent {
            FocusFlowApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusFlowApp() {
    val bg = Color(0xFF090B18)
    val card = Color(0xFF171A30)
    val purple = Color(0xFF9B72FF)
    val muted = Color(0xFFAAAAC0)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val tasks by context.dataStore.data
        .map { decodeTasks(it[TASKS_KEY]) }
        .collectAsState(initial = emptyList())

    var taskName by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("Medium") }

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

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = purple,
            background = bg,
            surface = card,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = bg,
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
                                color = muted,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = bg,
                        titleContentColor = Color.White
                    )
                )
            }
        ) { padding ->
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
                        color = muted
                    )
                }

                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = card
                        ),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            Text("DAILY PROGRESS", color = purple)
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
                                color = purple,
                                trackColor = Color(0xFF30314B)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${(progress * 100).toInt()}% completed",
                                color = muted
                            )
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatCard(
                            "TOTAL TASKS",
                            tasks.size.toString(),
                            card,
                            Modifier.weight(1f)
                        )
                        StatCard(
                            "COMPLETED",
                            completed.toString(),
                            card,
                            Modifier.weight(1f)
                        )
                        StatCard(
                            "PENDING",
                            (tasks.size - completed).toString(),
                            card,
                            Modifier.weight(1f)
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
                    Text("Priority", color = muted)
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
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = card
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "No tasks yet. Add your first task!",
                                modifier = Modifier.padding(20.dp),
                                color = muted
                            )
                        }
                    }
                }

                items(tasks, key = { it.id }) { task ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = card
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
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
                            Column(Modifier.weight(1f)) {
                                Text(
                                    task.title,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (task.done) muted else Color.White
                                )
                                Text(
                                    task.priority + " priority",
                                    color = when (task.priority) {
                                        "High" -> Color(0xFFFF7777)
                                        "Low" -> Color(0xFF70D9A0)
                                        else -> purple
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            TextButton(
                                onClick = {
                                    saveTasks(tasks.filterNot {
                                        it.id == task.id
                                    })
                                }
                            ) {
                                Text("Delete", color = Color(0xFFFF7777))
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "FOCUSFLOW  •  STAY PRODUCTIVE",
                        color = muted,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
fun StatCard(
    heading: String,
    number: String,
    cardColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                heading,
                color = Color(0xFFAAAAC0),
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(Modifier.height(8.dp))
            Text(
                number,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
