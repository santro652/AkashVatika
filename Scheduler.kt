package com.akashvatika.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit

/** One job for the user. A feed day or spray day covers several plants. */
data class CareTask(
    val key: String,
    val kind: String,                       // "feed" or "spray"
    val title: String,
    val detail: String,
    val plantIds: List<String>,
    val productByPlant: Map<String, String>,
    val dueDay: Long,
    val grouped: Boolean,
    val note: String = "",
    val urgent: Boolean = false     // true when leaving it can harm the plant (shown in red)
)

private class FeedDue(val plant: Plant, val product: String, val due: Long)

/**
 * All scheduling rules. No AI: plant type + growth stage + what was done before.
 *
 * Grouping: the garden has a feed day on one weekday, every 1 or 2 weeks. A plant joins a
 * feed day when its own due date is on or before that day, or at most a few days after it.
 * Otherwise it waits for the next feed day. Waiting a little is safer than feeding early.
 */
object Scheduler {
    const val SPRAY_INTERVAL_DAYS = 14L
    const val STAGE_CHECK_DAYS = 21L

    fun today(): Long = LocalDate.now().toEpochDay()

    fun formatDay(day: Long): String =
        LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE, d MMM"))

    fun stageInfo(type: PlantType, stage: String): StageInfo? =
        type.stages[stage] ?: type.stages["vegetative"] ?: type.stages.values.firstOrNull()

    fun product(info: StageInfo, organic: Boolean): String {
        val preferred = if (organic) info.organic else info.chemical
        return preferred.firstOrNull() ?: info.organic.firstOrNull() ?: info.chemical.firstOrNull() ?: "feed"
    }

    /** The day this plant's own interval says it should next be fed. */
    fun nextFeedDay(data: AppData, plant: Plant): Long? {
        val type = KnowledgeBase.type(plant.typeId) ?: return null
        val info = stageInfo(type, plant.stage) ?: return null
        val last = data.logs.filter { it.kind == "feed" && it.plantId == plant.id }.maxOfOrNull { it.day }
        // Last feed unknown: wait a week rather than feed straight away.
        return if (last != null) last + info.intervalDays else plant.addedOn + minOf(7, info.intervalDays)
    }

    private fun weekdayOf(day: Long): Int = LocalDate.ofEpochDay(day).dayOfWeek.value

    private fun isFeedDay(day: Long, data: AppData): Boolean {
        if (weekdayOf(day) != data.feedWeekday) return false
        if (data.groupDays == 7) return true
        return Math.floorMod(Math.floorDiv(day, 7L), 2L) == 0L
    }

    private fun feedDayOnOrBefore(day: Long, data: AppData): Long {
        for (i in 0L..13L) {
            if (isFeedDay(day - i, data)) return day - i
        }
        return day
    }

    private fun feedDayAfter(day: Long, data: AppData): Long {
        for (i in 1L..14L) {
            if (isFeedDay(day + i, data)) return day + i
        }
        return day + 14L
    }

    private fun snapToWeekday(day: Long, weekday: Int): Long {
        for (i in 0L..6L) {
            if (weekdayOf(day + i) == weekday) return day + i
        }
        return day
    }

    /** Every task, due or upcoming, sorted by day. A snoozed task moves to its snooze day. */
    fun tasks(data: AppData): List<CareTask> {
        val today = today()
        val out = ArrayList<CareTask>()

        val feeds = ArrayList<FeedDue>()
        for (p in data.plants) {
            val type = KnowledgeBase.type(p.typeId) ?: continue
            val info = stageInfo(type, p.stage) ?: continue
            val due = nextFeedDay(data, p) ?: continue
            feeds.add(FeedDue(p, product(info, data.organic), due))
        }

        if (data.groupDays <= 0) {
            // No grouping: each ingredient is its own job on the day it falls due.
            val dueNow = feeds.filter { it.due <= today }.groupBy { it.product }
            for ((prod, list) in dueNow) {
                val key = "feed:$prod"
                val snoozedTo = data.snoozes[key]
                val day = if (snoozedTo != null && snoozedTo > today) snoozedTo else list.minOf { it.due }
                out.add(feedTask(data, key, list, day, false))
            }
            val later = feeds.filter { it.due > today }.groupBy { it.product + "|" + it.due }
            for ((_, list) in later) {
                val first = list.first()
                out.add(feedTask(data, "feed:${first.product}:${first.due}", list, first.due, false))
            }
        } else {
            val cycle = if (data.groupDays == 7) 7L else 14L
            val tolerance = if (cycle == 7L) 2L else 3L
            val prevDay = feedDayOnOrBefore(today, data)
            val nextDay = feedDayAfter(today, data)
            val afterNext = nextDay + cycle

            val pending = feeds.filter { it.due <= prevDay + tolerance }
            val soon = feeds.filter { it.due > prevDay + tolerance && it.due <= nextDay + tolerance }
            val later = feeds.filter { it.due > nextDay + tolerance && it.due <= afterNext + tolerance }

            if (pending.isNotEmpty()) {
                val key = "feedday:$prevDay"
                val snoozedTo = data.snoozes[key]
                val day = if (snoozedTo != null && snoozedTo > today) snoozedTo else prevDay
                out.add(feedTask(data, key, pending, day, true))
            }
            if (soon.isNotEmpty()) out.add(feedTask(data, "feedday:$nextDay", soon, nextDay, true))
            if (later.isNotEmpty()) out.add(feedTask(data, "feedday:$afterNext", later, afterNext, true))
        }

        // Spray day: one preventive neem round for every plant that needs it.
        val sprayPlants = data.plants.filter { KnowledgeBase.type(it.typeId)?.neemDays != null }
        if (sprayPlants.isNotEmpty()) {
            val last = data.logs.filter { it.kind == "spray" }.maxOfOrNull { it.day }
            var day = (last ?: sprayPlants.minOf { it.addedOn }) + SPRAY_INTERVAL_DAYS
            if (data.groupDays > 0) day = snapToWeekday(day, data.feedWeekday)
            val snoozedTo = data.snoozes["spray"]
            if (snoozedTo != null && snoozedTo > today && day <= today) day = snoozedTo
            out.add(
                CareTask(
                    key = "spray",
                    kind = "spray",
                    title = "Spray day: neem, ${sprayPlants.size} " + plural(sprayPlants.size),
                    detail = "One mix for all floors. Spray in the evening. Use the dose on your label.",
                    plantIds = sprayPlants.map { it.id },
                    productByPlant = emptyMap(),
                    dueDay = day,
                    grouped = false
                )
            )
        }
        // Stage check: ask the gardener to confirm the growth stage, because it decides the feed.
        val stagePlants = data.plants.filter { (KnowledgeBase.type(it.typeId)?.stages?.size ?: 0) > 1 }
        val stageDue = HashMap<Long, ArrayList<Plant>>()
        val stageNow = ArrayList<Plant>()
        for (p in stagePlants) {
            var due = p.stageCheckedOn + STAGE_CHECK_DAYS
            if (data.groupDays > 0) due = snapToWeekday(due, data.feedWeekday)
            if (due <= today) stageNow.add(p) else stageDue.getOrPut(due) { ArrayList() }.add(p)
        }
        if (stageNow.isNotEmpty()) {
            val snoozedTo = data.snoozes["stage"]
            val day = if (snoozedTo != null && snoozedTo > today) snoozedTo else today
            out.add(stageTask("stage", stageNow, day))
        }
        for ((day, list) in stageDue) {
            out.add(stageTask("stage:$day", list, day))
        }

        // Hand watering: one job per hand-watered zone, adjusted by the forecast.
        val hotToday = (Weather.day(data, today)?.tmax ?: 0.0) >= 33.0
        for (zone in Watering.allZones(data)) {
            if (zone.kind != "hand") continue
            val zonePlants = Watering.plantsIn(data, zone)
            if (zonePlants.isEmpty()) continue
            var due = Watering.handDueDay(data, zone, today)
            val key = "water:${zone.id}"
            val snoozedTo = data.snoozes[key]
            if (snoozedTo != null && snoozedTo > today && due <= today) due = snoozedTo
            if (due > today) continue
            val late = today - due
            val urgent = late >= 1L && hotToday
            out.add(
                CareTask(
                    key = key,
                    kind = "water",
                    title = "Water by hand: ${zone.name}, ${zonePlants.size} " + plural(zonePlants.size),
                    detail = Watering.advice(data, zone, today),
                    plantIds = if (urgent) zonePlants.map { it.id } else emptyList(),
                    productByPlant = emptyMap(),
                    dueDay = due,
                    grouped = false,
                    urgent = urgent
                )
            )
        }

        // Pests and diseases the gardener reported and has not treated yet.
        for (issue in data.pests) {
            if (issue.treatedOn > 0L) continue
            val plant = data.plants.firstOrNull { it.id == issue.plantId } ?: continue
            out.add(
                CareTask(
                    key = "pest:${issue.id}",
                    kind = "pest",
                    title = "Treat ${plantLabel(plant)}: ${issue.what}",
                    detail = "Start with the free steps: remove badly hit leaves and wash the plant with water. " +
                        "If it continues, use a labelled product such as neem oil at the label dose, in the evening.",
                    plantIds = listOf(plant.id),
                    productByPlant = emptyMap(),
                    dueDay = issue.foundOn,
                    grouped = false,
                    urgent = today - issue.foundOn >= 3L
                )
            )
        }

        return out.sortedWith(
            compareBy<CareTask>({ if (it.urgent) 0 else 1 }, { it.dueDay }, { if (it.kind == "stage") 0 else 1 })
        )
    }

    private fun stageTask(key: String, list: List<Plant>, day: Long): CareTask =
        CareTask(
            key = key,
            kind = "stage",
            title = "Stage check: ${list.size} " + plural(list.size),
            detail = list.joinToString(", ") { plantLabel(it) },
            plantIds = list.map { it.id },
            productByPlant = emptyMap(),
            dueDay = day,
            grouped = false
        )

    /** A short prompt for the stage check, based on the plant's rough age and current stage. */
    fun stageNudge(plant: Plant, type: PlantType, today: Long): String {
        val months = (today - plant.startedOn) / 30L
        val start = type.harvestMin
        return when {
            plant.stage == "vegetative" && start != null && !start.isNaN() && months.toDouble() >= start ->
                "About $months months old. First flowers or harvest often start around now. Any buds?"
            plant.stage == "vegetative" -> "Any flower buds yet?"
            plant.stage == "flowering" -> "Flowers were seen last time. Any small fruits yet?"
            else -> "Still fruiting? Tap Growing when the harvest is over."
        }
    }

    private fun plural(n: Int) = if (n == 1) "plant" else "plants"

    private fun feedTask(data: AppData, key: String, list: List<FeedDue>, day: Long, grouped: Boolean): CareTask {
        val manyLight = list.count { f ->
            val lastFeed = data.logs.filter { it.kind == "feed" && it.plantId == f.plant.id }.maxOfOrNull { it.day } ?: f.plant.addedOn
            data.logs.count { it.kind == "light" && it.plantId == f.plant.id && it.day >= lastFeed } >= 3
        }
        val note = if (manyLight > 0) {
            "$manyLight of these had liquid feed 3 or more times since the last feed. You can skip them this time."
        } else {
            ""
        }
        val byProduct = list.groupBy { it.product }
        val lines = byProduct.map { (prod, items) ->
            prettyName(prod) + ": " + items.joinToString(", ") { plantLabel(it.plant) }
        }
        return CareTask(
            key = key,
            kind = "feed",
            title = "Feed day: ${list.size} " + plural(list.size),
            detail = lines.joinToString("\n"),
            plantIds = list.map { it.plant.id },
            productByPlant = list.associate { it.plant.id to it.product },
            dueDay = day,
            grouped = grouped && list.size > 1,
            note = note
        )
    }

    fun plantLabel(p: Plant): String =
        if (p.nickname.isNotBlank()) p.nickname else (KnowledgeBase.type(p.typeId)?.name ?: "Plant")

    fun markDone(context: Context, task: CareTask) {
        val today = today()
        if (task.kind == "water") {
            val zoneId = task.key.removePrefix("water:")
            Repo.update(context) { d ->
                val already = d.logs.any { it.kind == "water" && it.plantId == zoneId && it.day == today }
                val logs = if (already) d.logs else d.logs + LogEntry(UUID.randomUUID().toString(), zoneId, "water", today, "Watered by hand")
                d.copy(logs = logs, snoozes = d.snoozes - task.key)
            }
            return
        }
        if (task.kind == "pest") {
            val issueId = task.key.removePrefix("pest:")
            Repo.update(context) { d ->
                d.copy(pests = d.pests.map { if (it.id == issueId) it.copy(treatedOn = today) else it }, snoozes = d.snoozes - task.key)
            }
            return
        }
        if (task.kind == "stage") {
            // "No change": the stage stays, and the check is counted as done.
            Repo.update(context) { d ->
                d.copy(
                    plants = d.plants.map { if (it.id in task.plantIds) it.copy(stageCheckedOn = today) else it },
                    snoozes = d.snoozes - task.key
                )
            }
            return
        }
        Repo.update(context) { d ->
            val added = if (task.kind == "spray") {
                listOf(LogEntry(UUID.randomUUID().toString(), "", "spray", today, "Neem spray, whole garden"))
            } else {
                task.plantIds
                    .filter { id -> d.logs.none { it.kind == "feed" && it.plantId == id && it.day == today } }
                    .map { id ->
                        LogEntry(UUID.randomUUID().toString(), id, "feed", today, prettyName(task.productByPlant[id] ?: "feed"))
                    }
            }
            d.copy(logs = d.logs + added, snoozes = d.snoozes - task.key)
        }
    }

    fun snooze(context: Context, task: CareTask, days: Long) {
        val until = today() + days
        Repo.update(context) { d -> d.copy(snoozes = d.snoozes + (task.key to until)) }
    }

    /** Records one feeding. Does nothing if that plant already has a feed logged on that day. */
    fun logFeed(context: Context, plant: Plant, note: String, day: Long) {
        Repo.update(context) { d ->
            if (d.logs.any { it.kind == "feed" && it.plantId == plant.id && it.day == day }) d
            else d.copy(logs = d.logs + LogEntry(UUID.randomUUID().toString(), plant.id, "feed", day, note))
        }
    }

    /** Sets the growth stage and counts the stage check as done today. */
    fun setStage(context: Context, plantId: String, stage: String) {
        val today = today()
        Repo.update(context) { d ->
            d.copy(plants = d.plants.map { if (it.id == plantId) it.copy(stage = stage, stageCheckedOn = today) else it })
        }
    }

    /** Records a light liquid feed, such as liquid compost. It does not move the main feed day. */
    fun logLight(context: Context, plantIds: List<String>, note: String): Int {
        val today = today()
        var added = 0
        Repo.update(context) { d ->
            val fresh = plantIds
                .filter { id -> d.logs.none { it.kind == "light" && it.plantId == id && it.day == today } }
                .map { id -> LogEntry(UUID.randomUUID().toString(), id, "light", today, note) }
            added = fresh.size
            d.copy(logs = d.logs + fresh)
        }
        return added
    }

    fun reportPest(context: Context, plantId: String, what: String) {
        val today = today()
        Repo.update(context) { d ->
            d.copy(pests = d.pests + PestIssue(UUID.randomUUID().toString(), plantId, what, today, 0L))
        }
    }

    fun removeLog(context: Context, logId: String) {
        Repo.update(context) { d -> d.copy(logs = d.logs.filter { it.id != logId }) }
    }

    /** Removes everything of one kind that was logged today. */
    fun undoToday(context: Context, kind: String) {
        val today = today()
        Repo.update(context) { d -> d.copy(logs = d.logs.filter { !(it.kind == kind && it.day == today) }) }
    }
}

// ---------- One reminder each morning ----------

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        KnowledgeBase.load(ctx)
        Climate.load(ctx)
        val data = Repo.read(ctx)
        val today = Scheduler.today()
        val due = Scheduler.tasks(data).filter { it.dueDay <= today }
        if (due.isNotEmpty()) Reminders.show(ctx, due)
        return Result.success()
    }
}

object Reminders {
    private const val CHANNEL = "daily"

    fun schedule(context: Context) {
        val now = LocalDateTime.now()
        var next = now.withHour(7).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delayMinutes = Duration.between(now, next).toMinutes()
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("daily-reminder", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun show(context: Context, tasks: List<CareTask>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily garden reminder", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val lines = tasks.joinToString("\n") { it.title }
        val title = if (tasks.size == 1) "1 garden job today" else "${tasks.size} garden jobs today"
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_leaf)
            .setContentTitle(title)
            .setContentText(tasks.first().title)
            .setStyle(Notification.BigTextStyle().bigText(lines))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(1, notification)
    }
}
