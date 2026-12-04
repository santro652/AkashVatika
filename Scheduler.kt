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
    val kind: String,          // "feed" or "spray"
    val title: String,
    val detail: String,
    val plantIds: List<String>,
    val product: String,
    val dueDay: Long
)

/** All scheduling rules. No AI: plant type + growth stage + what was done before. */
object Scheduler {
    const val SPRAY_INTERVAL_DAYS = 14L

    fun today(): Long = LocalDate.now().toEpochDay()

    fun formatDay(day: Long): String =
        LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE, d MMM"))

    fun stageInfo(type: PlantType, stage: String): StageInfo? =
        type.stages[stage] ?: type.stages["vegetative"] ?: type.stages.values.firstOrNull()

    fun product(info: StageInfo, organic: Boolean): String {
        val preferred = if (organic) info.organic else info.chemical
        return preferred.firstOrNull() ?: info.organic.firstOrNull() ?: info.chemical.firstOrNull() ?: "feed"
    }

    /** The day this plant should next be fed, or null if its type is unknown. */
    fun nextFeedDay(data: AppData, plant: Plant): Long? {
        val type = KnowledgeBase.type(plant.typeId) ?: return null
        val info = stageInfo(type, plant.stage) ?: return null
        val last = data.logs.filter { it.kind == "feed" && it.plantId == plant.id }.maxOfOrNull { it.day }
        return (last ?: plant.addedOn) + info.intervalDays
    }

    /** Every task, due or upcoming, sorted by day. A snoozed task moves to its snooze day. */
    fun tasks(data: AppData): List<CareTask> {
        val today = today()
        val out = ArrayList<CareTask>()

        // Feed days: plants that are due are grouped by ingredient, so the user mixes once.
        class Feed(val plant: Plant, val product: String, val due: Long)
        val feeds = ArrayList<Feed>()
        for (p in data.plants) {
            val type = KnowledgeBase.type(p.typeId) ?: continue
            val info = stageInfo(type, p.stage) ?: continue
            val due = nextFeedDay(data, p) ?: continue
            feeds.add(Feed(p, product(info, data.organic), due))
        }
        val dueNow = feeds.filter { it.due <= today }.groupBy { it.product }
        for ((prod, list) in dueNow) {
            val key = "feed:$prod"
            val snoozedTo = data.snoozes[key]
            val day = if (snoozedTo != null && snoozedTo > today) snoozedTo else list.minOf { it.due }
            out.add(feedTask(key, prod, list.map { it.plant }, day))
        }
        val later = feeds.filter { it.due > today }.groupBy { it.product + "|" + it.due }
        for ((_, list) in later) {
            val first = list.first()
            out.add(feedTask("feed:${first.product}:${first.due}", first.product, list.map { it.plant }, first.due))
        }

        // Spray day: one preventive neem round for every plant that needs it.
        val sprayPlants = data.plants.filter { KnowledgeBase.type(it.typeId)?.neemDays != null }
        if (sprayPlants.isNotEmpty()) {
            val last = data.logs.filter { it.kind == "spray" }.maxOfOrNull { it.day }
            var day = (last ?: sprayPlants.minOf { it.addedOn }) + SPRAY_INTERVAL_DAYS
            val snoozedTo = data.snoozes["spray"]
            if (snoozedTo != null && snoozedTo > today && day <= today) day = snoozedTo
            out.add(
                CareTask(
                    key = "spray",
                    kind = "spray",
                    title = "Spray day: neem, ${sprayPlants.size} " + plural(sprayPlants.size),
                    detail = "One mix for all floors. Spray in the evening. Use the dose on your label.",
                    plantIds = sprayPlants.map { it.id },
                    product = "neem_oil",
                    dueDay = day
                )
            )
        }
        return out.sortedBy { it.dueDay }
    }

    private fun plural(n: Int) = if (n == 1) "plant" else "plants"

    private fun feedTask(key: String, product: String, plants: List<Plant>, day: Long): CareTask {
        val names = plants.map { plantLabel(it) }
        val shown = names.take(4).joinToString(", ") + if (names.size > 4) " and ${names.size - 4} more" else ""
        return CareTask(
            key = key,
            kind = "feed",
            title = "Feed day: ${prettyName(product)}, ${plants.size} " + plural(plants.size),
            detail = shown,
            plantIds = plants.map { it.id },
            product = product,
            dueDay = day
        )
    }

    fun plantLabel(p: Plant): String =
        if (p.nickname.isNotBlank()) p.nickname else (KnowledgeBase.type(p.typeId)?.name ?: "Plant")

    fun markDone(context: Context, task: CareTask) {
        val today = today()
        Repo.update(context) { d ->
            val added = if (task.kind == "spray") {
                listOf(LogEntry(UUID.randomUUID().toString(), "", "spray", today, "Neem spray, whole garden"))
            } else {
                task.plantIds.map { LogEntry(UUID.randomUUID().toString(), it, "feed", today, prettyName(task.product)) }
            }
            d.copy(logs = d.logs + added, snoozes = d.snoozes - task.key)
        }
    }

    fun snooze(context: Context, task: CareTask, days: Long) {
        val until = today() + days
        Repo.update(context) { d -> d.copy(snoozes = d.snoozes + (task.key to until)) }
    }

    fun logFeed(context: Context, plant: Plant, note: String) {
        val today = today()
        Repo.update(context) { d ->
            d.copy(logs = d.logs + LogEntry(UUID.randomUUID().toString(), plant.id, "feed", today, note))
        }
    }
}

// ---------- One reminder each morning ----------

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        KnowledgeBase.load(ctx)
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
