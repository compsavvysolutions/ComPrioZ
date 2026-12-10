package com.compsavvy.comprioz

import android.content.Intent
import android.os.*
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import java.text.DateFormat

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val shared = if (b == null) intent.getStringExtra(Intent.EXTRA_TEXT) ?: "" else ""
        setContent {
            val blue = Color(0xFF084BFF)
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF8AA8FF), background = Color(0xFF08132F))
                else lightColorScheme(primary = blue, background = Color(0xFFF4F7FC))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Home(shared) }
            }
        }
    }

    @Composable
    fun Home(shared: String) {
        val store = remember { Store(this) }
        var tasks by remember { mutableStateOf(store.load()) }
        var xp by remember { mutableStateOf(store.xp) }
        var text by remember { mutableStateOf(shared) }
        fun update(l: List<Task>) { tasks = l; store.save(l) }
        val ask = rememberLauncherForActivityResult(RequestPermission()) {}
        LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch("android.permission.POST_NOTIFICATIONS") }
        val voice = rememberLauncherForActivityResult(StartActivityForResult()) {
            it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { s -> text = s }
        }
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_fg), null, Modifier.size(56.dp).background(Color(0xFF08132F), MaterialTheme.shapes.medium))
                Text("  ComPrioZ", style = MaterialTheme.typography.headlineLarge)
            }
            Text("Speak. Prioritize. Achieve.   $xp XP")
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("New task (one per line)") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    var id = (tasks.maxOfOrNull { it.id } ?: 0)
                    val new = text.lines().filter { it.isNotBlank() }.map { parse(it, ++id) }
                    new.forEach { schedule(this@MainActivity, it) }
                    update(tasks + new); text = ""
                }) { Text("Add task") }
                OutlinedButton({
                    try { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
                    catch (e: Exception) { Toast.makeText(this@MainActivity, "Voice input is not available. Type the task.", Toast.LENGTH_LONG).show() }
                }) { Text("Speak") }
            }
            LazyColumn(Modifier.weight(1f)) {
                items(tasks.sortedWith(compareBy({ it.done }, { it.priority }, { it.due })), key = { it.id }) { t ->
                    val color = listOf(0xFF991B1B, 0xFFEA580C, 0xFF084BFF, 0xFF16A34A, 0xFF6B7280)[t.priority - 1]
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(t.done, { done ->
                                if (done && !t.rewarded) { xp += listOf(100, 75, 50, 25, 10)[t.priority - 1]; store.xp = xp }
                                val n = t.copy(done = done, rewarded = t.rewarded || done)
                                schedule(this@MainActivity, n); update(tasks.map { if (it.id == t.id) n else it })
                            })
                            Column(Modifier.weight(1f)) {
                                Text(t.title)
                                val due = if (t.due > 0) "  " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(t.due) else ""
                                Text("P${t.priority}$due", color = Color(color))
                            }
                            TextButton({ schedule(this@MainActivity, t.copy(done = true)); update(tasks - t) }) { Text("Delete") }
                        }
                    }
                }
            }
            Image(painterResource(R.drawable.compsavvy), "Compsavvy Solutions", Modifier.fillMaxWidth().height(48.dp))
            Text("Developed by Compsavvy Solutions · v1.0.0", Modifier.align(Alignment.CenterHorizontally))
        }
    }
}
