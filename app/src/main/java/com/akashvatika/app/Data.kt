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
    val startedOn: Long         // rough epoch day the plant started growing
)

/**
 * One thing the user did. plantId is empty for a whole-garden job such as spray day.
 * kind: "feed" (a full feed), "light" (liquid compost and similar), "spray".
 */
data class LogEntry(val id: String, val plantId: String, val kind: String, val day: Long, val note: String)

data class AppData(
    val floors: List<Floor> = emptyList(),
    val plants: List<Plant> = emptyList(),
    val logs: List<LogEntry> = emptyList(),
    val snoozes: Map<String, Long> = emptyMap(),   // task key -> epoch day it is hidden until
    val organic: Boolean = true,
    val groupDays: Int = 14,     // feed days every 14 or 7 days; 0 = no grouping
    val feedWeekday: Int = 7     // 1 = Monday ... 7 = Sunday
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

    private fun strings(a: JSONArray?): List<String> {
        if (a == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until a.length()) out.add(a.optString(i))
        return out
    }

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
                    organic = strings(s.optJSONArray("organic")),
                    chemical = strings(s.optJSONArray("chemical"))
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
            pests = strings(o.optJSONArray("common_pests")),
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

    fun read(context: Context): AppData {
        val file = File(context.filesDir, FILE)
        if (!file.exists()) return AppData()
        return try {
            val o = JSONObject(file.readText())
            val floors = ArrayList<Floor>()
            val fa = o.optJSONArray("floors") ?: JSONArray()
            for (i in 0 until fa.length()) {
                val f = fa.getJSONObject(i)
                floors.add(Floor(f.getString("id"), f.getString("name")))
            }
            val plants = ArrayList<Plant>()
            val pa = o.optJSONArray("plants") ?: JSONArray()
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
                        startedOn = p.optLong("startedOn", p.optLong("addedOn"))
                    )
                )
            }
            val logs = ArrayList<LogEntry>()
            val la = o.optJSONArray("logs") ?: JSONArray()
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
            AppData(
                floors, plants, logs, snoozes, o.optBoolean("organic", true),
                o.optInt("groupDays", 14), o.optInt("feedWeekday", 7)
            )
        } catch (e: Exception) {
            AppData()
        }
    }

    private fun write(context: Context, d: AppData) {
        val o = JSONObject()
        val fa = JSONArray()
        for (f in d.floors) fa.put(JSONObject().put("id", f.id).put("name", f.name))
        val pa = JSONArray()
        for (p in d.plants) {
            pa.put(
                JSONObject().put("id", p.id).put("floorId", p.floorId).put("typeId", p.typeId)
                    .put("nickname", p.nickname).put("potLitres", p.potLitres).put("stage", p.stage).put("addedOn", p.addedOn)
                    .put("stageCheckedOn", p.stageCheckedOn).put("startedOn", p.startedOn)
            )
        }
        val la = JSONArray()
        for (l in d.logs) {
            la.put(JSONObject().put("id", l.id).put("plantId", l.plantId).put("kind", l.kind).put("day", l.day).put("note", l.note))
        }
        val so = JSONObject()
        for ((k, v) in d.snoozes) so.put(k, v)
        o.put("floors", fa).put("plants", pa).put("logs", la).put("snoozes", so).put("organic", d.organic)
        o.put("groupDays", d.groupDays).put("feedWeekday", d.feedWeekday)
        try {
            File(context.filesDir, FILE).writeText(o.toString())
        } catch (e: Exception) {
            // Keep the in-memory copy; the next change tries to save again.
        }
    }
}
