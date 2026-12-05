package com.akashvatika.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import java.time.LocalDate
import java.util.UUID

private val Amber = Color(0xFF8A4B08)

fun oneDecimal(value: Double): String {
    val text = "%.1f".format(value)
    return if (text.endsWith(".0")) text.dropLast(2) else text
}

@Composable
fun Muted(text: String) {
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, fontSize = 15.sp)
    }
}

// ---------- Water and weather ----------

fun describeZone(zone: Zone): String {
    val every = if (zone.everyDays <= 1) "every day" else "on alternate days"
    val rain = if (zone.covered) ", under cover" else ""
    return if (zone.kind == "drip") {
        "Drip timer: ${zone.minutes} minutes, ${zone.runsPerDay} " + (if (zone.runsPerDay == 1) "time" else "times") + " a day, $every$rain"
    } else {
        "By hand, $every$rain"
    }
}

@Composable
fun WaterScreen() {
    val context = LocalContext.current
    val data = Repo.data
    val today = Scheduler.today()
    val city = Climate.city(data.cityId)
    var editing by remember { mutableStateOf<Zone?>(null) }
    var adding by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ScreenTitle("Water and weather", city?.name ?: "Choose your city") }
        if (city == null) {
            item { Text("Pick the nearest city. The app uses it for the forecast and for normal weather. It does not track your location.", fontSize = 14.sp) }
            items(Climate.cities, key = { it.id }) { c ->
                Card(modifier = Modifier.fillMaxWidth().clickable {
                    Repo.update(context) { d -> d.copy(cityId = c.id, weather = emptyList(), weatherOn = 0L) }
                    Weather.refresh(context, true)
                }) {
                    Text(c.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(14.dp))
                }
            }
            item { Muted("More cities will be added.") }
        } else {
            val now = Weather.day(data, today)
            val fresh = Weather.fresh(data, today)
            val factor = Weather.factor(data, today)
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (now != null && fresh) {
                            Text("${oneDecimal(now.tmax)}° / ${oneDecimal(now.tmin)}°", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            val chance = if (now.prob >= 0) " (${now.prob}% chance)" else ""
                            Text(if (now.rain >= 1.0) "Rain today: about ${oneDecimal(now.rain)} mm$chance" else "No rain expected today", fontSize = 15.sp)
                            if (factor != null) {
                                val percent = Math.round(factor * 100).toInt()
                                Text("The next 3 days need about $percent% of a normal day's water.", fontSize = 15.sp)
                            }
                            Muted("Live forecast, fetched " + Scheduler.formatDay(data.weatherOn) + ". Forecasts can be wrong; check the soil.")
                        } else {
                            Text("No recent forecast.", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Muted("Connect to the internet and tap Refresh. Until then the app uses your usual watering days.")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                Weather.refresh(context, true)
                                showToast(context, "Fetching the forecast")
                            }) { Text("Refresh") }
                            TextButton(onClick = { Repo.update(context) { d -> d.copy(cityId = "") } }) { Text("Change city") }
                        }
                    }
                }
            }

            val month = LocalDate.now().monthValue - 1
            val care = city.care.getOrNull(month)
            if (care != null && city.tmax.size == 12 && city.rain.size == 12) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle("A normal ${MonthNames[month]} in ${city.name}: " + Climate.seasonLabel(care.season))
                            Text(
                                "Highs about ${oneDecimal(city.tmax[month])}°, lows about ${oneDecimal(city.tmin[month])}°, rain about ${city.rain[month].toInt()} mm. " +
                                    "Water need is about ${care.waterPct}% of the yearly average.",
                                fontSize = 14.sp
                            )
                            Text("Water: ${care.water}", fontSize = 14.sp)
                            Text("Feed: ${care.feed}", fontSize = 14.sp)
                            Text("Watch for: ${care.watch}", fontSize = 14.sp)
                            Muted("Historic average, 2016 to 2025, for the city area. This year and your rooftop may differ.")
                        }
                    }
                }
                val past = data.weather.filter { it.day < today && it.day >= today - 7 && !it.tmax.isNaN() }
                if (past.size >= 5) {
                    val diff = past.map { it.tmax }.average() - city.tmax[month]
                    val rainWeek = past.sumOf { it.rain }
                    val normalWeek = city.rain[month] * 7.0 / 30.0
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SectionTitle("Last 7 days against normal")
                                Text(
                                    (if (diff >= 0) "Days were ${oneDecimal(diff)}° warmer" else "Days were ${oneDecimal(-diff)}° cooler") +
                                        " than a normal ${MonthNames[month]}.",
                                    fontSize = 14.sp
                                )
                                Text("Rain: about ${rainWeek.toInt()} mm, against about ${normalWeek.toInt()} mm in a normal week.", fontSize = 14.sp)
                                Muted("Recent days come from weather models, not a station on your roof.")
                            }
                        }
                    }
                }
            }

            item { SectionTitle("How your plants are watered") }
            items(Watering.allZones(data), key = { "zone-" + it.id }) { zone ->
                val count = Watering.plantsIn(data, zone).size
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${zone.name} · $count " + (if (count == 1) "plant" else "plants"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Muted(describeZone(zone))
                        if (count > 0) Text(Watering.advice(data, zone, today), fontSize = 14.sp)
                        if (zone.id != Watering.HAND_ZONE) {
                            TextButton(onClick = { editing = zone }) { Text("Edit") }
                        }
                    }
                }
            }
            item { OutlinedButton(onClick = { adding = true }) { Text("Add a drip timer or zone") } }
            item { Muted("Set each plant's zone on its plant page. The app suggests timer changes; it cannot change the timer itself.") }

            val ahead = data.weather.filter { it.day > today }.sortedBy { it.day }
            if (fresh && ahead.isNotEmpty()) {
                item { SectionTitle("Next days") }
                items(ahead, key = { "day-" + it.day }) { w ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(Scheduler.formatDay(w.day), fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("${oneDecimal(w.tmax)}° / ${oneDecimal(w.tmin)}°", fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(if (w.rain >= 1.0) "${oneDecimal(w.rain)} mm" else "dry", fontSize = 14.sp)
                    }
                }
            }
            item { Muted("Weather data by Open-Meteo.com") }
        }
    }

    val current = editing
    if (adding || current != null) {
        ZoneDialog(
            zone = current,
            onDismiss = {
                adding = false
                editing = null
            },
            onSave = { saved ->
                Repo.update(context) { d ->
                    if (d.zones.any { it.id == saved.id }) d.copy(zones = d.zones.map { if (it.id == saved.id) saved else it })
                    else d.copy(zones = d.zones + saved)
                }
                adding = false
                editing = null
            },
            onDelete = { id ->
                Repo.update(context) { d ->
                    d.copy(
                        zones = d.zones.filter { it.id != id },
                        plants = d.plants.map { if (it.zoneId == id) it.copy(zoneId = "") else it }
                    )
                }
                adding = false
                editing = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZoneDialog(zone: Zone?, onDismiss: () -> Unit, onSave: (Zone) -> Unit, onDelete: (String) -> Unit) {
    var name by remember { mutableStateOf(zone?.name ?: "") }
    var kind by remember { mutableStateOf(zone?.kind ?: "drip") }
    var minutes by remember { mutableStateOf((zone?.minutes ?: 3).toString()) }
    var runs by remember { mutableStateOf((zone?.runsPerDay ?: 1).toString()) }
    var everyDays by remember { mutableStateOf(zone?.everyDays ?: 1) }
    var covered by remember { mutableStateOf(zone?.covered ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (zone == null) "New watering zone" else "Edit zone") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name, such as Terrace timer A") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == "drip", onClick = { kind = "drip" }, label = { Text("Drip timer") })
                    FilterChip(selected = kind == "hand", onClick = { kind = "hand" }, label = { Text("By hand") })
                }
                if (kind == "drip") {
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { text -> minutes = text.filter { it.isDigit() }.take(3) },
                        label = { Text("Minutes per run") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = runs,
                        onValueChange = { text -> runs = text.filter { it.isDigit() }.take(2) },
                        label = { Text("Runs per day") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = everyDays <= 1, onClick = { everyDays = 1 }, label = { Text("Every day") })
                    FilterChip(selected = everyDays > 1, onClick = { everyDays = 2 }, label = { Text("Alternate days") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rain does not reach these pots", fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = covered, onCheckedChange = { covered = it })
                }
                if (zone != null) {
                    TextButton(onClick = { onDelete(zone.id) }) { Text("Delete this zone") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val clean = name.trim()
                if (clean.isNotEmpty()) {
                    onSave(
                        Zone(
                            id = zone?.id ?: UUID.randomUUID().toString(),
                            name = clean,
                            kind = kind,
                            minutes = maxOf(1, minutes.toIntOrNull() ?: 3),
                            runsPerDay = maxOf(1, runs.toIntOrNull() ?: 1),
                            everyDays = everyDays,
                            covered = covered
                        )
                    )
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

private val PestOptions = listOf(
    "Aphids (small soft insects)", "Mealybugs (white cotton)", "Mites (fine webs, speckled leaves)",
    "Whitefly", "Caterpillars or borers", "Leaf spots or fungus", "Something else"
)

@Composable
fun PestDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var what by remember { mutableStateOf(PestOptions.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What did you find?") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                for (option in PestOptions) {
                    RadioRow(option, what == option) { what = option }
                }
                Muted("This adds a job to Today. It turns red if it is not treated in 3 days.")
            }
        },
        confirmButton = { TextButton(onClick = { onSave(what) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

// ---------- More ----------

@Composable
fun MoreScreen(onOpen: (Screen) -> Unit) {
    val entries = listOf(
        Triple("What to plant this month", "From ten years of weather for your city", Screen.Sow as Screen),
        Triple("Mix calculator", "How much to add for one sprayer or can", Screen.Mix as Screen),
        Triple("Spend and harvest", "What you bought and what you picked", Screen.Log as Screen),
        Triple("Season checklist", "Get ready for summer and the monsoon", Screen.Checklist as Screen),
        Triple("Compost", "Track your bin from scraps to ready", Screen.Compost as Screen),
        Triple(stringResource(R.string.settings), "Feed day, organic or chemical, about", Screen.Settings as Screen)
    )
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenTitle("More")
        for (entry in entries) {
            Card(modifier = Modifier.fillMaxWidth().clickable { onOpen(entry.third) }) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(entry.first, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Muted(entry.second)
                }
            }
        }
    }
}

// ---------- What to plant this month ----------

@Composable
fun SowScreen(onBack: () -> Unit) {
    val data = Repo.data
    val city = Climate.city(data.cityId)
    val month = LocalDate.now().monthValue - 1
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackButton(onClick = onBack)
        ScreenTitle("What to plant", if (city != null) "${MonthNames[month]} in ${city.name}" else "")
        if (city == null) {
            Text("Choose your city on the Water screen first.", fontSize = 15.sp)
        } else {
            val name = MonthNames[month]
            val good = KnowledgeBase.types.filter { city.sow[it.id]?.contains(name) == true }
            val withCare = KnowledgeBase.types.filter { city.sowWithCare[it.id]?.contains(name) == true }
            for (group in listOf("fruiting_veg,legume,root,rhizome" to "Vegetables", "leafy,herb" to "Greens and herbs", "flower" to "Flowers")) {
                val cats = group.first.split(",")
                val names = good.filter { it.category in cats }.map { it.name }
                if (names.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionTitle(group.second + ": good to sow or plant now")
                            Text(names.joinToString(", "), fontSize = 14.sp)
                        }
                    }
                }
            }
            val others = listOf("fruiting_veg", "legume", "root", "rhizome", "leafy", "herb", "flower")
            val trees = good.filter { it.category !in others }.map { it.name }
            if (trees.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionTitle("Fruit and long-lived plants")
                        Text(trees.joinToString(", "), fontSize = 14.sp)
                    }
                }
            }
            if (withCare.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SectionTitle("Possible with extra care")
                        Text(withCare.joinToString(", ") { it.name }, fontSize = 14.sp)
                    }
                }
            }
            Muted("Based on the 2016 to 2025 average weather for the city and simple temperature and rain rules. These are rough and not yet reviewed by a local gardener. This year may differ.")
        }
    }
}

// ---------- Mix calculator ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    var name by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("ml") }
    var litres by remember { mutableStateOf("2") }
    var oil by remember { mutableStateOf(false) }
    val rateValue = rate.toDoubleOrNull() ?: 0.0
    val litresValue = litres.toDoubleOrNull() ?: 0.0

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackButton(onClick = onBack)
        ScreenTitle("Mix calculator", "For leaf sprays and pot drenches")
        if (data.products.isNotEmpty()) {
            Muted("Your saved products")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in data.products) {
                    FilterChip(
                        selected = name == p.name,
                        onClick = {
                            name = p.name
                            rate = oneDecimal(p.rate)
                            unit = p.unit
                            oil = p.oil
                        },
                        label = { Text(p.name) }
                    )
                }
            }
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product, such as neem oil") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            value = rate,
            onValueChange = { text -> rate = text.filter { it.isDigit() || it == '.' }.take(6) },
            label = { Text("Rate on the label, per litre of water") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = unit == "ml", onClick = { unit = "ml" }, label = { Text("ml per litre") })
            FilterChip(selected = unit == "g", onClick = { unit = "g" }, label = { Text("grams per litre") })
        }
        Muted("Sprayer or can size")
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (size in listOf("1", "2", "5", "16")) {
                FilterChip(selected = litres == size, onClick = { litres = size }, label = { Text("$size L") })
            }
        }
        OutlinedTextField(
            value = litres,
            onValueChange = { text -> litres = text.filter { it.isDigit() || it == '.' }.take(5) },
            label = { Text("Litres of water") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("It is an oil, such as neem oil", fontSize = 14.sp, modifier = Modifier.weight(1f))
            Switch(checked = oil, onCheckedChange = { oil = it })
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (rateValue > 0.0 && litresValue > 0.0) {
                    val label = if (name.isBlank()) "product" else name.trim()
                    Text("${oneDecimal(rateValue * litresValue)} $unit of $label", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("in ${oneDecimal(litresValue)} litres of water", fontSize = 15.sp)
                    if (oil) {
                        Text("plus about ${oneDecimal(litresValue)} ml of emulsifier or liquid soap (1 ml per litre), so the oil mixes", fontSize = 14.sp)
                    }
                    HorizontalDivider()
                    Text("1. Half-fill the sprayer or can with water.", fontSize = 14.sp)
                    Text(if (oil) "2. Add the emulsifier, then the oil. Shake well." else "2. Add the product. Stir or shake well.", fontSize = 14.sp)
                    Text("3. Top up to ${oneDecimal(litresValue)} litres and mix again.", fontSize = 14.sp)
                    Text("4. Spray in the evening. Use it all today; do not store the mix.", fontSize = 14.sp)
                } else {
                    Text("Enter the rate printed on your product.", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Muted("The app never guesses a dose. No label rate, no number.")
                }
            }
        }
        Button(
            enabled = name.isNotBlank() && rateValue > 0.0,
            onClick = {
                val clean = name.trim()
                Repo.update(context) { d ->
                    d.copy(products = d.products.filter { it.name != clean } + Product(UUID.randomUUID().toString(), clean, rateValue, unit, oil))
                }
                showToast(context, "Product saved")
            }
        ) { Text("Save this product") }
        Text(
            "Labels differ a lot. Raw neem oil can be 15 to 30 ml per litre, while concentrates need far less. Never go above the label rate, and do not mix two products unless both labels allow it.",
            fontSize = 13.sp,
            color = Amber
        )
    }
}

// ---------- Spend and harvest ----------

private val QuickItems = listOf("Vermicompost", "Neem oil", "Seeds", "Pots and grow bags", "Cocopeat", "Seaweed extract", "Tools", "Other")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    val today = Scheduler.today()
    val year = LocalDate.now().year
    var buying by remember { mutableStateOf<String?>(null) }
    var harvesting by remember { mutableStateOf(false) }
    val spent = data.expenses.filter { LocalDate.ofEpochDay(it.day).year == year }.sumOf { it.amount }
    val grams = data.harvests.filter { LocalDate.ofEpochDay(it.day).year == year }.sumOf { it.grams }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackButton(onClick = onBack)
        ScreenTitle("Spend and harvest", "This year, kept only on this phone")
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Muted("Spent in $year")
                    Text("₹$spent", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Muted("Harvested in $year")
                    Text(if (grams >= 1000) "${oneDecimal(grams / 1000.0)} kg" else "$grams g", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        SectionTitle("Add a purchase")
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (item in QuickItems) {
                FilterChip(selected = false, onClick = { buying = item }, label = { Text(item) })
            }
        }
        SectionTitle("Add a harvest")
        OutlinedButton(onClick = { harvesting = true }) { Text("I picked something") }

        val recent = (data.expenses.map { Triple(it.day, "${it.item}: ₹${it.amount}", "e:" + it.id) } +
            data.harvests.map { Triple(it.day, "${it.plantName} harvest: ${it.grams} g", "h:" + it.id) })
            .sortedByDescending { it.first }.take(15)
        if (recent.isNotEmpty()) {
            SectionTitle("Recent")
            for (row in recent) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(row.second, fontSize = 14.sp)
                        Muted(Scheduler.formatDay(row.first))
                    }
                    TextButton(onClick = {
                        val id = row.third.drop(2)
                        Repo.update(context) { d ->
                            if (row.third.startsWith("e:")) d.copy(expenses = d.expenses.filter { it.id != id })
                            else d.copy(harvests = d.harvests.filter { it.id != id })
                        }
                    }) { Text("Remove", fontSize = 12.sp) }
                }
            }
        }
    }

    val item = buying
    if (item != null) {
        var amount by remember(item) { mutableStateOf("") }
        var custom by remember(item) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { buying = null },
            title = { Text(item) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item == "Other") {
                        OutlinedTextField(value = custom, onValueChange = { custom = it }, label = { Text("What was it?") }, singleLine = true)
                    }
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { text -> amount = text.filter { it.isDigit() }.take(6) },
                        label = { Text("Price in rupees") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = amount.toIntOrNull() ?: 0
                    if (value > 0) {
                        val label = if (item == "Other" && custom.isNotBlank()) custom.trim() else item
                        Repo.update(context) { d -> d.copy(expenses = d.expenses + Expense(UUID.randomUUID().toString(), label, value, today)) }
                        showToast(context, "Purchase saved")
                    }
                    buying = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { buying = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (harvesting) {
        val names = data.plants.map { Scheduler.plantLabel(it) }.distinct() + "Other"
        var plantName by remember { mutableStateOf(names.first()) }
        var size by remember { mutableStateOf(250) }
        AlertDialog(
            onDismissRequest = { harvesting = false },
            title = { Text("What did you pick?") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    for (n in names) {
                        RadioRow(n, plantName == n) { plantName = n }
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (option in listOf("Small, 100 g" to 100, "Medium, 250 g" to 250, "Large, 500 g" to 500, "1 kg" to 1000)) {
                            FilterChip(selected = size == option.second, onClick = { size = option.second }, label = { Text(option.first) })
                        }
                    }
                    Muted("Weights are rough guesses unless you weigh the harvest.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    Repo.update(context) { d -> d.copy(harvests = d.harvests + Harvest(UUID.randomUUID().toString(), plantName, size, today)) }
                    showToast(context, "Harvest saved")
                    harvesting = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { harvesting = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

// ---------- Season checklist ----------

private val SummerList = listOf(
    "Mulch every pot",
    "Check each drip emitter for blocks",
    "Fix a shade net over the hottest side",
    "Move small pots out of afternoon sun",
    "Group pots close so they shade each other",
    "Keep a filled drum or bucket for hand watering",
    "Finish repotting and hard pruning before the heat",
    "Raise drip timers step by step as the app suggests"
)

private val MonsoonList = listOf(
    "Clear the drain holes of every pot",
    "Raise pots off the floor on bricks or stands",
    "Stake tall plants against wind",
    "Cut drip minutes, or switch the timer off on rainy days",
    "Remove saucers so water does not stand",
    "Watch for fungus: remove spotted leaves early",
    "Move cactus and succulents under cover",
    "Feed in smaller amounts, and not before heavy rain"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChecklistScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    var season by remember { mutableStateOf("summer") }
    val list = if (season == "summer") SummerList else MonsoonList
    val done = list.indices.count { "$season:$it" in data.checks }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BackButton(onClick = onBack)
        ScreenTitle("Season checklist", "$done of ${list.size} done")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = season == "summer", onClick = { season = "summer" }, label = { Text("Before summer") })
            FilterChip(selected = season == "monsoon", onClick = { season = "monsoon" }, label = { Text("Before the monsoon") })
        }
        for (index in list.indices) {
            val key = "$season:$index"
            val checked = key in data.checks
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    Repo.update(context) { d -> d.copy(checks = if (checked) d.checks - key else d.checks + key) }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, onCheckedChange = { on ->
                    Repo.update(context) { d -> d.copy(checks = if (on) d.checks + key else d.checks - key) }
                })
                Text(list[index], fontSize = 15.sp)
            }
        }
        TextButton(onClick = {
            Repo.update(context) { d -> d.copy(checks = d.checks.filter { !it.startsWith("$season:") }.toSet()) }
        }) { Text("Clear this list for next year") }
        Muted("General preparation tips. Adapt them to your roof.")
    }
}

// ---------- Compost ----------

@Composable
fun CompostScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val data = Repo.data
    val today = Scheduler.today()
    var adding by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackButton(onClick = onBack)
        ScreenTitle("Compost", "From kitchen scraps to ready compost")
        if (data.bins.isEmpty()) {
            Text("Add a bin to start tracking.", fontSize = 15.sp)
        }
        for (bin in data.bins) {
            val logs = data.logs.filter { it.kind == "compost" && it.plantId == bin.id }
            val week = logs.filter { it.day > today - 7 }
            val greens = week.count { it.note == "greens" }
            val browns = week.count { it.note == "browns" }
            val lastTurn = logs.filter { it.note == "turned" }.maxOfOrNull { it.day }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${bin.name} · day ${today - bin.startedOn + 1}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Muted("Often ready in 2 to 3 months, when it is dark, crumbly and smells of earth.")
                    Text("This week: $greens greens, $browns browns", fontSize = 14.sp)
                    if (greens > browns + 1) {
                        Text("Add more browns (dry leaves, paper, cocopeat). Too many greens makes it wet and smelly.", fontSize = 13.sp, color = Amber)
                    }
                    if (lastTurn == null || today - lastTurn >= 7) {
                        Text("Turn the pile: it has not been mixed for a week.", fontSize = 13.sp, color = Amber)
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (action in listOf("greens" to "Added greens", "browns" to "Added browns", "turned" to "Turned it", "watered" to "Sprinkled water")) {
                            OutlinedButton(onClick = {
                                Repo.update(context) { d ->
                                    d.copy(logs = d.logs + LogEntry(UUID.randomUUID().toString(), bin.id, "compost", today, action.first))
                                }
                                showToast(context, "Saved")
                            }) { Text(action.second, fontSize = 13.sp) }
                        }
                    }
                    TextButton(onClick = {
                        Repo.update(context) { d ->
                            d.copy(bins = d.bins.filter { it.id != bin.id }, logs = d.logs.filter { !(it.kind == "compost" && it.plantId == bin.id) })
                        }
                        showToast(context, "Bin finished")
                    }) { Text("Compost is ready: finish this bin") }
                }
            }
        }
        OutlinedButton(onClick = { adding = true }) { Text("Add a bin") }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("Something wrong?")
                Text("Smells sour: add browns and turn it.", fontSize = 14.sp)
                Text("Too dry, nothing happening: sprinkle water.", fontSize = 14.sp)
                Text("Flies: cover fresh scraps with browns.", fontSize = 14.sp)
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("Bin ${data.bins.size + 1}") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New compost bin") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) {
                        Repo.update(context) { d -> d.copy(bins = d.bins + Bin(UUID.randomUUID().toString(), clean, today)) }
                    }
                    adding = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
