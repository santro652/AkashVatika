package com.akashvatika.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// ---------- What the user owns ----------

data class Floor(val id: String, val name: String)

data class Plant(
    val id: String,
    val floorId: String,
    val typeId: String,
    val nickname: String,
    val potLitres: Int,
    val stage: String,      // "vegetative", "flowering" or "fruiting"
    val addedOn: Long,      // epoch day the plant was added to the app
    val stageCheckedOn: Long,   // epoch day the user last confirmed the stage
    val startedOn: Long,        // rough epoch day the plant started growing
    val zoneId: String = ""     // watering zone; empty = watered by hand, every day
)

/**
 * One thing the user did. plantId is the plant, or empty for a whole-garden job,
 * or a zone id for "water", or a bin id for "compost".
 * kind: "feed", "light" (liquid compost and similar), "spray", "water", "compost".
 */
data class LogEntry(val id: String, val plantId: String, val kind: String, val day: Long, val note: String)

/** How a group of plants is watered. kind: "hand" or "drip". */
data class Zone(
    val id: String,
    val name: String,
    val kind: String,
    val minutes: Int,       // drip: minutes per run on a normal day
    val runsPerDay: Int,    // drip: runs per day
    val everyDays: Int,     // 1 = every day, 2 = alternate days
    val covered: Boolean    // true when rain does not reach these pots
)

data class PestIssue(val id: String, val plantId: String, val what: String, val foundOn: Long, val treatedOn: Long)

data class Product(val id: String, val name: String, val rate: Double, val unit: String, val oil: Boolean)

data class Expense(val id: String, val item: String, val amount: Int, val day: Long)

data class Harvest(val id: String, val plantName: String, val grams: Int, val day: Long)

data class Bin(val id: String, val name: String, val startedOn: Long)

data class WeatherDay(val day: Long, val tmax: Double, val tmin: Double, val rain: Double, val prob: Int, val et0: Double)

data class AppData(
    val floors: List<Floor> = emptyList(),
    val plants: List<Plant> = emptyList(),
    val logs: List<LogEntry> = emptyList(),
    val snoozes: Map<String, Long> = emptyMap(),   // task key -> epoch day it is hidden until
    val organic: Boolean = true,
    val groupDays: Int = 14,     // feed days every 14 or 7 days; 0 = no grouping
    val feedWeekday: Int = 7,    // 1 = Monday ... 7 = Sunday
    val cityId: String = "",
    val zones: List<Zone> = emptyList(),
    val pests: List<PestIssue> = emptyList(),
    val products: List<Product> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val harvests: List<Harvest> = emptyList(),
    val checks: Set<String> = emptySet(),
    val bins: List<Bin> = emptyList(),
    val weather: List<WeatherDay> = emptyList(),
    val weatherOn: Long = 0L     // epoch day the forecast was fetched
)

// ---------- Bundled knowledge base ----------

data class StageInfo(val need: String, val intervalDays: Int, val organic: List<String>, val chemical: List<String>)

data class PlantType(
    val id: String,
    val name: String,
    val localName: String,
    val category: String,
    val potIdeal: Int,
    val potMin: Int,
    val smallPotEffect: String,
    val soil: Map<String, Int>,
    val stages: Map<String, StageInfo>,
    val pests: List<String>,
    val neemDays: Int?,
    val pruneSoft: String,
    val pruneHard: String,
    val pruneWhen: String,
    val pruneCaution: String,
    val harvestMin: Double?,
    val harvestMax: Double?,
    val notes: String
)

fun jsonStrings(a: JSONArray?): List<String> {
    if (a == null) return emptyList()
    val out = ArrayList<String>()
    for (i in 0 until a.length()) out.add(a.optString(i))
    return out
}

fun jsonDoubles(a: JSONArray?): List<Double> {
    if (a == null) return emptyList()
    val out = ArrayList<Double>()
    for (i in 0 until a.length()) out.add(a.optDouble(i, Double.NaN))
    return out
}

object KnowledgeBase {
    var types: List<PlantType> = emptyList()
        private set
    private var byId: Map<String, PlantType> = emptyMap()

    fun load(context: Context) {
        if (types.isNotEmpty()) return
        val text = context.assets.open("plant_knowledge_base.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("plants")
        val list = ArrayList<PlantType>()
        for (i in 0 until arr.length()) {
            list.add(parse(arr.getJSONObject(i)))
        }
        types = list.sortedBy { it.name }
        byId = list.associateBy { it.id }
    }

    fun type(id: String): PlantType? = byId[id]

    private fun parse(o: JSONObject): PlantType {
        val stages = LinkedHashMap<String, StageInfo>()
        val st = o.optJSONObject("stages")
        if (st != null) {
            val keys = st.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val s = st.getJSONObject(k)
                stages[k] = StageInfo(
                    need = s.optString("need"),
                    intervalDays = s.optInt("interval_days", 14),
                    organic = jsonStrings(s.optJSONArray("organic")),
                    chemical = jsonStrings(s.optJSONArray("chemical"))
                )
            }
        }
        val soil = LinkedHashMap<String, Int>()
        val sm = o.optJSONObject("soil_mix_percent")
        if (sm != null) {
            val keys = sm.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                soil[k] = sm.optInt(k)
            }
        }
        val pot = o.optJSONObject("pot_litres")
        val pr = o.optJSONObject("pruning")
        val hv = if (o.isNull("time_to_first_harvest_months")) null else o.optJSONObject("time_to_first_harvest_months")
        val local = o.optJSONObject("local_names")
        return PlantType(
            id = o.getString("id"),
            name = o.getString("name"),
            localName = local?.optString("hi") ?: "",
            category = o.optString("category"),
            potIdeal = pot?.optInt("ideal", 10) ?: 10,
            potMin = pot?.optInt("workable_min", 5) ?: 5,
            smallPotEffect = pot?.optString("small_pot_effect") ?: "",
            soil = soil,
            stages = stages,
            pests = jsonStrings(o.optJSONArray("common_pests")),
            neemDays = if (o.isNull("neem_preventive_days")) null else o.optInt("neem_preventive_days"),
            pruneSoft = pr?.optString("soft") ?: "",
            pruneHard = pr?.optString("hard") ?: "",
            pruneWhen = pr?.optString("hard_when") ?: "",
            pruneCaution = pr?.optString("caution") ?: "",
            harvestMin = hv?.optDouble("min"),
            harvestMax = hv?.optDouble("max"),
            notes = o.optString("notes")
        )
    }
}

/** Turns "bone_meal" into "Bone meal" and "NPK_19_19_19" into "NPK 19:19:19". */
fun prettyName(raw: String): String {
    if (raw.startsWith("NPK_")) return "NPK " + raw.removePrefix("NPK_").replace('_', ':')
    val s = raw.replace('_', ' ')
    return s.replaceFirstChar { it.uppercase() }
}

// ---------- Storage: one JSON file in the app's private folder ----------

object Repo {
    var data by mutableStateOf(AppData())
        private set
    private var loaded = false
    private const val FILE = "garden.json"

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        data = read(context)
    }

    fun update(context: Context, change: (AppData) -> AppData) {
        val next = change(data)
        data = next
        write(context.applicationContext, next)
    }

    private fun arr(o: JSONObject, name: String): JSONArray = o.optJSONArray(name) ?: JSONArray()

    fun read(context: Context): AppData {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return AppData()
        return try {
            parse(JSONObject(file.readText()))
        } catch (e: Exception) {
            AppData()
        }
    }

    private fun parse(o: JSONObject): AppData {
        val floors = ArrayList<Floor>()
        val fa = arr(o, "floors")
        for (i in 0 until fa.length()) {
            val f = fa.getJSONObject(i)
            floors.add(Floor(f.getString("id"), f.getString("name")))
        }
        val plants = ArrayList<Plant>()
        val pa = arr(o, "plants")
        for (i in 0 until pa.length()) {
            val p = pa.getJSONObject(i)
            plants.add(
                Plant(
                    id = p.getString("id"),
                    floorId = p.getString("floorId"),
                    typeId = p.getString("typeId"),
                    nickname = p.optString("nickname"),
                    potLitres = p.optInt("potLitres", 10),
                    stage = p.optString("stage", "vegetative"),
                    addedOn = p.optLong("addedOn"),
                    stageCheckedOn = p.optLong("stageCheckedOn", p.optLong("addedOn")),
                    startedOn = p.optLong("startedOn", p.optLong("addedOn")),
                    zoneId = p.optString("zoneId")
                )
            )
        }
        val logs = ArrayList<LogEntry>()
        val la = arr(o, "logs")
        for (i in 0 until la.length()) {
            val l = la.getJSONObject(i)
            logs.add(LogEntry(l.getString("id"), l.optString("plantId"), l.getString("kind"), l.getLong("day"), l.optString("note")))
        }
        val snoozes = HashMap<String, Long>()
        val so = o.optJSONObject("snoozes")
        if (so != null) {
            val keys = so.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                snoozes[k] = so.optLong(k)
            }
        }
        val zones = ArrayList<Zone>()
        val za = arr(o, "zones")
        for (i in 0 until za.length()) {
            val z = za.getJSONObject(i)
            zones.add(
                Zone(
                    z.getString("id"), z.optString("name"), z.optString("kind", "hand"), z.optInt("minutes", 5),
                    z.optInt("runsPerDay", 1), z.optInt("everyDays", 1), z.optBoolean("covered", false)
                )
            )
        }
        val pests = ArrayList<PestIssue>()
        val pe = arr(o, "pests")
        for (i in 0 until pe.length()) {
            val x = pe.getJSONObject(i)
            pests.add(PestIssue(x.getString("id"), x.optString("plantId"), x.optString("what"), x.optLong("foundOn"), x.optLong("treatedOn", 0L)))
        }
        val products = ArrayList<Product>()
        val pr = arr(o, "products")
        for (i in 0 until pr.length()) {
            val x = pr.getJSONObject(i)
            products.add(Product(x.getString("id"), x.optString("name"), x.optDouble("rate", 0.0), x.optString("unit", "ml"), x.optBoolean("oil", false)))
        }
        val expenses = ArrayList<Expense>()
        val ex = arr(o, "expenses")
        for (i in 0 until ex.length()) {
            val x = ex.getJSONObject(i)
            expenses.add(Expense(x.getString("id"), x.optString("item"), x.optInt("amount"), x.optLong("day")))
        }
        val harvests = ArrayList<Harvest>()
        val ha = arr(o, "harvests")
        for (i in 0 until ha.length()) {
            val x = ha.getJSONObject(i)
            harvests.add(Harvest(x.getString("id"), x.optString("plantName"), x.optInt("grams"), x.optLong("day")))
        }
        val bins = ArrayList<Bin>()
        val ba = arr(o, "bins")
        for (i in 0 until ba.length()) {
            val x = ba.getJSONObject(i)
            bins.add(Bin(x.getString("id"), x.optString("name"), x.optLong("startedOn")))
        }
        val weather = ArrayList<WeatherDay>()
        val wa = arr(o, "weather")
        for (i in 0 until wa.length()) {
            val x = wa.getJSONObject(i)
            weather.add(
                WeatherDay(
                    x.optLong("day"), x.optDouble("tmax", Double.NaN), x.optDouble("tmin", Double.NaN),
                    x.optDouble("rain", 0.0), x.optInt("prob", -1), x.optDouble("et0", Double.NaN)
                )
            )
        }
        return AppData(
            floors = floors,
            plants = plants,
            logs = logs,
            snoozes = snoozes,
            organic = o.optBoolean("organic", true),
            groupDays = o.optInt("groupDays", 14),
            feedWeekday = o.optInt("feedWeekday", 7),
            cityId = o.optString("cityId"),
            zones = zones,
            pests = pests,
            products = products,
            expenses = expenses,
            harvests = harvests,
            checks = jsonStrings(o.optJSONArray("checks")).toSet(),
            bins = bins,
            weather = weather,
            weatherOn = o.optLong("weatherOn", 0L)
        )
    }

    private fun num(v: Double): Any = if (v.isNaN()) JSONObject.NULL else v

    private fun write(context: Context, d: AppData) {
        val o = JSONObject()
        val fa = JSONArray()
        for (f in d.floors) fa.put(JSONObject().put("id", f.id).put("name", f.name))
        val pa = JSONArray()
        for (p in d.plants) {
            pa.put(
                JSONObject().put("id", p.id).put("floorId", p.floorId).put("typeId", p.typeId)
                    .put("nickname", p.nickname).put("potLitres", p.potLitres).put("stage", p.stage).put("addedOn", p.addedOn)
                    .put("stageCheckedOn", p.stageCheckedOn).put("startedOn", p.startedOn).put("zoneId", p.zoneId)
            )
        }
        val la = JSONArray()
        for (l in d.logs) {
            la.put(JSONObject().put("id", l.id).put("plantId", l.plantId).put("kind", l.kind).put("day", l.day).put("note", l.note))
        }
        val so = JSONObject()
        for ((k, v) in d.snoozes) so.put(k, v)
        val za = JSONArray()
        for (z in d.zones) {
            za.put(
                JSONObject().put("id", z.id).put("name", z.name).put("kind", z.kind).put("minutes", z.minutes)
                    .put("runsPerDay", z.runsPerDay).put("everyDays", z.everyDays).put("covered", z.covered)
            )
        }
        val pe = JSONArray()
        for (x in d.pests) {
            pe.put(JSONObject().put("id", x.id).put("plantId", x.plantId).put("what", x.what).put("foundOn", x.foundOn).put("treatedOn", x.treatedOn))
        }
        val pr = JSONArray()
        for (x in d.products) {
            pr.put(JSONObject().put("id", x.id).put("name", x.name).put("rate", x.rate).put("unit", x.unit).put("oil", x.oil))
        }
        val ex = JSONArray()
        for (x in d.expenses) ex.put(JSONObject().put("id", x.id).put("item", x.item).put("amount", x.amount).put("day", x.day))
        val ha = JSONArray()
        for (x in d.harvests) ha.put(JSONObject().put("id", x.id).put("plantName", x.plantName).put("grams", x.grams).put("day", x.day))
        val ba = JSONArray()
        for (x in d.bins) ba.put(JSONObject().put("id", x.id).put("name", x.name).put("startedOn", x.startedOn))
        val wa = JSONArray()
        for (x in d.weather) {
            wa.put(
                JSONObject().put("day", x.day).put("tmax", num(x.tmax)).put("tmin", num(x.tmin))
                    .put("rain", num(x.rain)).put("prob", x.prob).put("et0", num(x.et0))
            )
        }
        val ch = JSONArray()
        for (c in d.checks) ch.put(c)
        o.put("floors", fa).put("plants", pa).put("logs", la).put("snoozes", so).put("organic", d.organic)
        o.put("groupDays", d.groupDays).put("feedWeekday", d.feedWeekday).put("cityId", d.cityId)
        o.put("zones", za).put("pests", pe).put("products", pr).put("expenses", ex).put("harvests", ha)
        o.put("bins", ba).put("weather", wa).put("checks", ch).put("weatherOn", d.weatherOn)
        try {
            File(context.filesDir, FILE).writeText(o.toString())
        } catch (e: Exception) {
            // Keep the in-memory copy; the next change tries to save again.
        }
    }
}
