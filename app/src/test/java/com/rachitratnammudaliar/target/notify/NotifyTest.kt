package com.rachitratnammudaliar.target.notify

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.rachitratnammudaliar.target.data.AppDatabase
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.Lesson
import com.rachitratnammudaliar.target.data.LessonMark
import com.rachitratnammudaliar.target.data.Prefs
import com.rachitratnammudaliar.target.domain.Days
import com.rachitratnammudaliar.target.domain.Event
import com.rachitratnammudaliar.target.domain.EventKind
import com.rachitratnammudaliar.target.domain.Kind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifyTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private val zone = ZoneId.of("Europe/Vilnius")
    private val monday = LocalDate.of(2026, 11, 2)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        AppDatabase.useForTests(db)
        Prefs.resetForTests(app, rulesFrom = monday.minusDays(30))
    }

    @After fun tearDown() { db.close() }

    @Test
    fun plansTargetsWithRemindersAndLessonsInWallClockTime() = runBlocking {
        db.dao().insert(Habit(name = "Wake up", kind = Kind.BY_TIME.name, timeMinutes = 420, days = Days.WEEKDAYS, timed = true, notify = true, startDay = monday.toEpochDay()))
        db.dao().insert(Habit(name = "No reminder", kind = Kind.BY_TIME.name, timeMinutes = 400, timed = true, notify = false, startDay = monday.toEpochDay()))
        db.academic().insert(Lesson(title = "Programming", weekday = 1, startMinutes = 510, endMinutes = 600))
        val from = LocalDateTime.of(2026, 11, 2, 6, 0).atZone(zone).toInstant()
        val plan = Alarms.plan(app, from, zone, days = 1)
        assertEquals(listOf(EventKind.TARGET to "07:00", EventKind.LESSON to "08:30"), plan.map { it.first.kind to it.second.atZone(zone).toLocalTime().toString() })
        // In London the same wall-clock times are planned.
        val london = Alarms.plan(app, from, ZoneId.of("Europe/London"), days = 1)
        assertEquals(listOf("07:00", "08:30"), london.map { it.second.atZone(ZoneId.of("Europe/London")).toLocalTime().toString() })
    }

    @Test
    fun rescheduleSetsTheNextAlarm() = runBlocking {
        // This test is about the lesson alarm, so the 23:00 check-in alarm is switched off here.
        Prefs.get(app).holdCheckinOn = false
        db.academic().insert(Lesson(title = "Programming", weekday = LocalDate.now().dayOfWeek.value, startMinutes = 23 * 60 + 59, endMinutes = 23 * 60 + 59))
        Alarms.reschedule(app)
        // The routine's own clock (3.2) sets an alarm too, so look for the main one among them.
        val am = shadowOf(app.getSystemService(AlarmManager::class.java))
        val saved = Prefs.get(app).nextAlarm
        assertTrue(saved > System.currentTimeMillis())
        assertTrue(am.scheduledAlarms.any { it.triggerAtTime == saved })
    }

    @Test
    fun holdCheckinIsSetForTwentyThreeOnAWeekday() {
        HoldCheckin.schedule(app)
        val next = shadowOf(app.getSystemService(AlarmManager::class.java)).nextScheduledAlarm
        assertNotNull(next)
        val at = Instant.ofEpochMilli(next!!.triggerAtTime).atZone(ZoneId.systemDefault())
        assertEquals(23 * 60, at.hour * 60 + at.minute)
        assertTrue(com.rachitratnammudaliar.target.domain.HoldRules.asksCheckin(at.toLocalDate()))
        // Switched off: no alarm.
        Prefs.get(app).holdCheckinOn = false
        HoldCheckin.schedule(app)
        assertNull(shadowOf(app.getSystemService(AlarmManager::class.java)).nextScheduledAlarm)
    }

    private fun send(action: String, e: Event) {
        ActionReceiver().onReceive(
            app,
            Intent(app, ActionReceiver::class.java).setAction(action)
                .putExtra(ActionReceiver.KIND, e.kind.name).putExtra(ActionReceiver.REF, e.refId).putExtra(ActionReceiver.DAY, e.day.toEpochDay()),
        )
    }

    private fun eventually(check: () -> Boolean) {
        repeat(200) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (check()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out")
    }

    @Test
    fun lessonYesNoAndNoAnswer() = runBlocking {
        val id = db.academic().insert(Lesson(title = "Programming", weekday = 1, startMinutes = 510, endMinutes = 600))
        val e = Event(EventKind.LESSON, id, monday, 510)
        // No answer: nothing is stored, so the lesson stays pending; it's never marked missed for you.
        assertTrue(db.academic().lessonMarks().isEmpty())
        send(ActionReceiver.YES, e)
        eventually { runBlocking { db.academic().lessonMarks().singleOrNull()?.status == "DONE" } }
        send(ActionReceiver.NO, e)
        eventually { runBlocking { db.academic().lessonMarks().singleOrNull()?.status == "MISSED" } }
    }

    @Test
    fun aLessonAlreadyAnsweredOrATargetAlreadyDoneIsNotNotified() = runBlocking {
        val lesson = db.academic().insert(Lesson(title = "Programming", weekday = 1, startMinutes = 510, endMinutes = 600))
        val today = LocalDate.now()
        assertNotNull(Notifier.build(app, Event(EventKind.LESSON, lesson, today, 510), today))
        db.academic().putMark(LessonMark(lessonId = lesson, epochDay = today.toEpochDay(), status = "MISSED"))
        assertNull(Notifier.build(app, Event(EventKind.LESSON, lesson, today, 510), today))

        val gym = db.dao().insert(Habit(name = "Gym", kind = Kind.CHECK.name, timed = true, notify = true, startDay = today.minusDays(1).toEpochDay()))
        assertNotNull(Notifier.build(app, Event(EventKind.TARGET, gym, today, 600), today))
        send(ActionReceiver.DONE, Event(EventKind.TARGET, gym, today, 600))
        eventually { runBlocking { db.dao().logs().any { it.targetId == gym && it.type == "DONE" } } }
        assertNull(Notifier.build(app, Event(EventKind.TARGET, gym, today, 600), today))
    }

    @Test
    fun snoozeAddsAOneOffAlarmFifteenMinutesLater() = runBlocking {
        val gym = db.dao().insert(Habit(name = "Gym", kind = Kind.CHECK.name, timed = true, notify = true, startDay = LocalDate.now().toEpochDay()))
        val before = Instant.now()
        send(ActionReceiver.SNOOZE, Event(EventKind.TARGET, gym, LocalDate.now(), 600))
        eventually { Prefs.get(app).snoozes.isNotEmpty() }
        val (e, at) = Alarms.parseSnooze(Prefs.get(app).snoozes.single())!!
        assertEquals(gym, e.refId)
        assertTrue(at.isAfter(before.plusSeconds(14 * 60)) && at.isBefore(before.plusSeconds(16 * 60)))
        assertTrue(Alarms.plan(app, Instant.now()).any { it.first.refId == gym && it.second == at })
    }
}
