package com.akashvatika.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KnowledgeBase.load(applicationContext)
        Climate.load(applicationContext)
        Repo.load(applicationContext)
        Reminders.schedule(applicationContext)
        Weather.refresh(applicationContext, false)
        setContent {
            AkashTheme {
                App()
            }
        }
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B3A),
    onPrimary = Color.White,
    background = Color(0xFFF6F7F2),
    surface = Color(0xFFF6F7F2)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FCF8E),
    onPrimary = Color(0xFF0E1A12),
    background = Color(0xFF111A14),
    surface = Color(0xFF111A14)
)

@Composable
fun AkashTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

sealed class Screen {
    object Today : Screen()
    object Garden : Screen()
    object Water : Screen()
    object More : Screen()
    object Settings : Screen()
    object Sow : Screen()
    object Mix : Screen()
    object Log : Screen()
    object Checklist : Screen()
    object Compost : Screen()
    data class AddPlant(val floorId: String) : Screen()
    data class Detail(val plantId: String) : Screen()
}

@Composable
fun App() {
    var screen by remember { mutableStateOf<Screen>(Screen.Today) }
    val current = screen
    AskNotificationPermission()
    val isTab = current == Screen.Today || current == Screen.Garden || current == Screen.Water || current == Screen.More
    BackHandler(enabled = current != Screen.Today) {
        screen = if (current is Screen.AddPlant || current is Screen.Detail) Screen.Garden
        else if (isTab) Screen.Today
        else Screen.More
    }
    Scaffold(
        bottomBar = {
            if (isTab) {
                NavigationBar {
                    NavigationBarItem(
                        selected = current == Screen.Today,
                        onClick = { screen = Screen.Today },
                        icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        label = { Text(stringResource(R.string.today)) }
                    )
                    NavigationBarItem(
                        selected = current == Screen.Garden,
                        onClick = { screen = Screen.Garden },
                        icon = { Icon(Icons.Filled.Menu, contentDescription = null) },
                        label = { Text(stringResource(R.string.garden)) }
                    )
                    NavigationBarItem(
                        selected = current == Screen.Water,
                        onClick = { screen = Screen.Water },
                        icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                        label = { Text("Water") }
                    )
                    NavigationBarItem(
                        selected = current == Screen.More,
                        onClick = { screen = Screen.More },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text("More") }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (current) {
                is Screen.Today -> TodayScreen(onOpenGarden = { screen = Screen.Garden })
                is Screen.Garden -> GardenScreen(
                    onAddPlant = { floorId -> screen = Screen.AddPlant(floorId) },
                    onOpenPlant = { plantId -> screen = Screen.Detail(plantId) }
                )
                is Screen.Water -> WaterScreen()
                is Screen.More -> MoreScreen(onOpen = { target -> screen = target })
                is Screen.Settings -> SettingsScreen(onBack = { screen = Screen.More })
                is Screen.Sow -> SowScreen(onBack = { screen = Screen.More })
                is Screen.Mix -> MixScreen(onBack = { screen = Screen.More })
                is Screen.Log -> LogScreen(onBack = { screen = Screen.More })
                is Screen.Checklist -> ChecklistScreen(onBack = { screen = Screen.More })
                is Screen.Compost -> CompostScreen(onBack = { screen = Screen.More })
                is Screen.AddPlant -> AddPlantScreen(floorId = current.floorId, onDone = { screen = Screen.Garden })
                is Screen.Detail -> PlantDetailScreen(plantId = current.plantId, onBack = { screen = Screen.Garden })
            }
        }
    }
}

@Composable
fun AskNotificationPermission() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

// ---------- Small shared pieces ----------

@Composable
fun Pill(text: String, due: Boolean, urgent: Boolean = false) {
    val bg = if (urgent) Color(0xFFFBDAD6) else if (due) Color(0xFFFCE9CF) else Color(0xFFDDEEDD)
    val fg = if (urgent) Color(0xFF8F1D14) else if (due) Color(0xFF6B3A06) else Color(0xFF14502A)
    Text(
        text = text,
        color = fg,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun ScreenTitle(text: String, sub: String = "") {
    Column {
        Text(text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) { Text("\u2190  " + stringResource(R.string.back), fontWeight = FontWeight.SemiBold) }
}

/** A coloured circle with the plant's first letter, until real plant pictures are added. */
@Composable
fun Avatar(type: PlantType?, name: String) {
    val color = when (type?.category) {
        "fruiting_veg", "legume", "root", "rhizome" -> Color(0xFFB45309)
        "leafy", "herb", "foliage", "succulent" -> Color(0xFF1F6B3A)
        "flower" -> Color(0xFFBE185D)
        null -> Color(0xFF4A5A4D)
        else -> Color(0xFF7C4A12)
    }
    Box(modifier = Modifier.size(44.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

fun showToast(context: android.content.Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun stageLabel(stage: String): String = when (stage) {
    "flowering" -> stringResource(R.string.stage_flowering)
    "fruiting" -> stringResource(R.string.stage_fruiting)
    else -> stringResource(R.string.stage_growing)
}

// ---------- Today ----------

@Composable
fun TodayScreen(onOpenGarden: () -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    val today = Scheduler.today()
    val tasks = Scheduler.tasks(data)
    val dueTasks = tasks.filter { it.dueDay <= today }
    val upcoming = tasks.filter { it.dueDay > today && it.dueDay <= today + 30 }
    val duePlantIds = dueTasks.flatMap { it.plantIds }.toSet()
    val urgentPlantIds = dueTasks.filter { it.urgent }.flatMap { it.plantIds }.toSet()
    val onTrack = data.plants.count { it.id !in duePlantIds }
    val fedToday = data.logs.count { it.kind == "feed" && it.day == today }
    val sprayedToday = data.logs.any { it.kind == "spray" && it.day == today }
    val lightToday = data.logs.count { it.kind == "light" && it.day == today }
    var showLiquid by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle(stringResource(R.string.today), Scheduler.formatDay(today)) }
        if (data.plants.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Start by adding a floor and your first plant.", fontSize = 15.sp)
                        Button(onClick = onOpenGarden) { Text(stringResource(R.string.garden)) }
                    }
                }
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(stringResource(R.string.on_track) + " $onTrack", due = false)
                    val dueOnly = duePlantIds.size - urgentPlantIds.size
                    if (dueOnly > 0) Pill(stringResource(R.string.due) + " $dueOnly", due = true)
                    if (urgentPlantIds.isNotEmpty()) Pill("Overdue ${urgentPlantIds.size}", due = true, urgent = true)
                }
            }
            item {
                OutlinedButton(onClick = { showLiquid = true }) { Text("Gave liquid feed") }
            }
            if (dueTasks.isEmpty() && fedToday == 0 && !sprayedToday && lightToday == 0) {
                item { Text(stringResource(R.string.nothing_due), fontSize = 15.sp) }
            }
            items(dueTasks, key = { it.key }) { task ->
                if (task.kind == "stage") {
                    StageCheckCard(task)
                } else Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(task.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(task.detail, fontSize = 14.sp)
                        if (task.grouped) {
                            Text(
                                "Grouped: these plants are due within a few days of each other, so one round covers them.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.note.isNotBlank()) {
                            Text(task.note, fontSize = 13.sp, color = Color(0xFF8A4B08))
                        }
                        val late = today - task.dueDay
                        if (task.urgent) {
                            Pill("Overdue: this can harm the plant", due = true, urgent = true)
                        } else {
                            Pill(if (late <= 0L) "Due today" else "Due $late days ago", due = true)
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                Scheduler.markDone(context, task)
                                showToast(context, "Marked as done")
                            }) { Text(stringResource(R.string.done)) }
                            OutlinedButton(onClick = { Scheduler.snooze(context, task, 1) }) { Text(stringResource(R.string.tomorrow)) }
                            OutlinedButton(onClick = { Scheduler.snooze(context, task, 3) }) { Text(stringResource(R.string.in_3_days)) }
                        }
                    }
                }
            }
            if (fedToday > 0 || sprayedToday || lightToday > 0) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("\u2713  " + stringResource(R.string.completed_today), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F6B3A))
                            if (fedToday > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (fedToday == 1) "Fed 1 plant" else "Fed $fedToday plants", fontSize = 14.sp)
                                    TextButton(onClick = { Scheduler.undoToday(context, "feed") }) { Text(stringResource(R.string.undo)) }
                                }
                            }
                            if (lightToday > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (lightToday == 1) "Liquid feed: 1 plant" else "Liquid feed: $lightToday plants", fontSize = 14.sp)
                                    TextButton(onClick = { Scheduler.undoToday(context, "light") }) { Text(stringResource(R.string.undo)) }
                                }
                            }
                            if (sprayedToday) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Neem spray, whole garden", fontSize = 14.sp)
                                    TextButton(onClick = { Scheduler.undoToday(context, "spray") }) { Text(stringResource(R.string.undo)) }
                                }
                            }
                        }
                    }
                }
            }
            if (upcoming.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.coming_up)) }
                items(upcoming, key = { "up-" + it.key }) { task ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(task.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Spacer(modifier = Modifier.width(8.dp))
                                Pill(Scheduler.formatDay(task.dueDay), due = false)
                            }
                            Text(task.detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (task.kind != "stage") {
                                TextButton(onClick = {
                                    Scheduler.markDone(context, task)
                                    showToast(context, "Marked as done")
                                }) { Text(stringResource(R.string.did_it_today)) }
                            }
                        }
                    }
                }
            }
        }
        item { Text(stringResource(R.string.guidance_note), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }

    if (showLiquid) {
        LiquidFeedDialog(
            askWhere = true,
            onDismiss = { showLiquid = false },
            onSave = { what, floorId ->
                val ids = data.plants.filter { floorId.isEmpty() || it.floorId == floorId }.map { it.id }
                val added = Scheduler.logLight(context, ids, what)
                showToast(context, if (added == 1) "Saved for 1 plant" else "Saved for $added plants")
                showLiquid = false
            }
        )
    }
}

private val LiquidOptions = listOf("Liquid compost", "Vermiwash", "Jeevamrutha", "Rice water", "Other")

/** One card that asks the gardener to confirm each plant's growth stage. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StageCheckCard(task: CareTask) {
    val context = LocalContext.current
    val data = Repo.data
    val today = Scheduler.today()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(task.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Look at each plant and tap what you see now. This decides what it is fed. Times are rough guides.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            for (id in task.plantIds) {
                val plant = data.plants.firstOrNull { it.id == id }
                val type = plant?.let { KnowledgeBase.type(it.typeId) }
                if (plant != null && type != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(Scheduler.plantLabel(plant), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(Scheduler.stageNudge(plant, type, today), fontSize = 13.sp)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (s in listOf("vegetative", "flowering", "fruiting")) {
                                FilterChip(
                                    selected = plant.stage == s,
                                    onClick = { Scheduler.setStage(context, plant.id, s) },
                                    label = { Text(stageLabel(s)) }
                                )
                            }
                        }
                    }
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    Scheduler.markDone(context, task)
                    showToast(context, "Stage check done")
                }) { Text("No change for the rest") }
                OutlinedButton(onClick = { Scheduler.snooze(context, task, 1) }) { Text(stringResource(R.string.tomorrow)) }
            }
        }
    }
}

/** Quick log for liquid compost and similar light feeds. floorId is empty for all plants. */
@Composable
fun LiquidFeedDialog(askWhere: Boolean, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    val data = Repo.data
    var what by remember { mutableStateOf(LiquidOptions.first()) }
    var where by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gave liquid feed") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                for (option in LiquidOptions) {
                    Row(modifier = Modifier.fillMaxWidth().clickable { what = option }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = what == option, onClick = { what = option })
                        Text(option, fontSize = 15.sp)
                    }
                }
                if (askWhere) {
                    HorizontalDivider()
                    Text("Which plants?", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    Row(modifier = Modifier.fillMaxWidth().clickable { where = "" }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = where == "", onClick = { where = "" })
                        Text("All plants", fontSize = 15.sp)
                    }
                    for (floor in data.floors) {
                        Row(modifier = Modifier.fillMaxWidth().clickable { where = floor.id }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = where == floor.id, onClick = { where = floor.id })
                            Text(floor.name, fontSize = 15.sp)
                        }
                    }
                }
                Text(
                    "This is logged as a light feed. It does not move the main feed day.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(what, where) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

// ---------- Garden ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GardenScreen(onAddPlant: (String) -> Unit, onOpenPlant: (String) -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    var selectedFloor by remember { mutableStateOf<String?>(null) }
    var showAddFloor by remember { mutableStateOf(false) }
    val today = Scheduler.today()
    val dueNow = Scheduler.tasks(data).filter { it.dueDay <= today }
    val duePlantIds = dueNow.flatMap { it.plantIds }.toSet()
    val urgentPlantIds = dueNow.filter { it.urgent }.flatMap { it.plantIds }.toSet()
    val floors = data.floors.filter { selectedFloor == null || it.id == selectedFloor }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(stringResource(R.string.garden), "${data.plants.size} plants on ${data.floors.size} floors")
                Button(onClick = { showAddFloor = true }) { Text(stringResource(R.string.add_floor)) }
            }
        }
        if (data.floors.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFloor == null,
                            onClick = { selectedFloor = null },
                            label = { Text(stringResource(R.string.all) + " ${data.plants.size}") }
                        )
                    }
                    items(data.floors, key = { it.id }) { floor ->
                        val count = data.plants.count { it.floorId == floor.id }
                        FilterChip(
                            selected = selectedFloor == floor.id,
                            onClick = { selectedFloor = floor.id },
                            label = { Text("${floor.name} $count") }
                        )
                    }
                }
            }
        } else {
            item { Text("Add your first floor, such as Ground floor or Terrace.", fontSize = 15.sp) }
        }
        for (floor in floors) {
            val plants = data.plants.filter { it.floorId == floor.id }
            item(key = "floor-" + floor.id) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(floor.name)
                    Row {
                        if (plants.isEmpty()) {
                            TextButton(onClick = {
                                Repo.update(context) { d -> d.copy(floors = d.floors.filter { it.id != floor.id }) }
                                if (selectedFloor == floor.id) selectedFloor = null
                            }) { Text(stringResource(R.string.delete)) }
                        }
                        TextButton(onClick = { onAddPlant(floor.id) }) { Text(stringResource(R.string.add_plant)) }
                    }
                }
            }
            items(plants, key = { it.id }) { plant ->
                val type = KnowledgeBase.type(plant.typeId)
                Card(modifier = Modifier.fillMaxWidth().clickable { onOpenPlant(plant.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(type, Scheduler.plantLabel(plant))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(Scheduler.plantLabel(plant), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                (type?.name ?: "") + " · ${plant.potLitres} L · " + stageLabel(plant.stage),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Pill(
                            if (plant.id in urgentPlantIds) "Overdue"
                            else if (plant.id in duePlantIds) stringResource(R.string.due)
                            else stringResource(R.string.on_track),
                            due = plant.id in duePlantIds,
                            urgent = plant.id in urgentPlantIds
                        )
                    }
                }
            }
        }
    }

    if (showAddFloor) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFloor = false },
            title = { Text(stringResource(R.string.add_floor)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.floor_name)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) {
                        Repo.update(context) { d -> d.copy(floors = d.floors + Floor(UUID.randomUUID().toString(), clean)) }
                    }
                    showAddFloor = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showAddFloor = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

// ---------- Add plant ----------

private val PotPresets = listOf(
    "10 in pot, about 25 cm wide" to 8,
    "12 in pot, about 30 cm wide" to 14,
    "14 in pot, about 35 cm wide" to 22,
    "Grow bag, about 30 x 30 cm" to 20,
    "Large grow bag, about 45 x 45 cm" to 70
)

private val AgeOptions = listOf(
    "Just planted, or a seedling" to 0,
    "A few months old" to 3,
    "Over a year old" to 12
)

private val LastFedOptions = listOf(
    "Not sure" to -1,
    "Today" to 0,
    "About 1 week ago" to 7,
    "About 2 weeks ago" to 14,
    "A month ago or more" to 30
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPlantScreen(floorId: String, onDone: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var typeId by remember { mutableStateOf<String?>(null) }
    var nickname by remember { mutableStateOf("") }
    var litres by remember { mutableStateOf(0) }
    var customLitres by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf("vegetative") }
    var lastFedDays by remember { mutableStateOf(-1) }
    var ageMonths by remember { mutableStateOf(0) }
    val type = typeId?.let { KnowledgeBase.type(it) }

    if (type == null) {
        val matches = KnowledgeBase.types.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true) || it.localName.contains(query)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { BackButton(onClick = onDone) }
            item { ScreenTitle(stringResource(R.string.add_plant)) }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_plant)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(matches, key = { it.id }) { t ->
                Card(modifier = Modifier.fillMaxWidth().clickable {
                    typeId = t.id
                    litres = 0
                }) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(t, t.name)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(t.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            if (t.localName.isNotBlank()) Text(t.localName, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        return
    }

    val chosenLitres = if (litres > 0) litres else (customLitres.toIntOrNull() ?: 0)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BackButton(onClick = { typeId = null })
        ScreenTitle(type.name, "Best pot: ${type.potIdeal} L or more. Smallest that works: ${type.potMin} L.")
        SectionTitle("What is it growing in?")
        for ((label, size) in PotPresets) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    litres = size
                    customLitres = ""
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = litres == size, onClick = {
                    litres = size
                    customLitres = ""
                })
                Text("$label · $size L", fontSize = 15.sp)
            }
        }
        OutlinedTextField(
            value = customLitres,
            onValueChange = { text ->
                customLitres = text.filter { it.isDigit() }.take(3)
                litres = 0
            },
            label = { Text("Something else: litres") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        if (chosenLitres in 1 until type.potMin) {
            Text("This pot is small for ${type.name}. ${type.smallPotEffect}", fontSize = 13.sp, color = Color(0xFF8A4B08))
        }
        SectionTitle("Growth stage now")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in listOf("vegetative", "flowering", "fruiting")) {
                FilterChip(selected = stage == s, onClick = { stage = s }, label = { Text(stageLabel(s)) })
            }
        }
        SectionTitle("How old is the plant?")
        for ((label, months) in AgeOptions) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { ageMonths = months },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = ageMonths == months, onClick = { ageMonths = months })
                Text(label, fontSize = 15.sp)
            }
        }
        SectionTitle("When was it last fed?")
        for ((label, days) in LastFedOptions) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { lastFedDays = days },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = lastFedDays == days, onClick = { lastFedDays = days })
                Text(label, fontSize = 15.sp)
            }
        }
        Text(
            "This sets the first feed date. If you are not sure, the app waits about a week before the first feed.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it },
            label = { Text("Name for this plant (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = chosenLitres > 0,
            onClick = {
                val plant = Plant(
                    id = UUID.randomUUID().toString(),
                    floorId = floorId,
                    typeId = type.id,
                    nickname = nickname.trim(),
                    potLitres = chosenLitres,
                    stage = stage,
                    addedOn = Scheduler.today(),
                    stageCheckedOn = Scheduler.today(),
                    startedOn = Scheduler.today() - ageMonths * 30L
                )
                val today = Scheduler.today()
                val earlier = if (lastFedDays >= 0) {
                    listOf(LogEntry(UUID.randomUUID().toString(), plant.id, "feed", today - lastFedDays, "Before using the app"))
                } else {
                    emptyList()
                }
                Repo.update(context) { d -> d.copy(plants = d.plants + plant, logs = d.logs + earlier) }
                showToast(context, "Plant added")
                onDone()
            }
        ) { Text(stringResource(R.string.save)) }
        Text("Pot sizes are approximate.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- Plant detail ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantDetailScreen(plantId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    val plant = data.plants.firstOrNull { it.id == plantId }
    val type = plant?.let { KnowledgeBase.type(it.typeId) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showLiquid by remember { mutableStateOf(false) }
    var showPest by remember { mutableStateOf(false) }

    if (plant == null || type == null) {
        Column(modifier = Modifier.padding(16.dp)) {
            BackButton(onClick = onBack)
            Text("This plant is no longer in the garden.")
        }
        return
    }

    val today = Scheduler.today()
    val info = Scheduler.stageInfo(type, plant.stage)
    val nextFeed = Scheduler.nextFeedDay(data, plant)
    val floorName = data.floors.firstOrNull { it.id == plant.floorId }?.name ?: ""
    val history = data.logs.filter { it.plantId == plant.id && (it.kind == "feed" || it.kind == "light") }.sortedByDescending { it.day }.take(6)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackButton(onClick = onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(type, Scheduler.plantLabel(plant))
            Spacer(modifier = Modifier.width(12.dp))
            ScreenTitle(Scheduler.plantLabel(plant), "${type.name} · $floorName · ${plant.potLitres} L pot")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in listOf("vegetative", "flowering", "fruiting")) {
                FilterChip(
                    selected = plant.stage == s,
                    onClick = { Scheduler.setStage(context, plant.id, s) },
                    label = { Text(stageLabel(s)) }
                )
            }
        }

        if (info != null && nextFeed != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val product = prettyName(Scheduler.product(info, data.organic))
                    val fedToday = data.logs.any { it.kind == "feed" && it.plantId == plant.id && it.day == today }
                    val feedTask = Scheduler.tasks(data).firstOrNull { it.kind == "feed" && plant.id in it.plantIds }
                    val planned = feedTask?.dueDay ?: nextFeed
                    val days = planned - today
                    val whenText = when {
                        days > 1L -> "in $days days, on " + Scheduler.formatDay(planned)
                        days == 1L -> "tomorrow"
                        days == 0L -> "today"
                        else -> "was due ${-days} days ago"
                    }
                    Text("Next feed: $product, $whenText", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "This stage needs ${info.need}. Feed about every ${info.intervalDays} days. Use the dose on your product label.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (feedTask != null && feedTask.grouped) {
                        Text(
                            "Moved to the garden feed day so it is fed together with other plants.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        enabled = !fedToday,
                        onClick = {
                            Scheduler.logFeed(context, plant, product, today)
                            showToast(context, "Feeding saved")
                        }
                    ) { Text(if (fedToday) "\u2713  " + stringResource(R.string.fed_logged) else stringResource(R.string.fed_today)) }
                    OutlinedButton(onClick = { showLiquid = true }) { Text("Gave liquid feed") }
                    val lightWeek = data.logs.count { it.kind == "light" && it.plantId == plant.id && it.day > today - 7 }
                    if (lightWeek >= 2) {
                        Text(
                            "Liquid feed given $lightWeek times in the last week. More than about once a week may be too much.",
                            fontSize = 12.sp,
                            color = Color(0xFF8A4B08)
                        )
                    }
                    Text("Fed on another day?", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((label, ago) in listOf("Yesterday" to 1L, "3 days ago" to 3L, "1 week ago" to 7L)) {
                            OutlinedButton(onClick = {
                                Scheduler.logFeed(context, plant, product, today - ago)
                                showToast(context, "Feeding saved")
                            }) { Text(label, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Watering")
                val zone = Watering.zoneOf(data, plant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (z in Watering.allZones(data)) {
                        FilterChip(
                            selected = zone.id == z.id,
                            onClick = {
                                val newId = if (z.id == Watering.HAND_ZONE) "" else z.id
                                Repo.update(context) { d -> d.copy(plants = d.plants.map { if (it.id == plant.id) it.copy(zoneId = newId) else it }) }
                            },
                            label = { Text(z.name) }
                        )
                    }
                }
                Text(describeZone(zone), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Watering.advice(data, zone, today), fontSize = 14.sp)
                Text("Add drip timers on the Water screen.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val openIssues = data.pests.filter { it.plantId == plant.id && it.treatedOn == 0L }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Pests and disease")
                for (issue in openIssues) {
                    Text("${issue.what}, found " + Scheduler.formatDay(issue.foundOn) + ". Not treated yet.", fontSize = 14.sp, color = Color(0xFF8F1D14))
                }
                if (openIssues.isEmpty()) Text("Nothing reported.", fontSize = 14.sp)
                OutlinedButton(onClick = { showPest = true }) { Text("I found a pest or disease") }
            }
        }

        if (type.soil.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("Soil mix for a ${plant.potLitres} L pot")
                    for ((part, percent) in type.soil) {
                        if (percent > 0) {
                            val amount = plant.potLitres * percent / 100.0
                            Text("${prettyName(part)}: $percent% · about ${"%.1f".format(amount)} L", fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Pruning")
                if (type.pruneSoft.isNotBlank() && type.pruneSoft != "none") {
                    Text("Soft prune: ${type.pruneSoft}", fontSize = 14.sp)
                }
                if (type.pruneHard.isNotBlank() && type.pruneHard != "none") {
                    Text("Hard prune: ${type.pruneHard}", fontSize = 14.sp)
                    if (type.pruneWhen.isNotBlank()) Text("When: ${type.pruneWhen}", fontSize = 14.sp)
                } else {
                    Text("No hard pruning needed.", fontSize = 14.sp)
                }
                if (type.pruneCaution.isNotBlank()) {
                    Text(type.pruneCaution, fontSize = 13.sp, color = Color(0xFF8A4B08))
                }
                Text(
                    "Never hard-prune in peak heat, heavy rain or on a weak plant.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Good to know")
                if (type.pests.isNotEmpty()) Text("Watch for: ${type.pests.joinToString(", ")}", fontSize = 14.sp)
                val hMin = type.harvestMin
                val hMax = type.harvestMax
                if (hMin != null && hMax != null && !hMin.isNaN() && !hMax.isNaN()) {
                    Text("First harvest or flowers: about ${trimNumber(hMin)} to ${trimNumber(hMax)} months", fontSize = 14.sp)
                }
                if (type.notes.isNotBlank()) Text(type.notes, fontSize = 14.sp)
            }
        }

        if (history.isNotEmpty()) {
            SectionTitle("History")
            for (entry in history) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text((if (entry.kind == "light") "Liquid: " else "Fed: ") + entry.note, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(Scheduler.formatDay(entry.day), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { Scheduler.removeLog(context, entry.id) }) { Text("Remove", fontSize = 12.sp) }
                }
            }
        }

        HorizontalDivider()
        Text(stringResource(R.string.guidance_note), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete)) }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showLiquid) {
        LiquidFeedDialog(
            askWhere = false,
            onDismiss = { showLiquid = false },
            onSave = { what, _ ->
                Scheduler.logLight(context, listOf(plant.id), what)
                showToast(context, "Liquid feed saved")
                showLiquid = false
            }
        )
    }

    if (showPest) {
        PestDialog(
            onDismiss = { showPest = false },
            onSave = { what ->
                Scheduler.reportPest(context, plant.id, what)
                showToast(context, "Added to Today")
                showPest = false
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove this plant?") },
            text = { Text("Its history is removed too. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    Repo.update(context) { d ->
                        d.copy(
                            plants = d.plants.filter { it.id != plant.id },
                            logs = d.logs.filter { it.plantId != plant.id },
                            pests = d.pests.filter { it.plantId != plant.id }
                        )
                    }
                    onBack()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

fun trimNumber(value: Double): String =
    if (value == Math.floor(value)) value.toInt().toString() else value.toString()

// ---------- Settings ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BackButton(onClick = onBack)
        ScreenTitle(stringResource(R.string.settings))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (data.organic) stringResource(R.string.organic) else stringResource(R.string.chemical),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Which kind of feed the app suggests first.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = data.organic, onCheckedChange = { on -> Repo.update(context) { d -> d.copy(organic = on) } })
        }
        HorizontalDivider()
        Text("Feed day", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Plants that fall due within a few days of each other are fed together on one day. A plant never joins early by more than 3 days; otherwise it waits for the next feed day.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, value) in listOf("Every 2 weeks" to 14, "Every week" to 7, "Off" to 0)) {
                FilterChip(
                    selected = data.groupDays == value,
                    onClick = { Repo.update(context) { d -> d.copy(groupDays = value) } },
                    label = { Text(label) }
                )
            }
        }
        if (data.groupDays > 0) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Mon" to 1, "Tue" to 2, "Wed" to 3, "Thu" to 4, "Fri" to 5, "Sat" to 6, "Sun" to 7)) { day ->
                    FilterChip(
                        selected = data.feedWeekday == day.second,
                        onClick = { Repo.update(context) { d -> d.copy(feedWeekday = day.second) } },
                        label = { Text(day.first) }
                    )
                }
            }
        }
        HorizontalDivider()
        Text("Reminders", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("One reminder at about 7 in the morning on days with work to do.", fontSize = 14.sp)
        HorizontalDivider()
        Text("About", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("Akash Vatika 0.2.0. Your garden is stored only on this phone.", fontSize = 14.sp)
        Text(stringResource(R.string.guidance_note), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
