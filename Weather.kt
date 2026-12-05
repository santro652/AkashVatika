package com.akashvatika.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

// ---------- Ten-year city climate, bundled with the app ----------

data class MonthCare(val season: String, val waterPct: Int, val water: String, val feed: String, val watch: String)

data class City(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val tmax: List<Double>,     // 12 monthly normals, 2016 to 2025
    val tmin: List<Double>,
    val rain: List<Double>,     // average monthly total, mm
    val et0: List<Double>,      // mm per day
    val care: List<MonthCare>,
    val sow: Map<String, List<String>>,         // plant id -> good months ("Jan", "Feb" ...)
    val sowWithCare: Map<String, List<String>>
)

val MonthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

object Climate {
    var cities: List<City> = emptyList()
        private set

    fun load(context: Context) {
        if (cities.isNotEmpty()) return
        try {
            val text = context.assets.open("city_climate.json").bufferedReader().use { it.readText() }
            val all = JSONObject(text).getJSONObject("cities")
            val list = ArrayList<City>()
            val keys = all.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val c = all.getJSONObject(id)
                val n = c.getJSONObject("normal_2016_2025")
                val care = ArrayList<MonthCare>()
                val ca = c.optJSONArray("monthly_care")
                if (ca != null) {
                    for (i in 0 until ca.length()) {
                        val m = ca.getJSONObject(i)
                        care.add(
                            MonthCare(
                                m.optString("season"), m.optInt("water_demand_vs_year_avg_pct", 100),
                                m.optString("water"), m.optString("feed"), m.optString("watch")
                            )
                        )
                    }
                }
                list.add(
                    City(
                        id = id,
                        name = c.optString("name", id),
                        lat = c.optDouble("lat"),
                        lon = c.optDouble("lon"),
                        tmax = jsonDoubles(n.optJSONArray("tmax")),
                        tmin = jsonDoubles(n.optJSONArray("tmin")),
                        rain = jsonDoubles(n.optJSONArray("rain")),
                        et0 = jsonDoubles(n.optJSONArray("et0")),
                        care = care,
                        sow = monthMap(c.optJSONObject("sow_or_plant_months")),
                        sowWithCare = monthMap(c.optJSONObject("possible_with_care_months"))
                    )
                )
            }
            cities = list.sortedBy { it.name }
        } catch (e: Exception) {
            cities = emptyList()
        }
    }

    private fun monthMap(o: JSONObject?): Map<String, List<String>> {
        if (o == null) return emptyMap()
        val out = HashMap<String, List<String>>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = jsonStrings(o.optJSONArray(k))
        }
        return out
    }

    fun city(id: String): City? = cities.firstOrNull { it.id == id }

    fun seasonLabel(season: String): String = when (season) {
        "hot_dry" -> "Hot and dry"
        "wet" -> "Wet"
        "cool" -> "Cool"
        else -> "Mild"
    }
}

// ---------- Live forecast from Open-Meteo ----------

object Weather {
    private var busy = false

    private fun url(city: City, withProbability: Boolean): String {
        val daily = "temperature_2m_max,temperature_2m_min,precipitation_sum,et0_fao_evapotranspiration" +
            if (withProbability) ",precipitation_probability_max" else ""
        return "https://api.open-meteo.com/v1/forecast?latitude=${city.lat}&longitude=${city.lon}" +
            "&daily=$daily&timezone=auto&past_days=7&forecast_days=7"
    }

    private fun download(address: String): String? {
        return try {
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            try {
                if (connection.responseCode != 200) null
                else connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun parse(text: String): List<WeatherDay> {
        val daily = JSONObject(text).getJSONObject("daily")
        val time = daily.getJSONArray("time")
        val tmax = daily.optJSONArray("temperature_2m_max")
        val tmin = daily.optJSONArray("temperature_2m_min")
        val rain = daily.optJSONArray("precipitation_sum")
        val et0 = daily.optJSONArray("et0_fao_evapotranspiration")
        val prob = daily.optJSONArray("precipitation_probability_max")
        val out = ArrayList<WeatherDay>()
        for (i in 0 until time.length()) {
            out.add(
                WeatherDay(
                    day = LocalDate.parse(time.getString(i)).toEpochDay(),
                    tmax = tmax?.optDouble(i, Double.NaN) ?: Double.NaN,
                    tmin = tmin?.optDouble(i, Double.NaN) ?: Double.NaN,
                    rain = rain?.optDouble(i, 0.0) ?: 0.0,
                    prob = prob?.optInt(i, -1) ?: -1,
                    et0 = et0?.optDouble(i, Double.NaN) ?: Double.NaN
                )
            )
        }
        return out
    }

    /** Fetches the forecast in the background when a city is set and today's forecast is missing. */
    fun refresh(context: Context, force: Boolean) {
        val app = context.applicationContext
        val data = Repo.data
        val city = Climate.city(data.cityId) ?: return
        val today = LocalDate.now().toEpochDay()
        if (busy) return
        if (!force && data.weatherOn == today && data.weather.isNotEmpty()) return
        busy = true
        Thread {
            var days: List<WeatherDay> = emptyList()
            try {
                val text = download(url(city, true)) ?: download(url(city, false))
                if (text != null) days = parse(text)
            } catch (e: Exception) {
                days = emptyList()
            }
            Handler(Looper.getMainLooper()).post {
                busy = false
                if (days.isNotEmpty()) {
                    Repo.update(app) { d -> d.copy(weather = days, weatherOn = today) }
                }
            }
        }.start()
    }

    fun day(data: AppData, day: Long): WeatherDay? = data.weather.firstOrNull { it.day == day }

    fun rainOn(data: AppData, day: Long): Double = day(data, day)?.rain ?: 0.0

    /** True when the stored forecast is recent enough to act on. */
    fun fresh(data: AppData, today: Long): Boolean = data.weather.isNotEmpty() && today - data.weatherOn <= 2

    /**
     * Water need over the next three days compared with a normal day in this city.
     * 1.0 = a normal day, 1.3 = about 30% more. Null when there is no recent forecast.
     */
    fun factor(data: AppData, today: Long): Double? {
        if (!fresh(data, today)) return null
        val city = Climate.city(data.cityId) ?: return null
        val normal = city.et0.filter { !it.isNaN() }
        if (normal.isEmpty()) return null
        val yearly = normal.average()
        val next = data.weather.filter { it.day >= today && it.day <= today + 2 && !it.et0.isNaN() }.map { it.et0 }
        if (next.isEmpty() || yearly <= 0.0) return null
        return next.average() / yearly
    }
}

// ---------- Watering rules ----------

object Watering {
    const val HAND_ZONE = "hand"

    /** The built-in zone for plants that have no zone: watered by hand every day. */
    val defaultZone = Zone(HAND_ZONE, "By hand", "hand", 0, 1, 1, false)

    fun zoneOf(data: AppData, plant: Plant): Zone =
        data.zones.firstOrNull { it.id == plant.zoneId } ?: defaultZone

    fun allZones(data: AppData): List<Zone> = listOf(defaultZone) + data.zones

    fun plantsIn(data: AppData, zone: Zone): List<Plant> =
        data.plants.filter { zoneOf(data, it).id == zone.id }

    /** Rain that reached open pots yesterday and today, in mm. */
    fun recentRain(data: AppData, today: Long): Double =
        Weather.rainOn(data, today - 1) + Weather.rainOn(data, today)

    /** The day a hand-watered zone next needs water. */
    fun handDueDay(data: AppData, zone: Zone, today: Long): Long {
        val last = data.logs.filter { it.kind == "water" && it.plantId == zone.id }.maxOfOrNull { it.day }
        val factor = Weather.factor(data, today)
        val interval = if (factor != null && factor >= 1.2) 1L else maxOf(1, zone.everyDays).toLong()
        var due = if (last != null) last + interval else today
        if (!zone.covered && Weather.fresh(data, today) && recentRain(data, today) >= 5.0 && due <= today) {
            due = today + 1
        }
        return due
    }

    /** One line of advice for a zone, in plain words. */
    fun advice(data: AppData, zone: Zone, today: Long): String {
        val factor = Weather.factor(data, today)
        val rain = recentRain(data, today)
        val tomorrow = Weather.day(data, today + 1)
        if (zone.kind == "drip") {
            if (factor == null) return "No recent forecast. Keep the timer as it is and check the soil."
            if (!zone.covered && tomorrow != null && tomorrow.rain >= 8.0) {
                return "About ${tomorrow.rain.toInt()} mm of rain is forecast tomorrow. You can skip the drip tomorrow."
            }
            val capped = factor.coerceIn(0.75, 1.25)
            val suggested = maxOf(1, Math.round(zone.minutes * capped).toInt())
            val percent = Math.round((factor - 1.0) * 100).toInt()
            return when {
                suggested > zone.minutes ->
                    "The next 3 days need about $percent% more water than a normal day. Try ${zone.minutes} to $suggested minutes per run."
                suggested < zone.minutes ->
                    "The next 3 days need about ${-percent}% less water than a normal day. Try ${zone.minutes} to $suggested minutes per run."
                else -> "The timer suits the next 3 days. No change needed."
            }
        }
        if (factor == null) return "No recent forecast. Follow your usual watering and check the soil."
        if (!zone.covered && rain >= 5.0) return "About ${rain.toInt()} mm of rain reached these pots. Skip watering today."
        return if (factor >= 1.2) "Hot, dry days ahead. Water every day, early morning or evening."
        else if (factor <= 0.8) "Cooler, damp days. Water less and check the soil first."
        else "Normal watering. Check the soil first."
    }
}
