package com.akashvatika.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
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
        Repo.load(applicationContext)
        Reminders.schedule(applicationContext)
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
    object Settings : Screen()
    data class AddPlant(val floorId: String) : Screen()
    data class Detail(val plantId: String) : Screen()
}

@Composable
fun App() {
    var screen by remember { mutableStateOf<Screen>(Screen.Today) }
    val current = screen
    AskNotificationPermission()
    BackHandler(enabled = current != Screen.Today) {
        screen = if (current is Screen.AddPlant || current is Screen.Detail) Screen.Garden else Screen.Today
    }
    val showBar = current == Screen.Today || current == Screen.Garden || current == Screen.Settings
    Scaffold(
        bottomBar = {
            if (showBar) {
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
                        selected = current == Screen.Settings,
                        onClick = { screen = Screen.Settings },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.settings)) }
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
                is Screen.Settings -> SettingsScreen()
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
fun Pill(text: String, due: Boolean) {
    val bg = if (due) Color(0xFFFCE9CF) else Color(0xFFDDEEDD)
    val fg = if (due) Color(0xFF6B3A06) else Color(0xFF14502A)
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
    val upcoming = tasks.filter { it.dueDay > today && it.dueDay <= today + 14 }
    val duePlantIds = dueTasks.flatMap { it.plantIds }.toSet()
    val onTrack = data.plants.count { it.id !in duePlantIds }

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
                    if (duePlantIds.isNotEmpty()) Pill(stringResource(R.string.due) + " ${duePlantIds.size}", due = true)
                }
            }
            if (dueTasks.isEmpty()) {
                item { Text(stringResource(R.string.nothing_due), fontSize = 15.sp) }
            }
            items(dueTasks, key = { it.key }) { task ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(task.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(task.detail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val late = today - task.dueDay
                        Pill(if (late <= 0L) "Due today" else "Due $late days ago", due = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { Scheduler.markDone(context, task) }) { Text(stringResource(R.string.done)) }
                            OutlinedButton(onClick = { Scheduler.snooze(context, task, 1) }) { Text(stringResource(R.string.tomorrow)) }
                            OutlinedButton(onClick = { Scheduler.snooze(context, task, 3) }) { Text(stringResource(R.string.in_3_days)) }
                        }
                    }
                }
            }
            if (upcoming.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.coming_up)) }
                items(upcoming, key = { "up-" + it.key }) { task ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(task.title, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(Scheduler.formatDay(task.dueDay), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Text(stringResource(R.string.guidance_note), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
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
    val duePlantIds = Scheduler.tasks(data).filter { it.dueDay <= today }.flatMap { it.plantIds }.toSet()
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(Scheduler.plantLabel(plant), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                (type?.name ?: "") + " · ${plant.potLitres} L · " + stageLabel(plant.stage),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Pill(
                            if (plant.id in duePlantIds) stringResource(R.string.due) else stringResource(R.string.on_track),
                            due = plant.id in duePlantIds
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
            item { TextButton(onClick = onDone) { Text(stringResource(R.string.back)) } }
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
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(t.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        if (t.localName.isNotBlank()) Text(t.localName, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        TextButton(onClick = { typeId = null }) { Text(stringResource(R.string.back)) }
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
                    addedOn = Scheduler.today()
                )
                Repo.update(context) { d -> d.copy(plants = d.plants + plant) }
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

    if (plant == null || type == null) {
        Column(modifier = Modifier.padding(16.dp)) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Text("This plant is no longer in the garden.")
        }
        return
    }

    val today = Scheduler.today()
    val info = Scheduler.stageInfo(type, plant.stage)
    val nextFeed = Scheduler.nextFeedDay(data, plant)
    val floorName = data.floors.firstOrNull { it.id == plant.floorId }?.name ?: ""
    val history = data.logs.filter { it.plantId == plant.id }.sortedByDescending { it.day }.take(6)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        ScreenTitle(Scheduler.plantLabel(plant), "${type.name} · $floorName · ${plant.potLitres} L pot")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in listOf("vegetative", "flowering", "fruiting")) {
                FilterChip(
                    selected = plant.stage == s,
                    onClick = {
                        Repo.update(context) { d -> d.copy(plants = d.plants.map { if (it.id == plant.id) it.copy(stage = s) else it }) }
                    },
                    label = { Text(stageLabel(s)) }
                )
            }
        }

        if (info != null && nextFeed != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val product = prettyName(Scheduler.product(info, data.organic))
                    val days = nextFeed - today
                    val whenText = when {
                        days > 1L -> "in $days days"
                        days == 1L -> "tomorrow"
                        days == 0L -> "today"
                        else -> "${-days} days ago"
                    }
                    Text("Next feed: $product, $whenText", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "This stage needs ${info.need}. Feed about every ${info.intervalDays} days. Use the dose on your product label.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { Scheduler.logFeed(context, plant, product) }) { Text(stringResource(R.string.fed_today)) }
                }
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fed: ${entry.note}", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(Scheduler.formatDay(entry.day), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        HorizontalDivider()
        Text(stringResource(R.string.guidance_note), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete)) }
        Spacer(modifier = Modifier.height(24.dp))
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
                        d.copy(plants = d.plants.filter { it.id != plant.id }, logs = d.logs.filter { it.plantId != plant.id })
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

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val data = Repo.data
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
        Text("Reminders", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("One reminder at about 7 in the morning on days with work to do.", fontSize = 14.sp)
        HorizontalDivider()
        Text("About", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("Akash Vatika 0.1. Your garden is stored only on this phone.", fontSize = 14.sp)
        Text(stringResource(R.string.guidance_note), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
