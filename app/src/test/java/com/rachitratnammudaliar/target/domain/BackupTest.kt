package com.rachitratnammudaliar.target.domain

import com.rachitratnammudaliar.target.backup.Backup
import com.rachitratnammudaliar.target.data.Assessment
import com.rachitratnammudaliar.target.data.Course
import com.rachitratnammudaliar.target.data.Entry
import com.rachitratnammudaliar.target.data.GoalEntity
import com.rachitratnammudaliar.target.data.Habit
import com.rachitratnammudaliar.target.data.Lesson
import com.rachitratnammudaliar.target.data.LessonMark
import com.rachitratnammudaliar.target.data.StudyPick
import com.rachitratnammudaliar.target.data.StudySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    @Test
    fun roundTrip() {
        val run = Habit(id = 4, name = "Run", emoji = "🏃", kind = "AMOUNT", goalValue = 10.0, unit = "km", days = Days.WEEKDAYS, health = "RUN_DISTANCE", step = 1.0, startDay = 20000, sortOrder = 2, createdAt = 5, weeklyTimes = 3, weekTotal = true)
        val wake = Habit(id = 7, name = "Wake up", emoji = "⏰", kind = "BY_TIME", timeMinutes = 420, startDay = 20001, createdAt = 6, dayTimes = "2=480;6=540", pauseStart = 20020, pauseEnd = 20025)
        val logs = listOf(
            Entry(targetId = 4, epochDay = 20010, type = "HEALTH", value = 6.4, createdAt = 1),
            Entry(targetId = 4, epochDay = 20010, type = "AMOUNT", value = 2.0, createdAt = 2),
            Entry(targetId = 7, epochDay = 20010, type = "TIME", value = 415.0, createdAt = 3),
            Entry(targetId = 7, epochDay = 20011, type = "SKIP", createdAt = 4),
            Entry(targetId = 7, epochDay = 20012, type = "NOTE", createdAt = 4, note = "Exam week"),
            Entry(targetId = 99, epochDay = 20011, type = "DONE", createdAt = 4),
        )
        val back = Backup.decode(Backup.encode(listOf(run, wake), logs))
        assertEquals(listOf(run, wake), back.targets)
        assertEquals(logs.take(5), back.entries)
    }

    @Test
    fun rejectsOtherFilesAndSkipsBrokenEntries() {
        assertThrows(IllegalArgumentException::class.java) { Backup.decode("{\"format\":\"kitchtally-backup\"}") }
        assertThrows(IllegalArgumentException::class.java) { Backup.decode("not json") }
        val back = Backup.decode(
            """{"format":"target-backup","targets":[{"ref":1,"name":"Gym","kind":"NOPE","days":0,"goalValue":-3},{"ref":2,"name":" "}],
               "logs":[{"target":1,"epochDay":20000,"type":"DONE","value":1},{"target":2,"epochDay":20000,"value":1},{"target":1,"value":1}]}""",
        )
        assertEquals(1, back.targets.size)
        assertEquals("CHECK", back.targets[0].kind)
        assertEquals(Days.ALL, back.targets[0].days)
        assertEquals(1.0, back.targets[0].goalValue, 0.0)
        assertEquals(1, back.entries.size)
    }

    @Test
    fun version3RoundTripWithEverything() {
        val run = Habit(id = 4, name = "Run", kind = "AMOUNT", goalValue = 10.0, minValue = 2.0, unit = "km", schedule = "WEEKDAY", days = Days.WEEKDAYS, notify = true, startDay = 20000, createdAt = 5)
        val course = Course(id = 9, name = "Programming", semester = "Autumn 2026", target = 1000, floor = 800, sortOrder = 0, createdAt = 7)
        val c = Backup.Contents(
            targets = listOf(run),
            entries = listOf(Entry(targetId = 4, epochDay = 20010, type = "PARTLY", value = 3.5, createdAt = 1), Entry(targetId = 4, epochDay = 20011, type = "MISSED", createdAt = 2)),
            courses = listOf(course),
            assessments = listOf(
                Assessment(courseId = 9, name = "As1", details = "Operators", weight = 500, deadlineDay = 20020, status = "GRADED", score = 950, provisional = true, flag = "GREEN", flagNote = "Good", sortOrder = 0),
                Assessment(courseId = 9, name = "Exam", weight = 9500, isExam = true, sortOrder = 1),
            ),
            lessons = listOf(Lesson(id = 3, courseId = 9, title = "Lecture", weekday = 2, startMinutes = 510, endMinutes = 600, place = "A-101", createdAt = 8), Lesson(id = 5, title = "Free", weekday = 6, startMinutes = 600, endMinutes = 660, createdAt = 9)),
            lessonMarks = listOf(LessonMark(lessonId = 3, epochDay = 20010, status = "DONE", createdAt = 3)),
            study = listOf(StudySession(courseId = 9, startMillis = 1000, endMillis = 4600, epochDay = 20010), StudySession(courseId = 9, startMillis = 9000, endMillis = null, epochDay = 20011)),
            goals = listOf(GoalEntity(title = "Average 8+", horizon = "LONG", type = "SEMESTER_AVERAGE", threshold = 800, courseId = null, targetId = 4, startDay = 20000, endDay = 20100, createdAt = 4)),
        )
        val back = Backup.decode(Backup.encode(c))
        assertEquals(c, back)
    }

    @Test
    fun studyPicksRoundTripAndBrokenOnesAreSkipped() {
        val course = Course(id = 9, name = "Programming", createdAt = 7)
        val picks = listOf(StudyPick(epochDay = 20010, courseId = 9, topic = "Binary trees", doneAt = 55), StudyPick(epochDay = 20011, courseId = 9, topic = "Recursion"))
        val c = Backup.Contents(targets = emptyList(), entries = emptyList(), courses = listOf(course), picks = picks)
        assertEquals(picks, Backup.decode(Backup.encode(c)).picks)

        val back = Backup.decode(
            """{"format":"target-backup","version":3,"targets":[],"courses":[{"ref":1,"name":"Maths"}],
               "picks":[{"epochDay":5,"course":1,"topic":"  Limits "},{"epochDay":5,"course":1,"topic":"Derivatives"},{"epochDay":5,"course":1,"topic":"limits"},
                        {"epochDay":6,"course":1,"topic":""},{"epochDay":7,"course":99,"topic":"No such course"},{"course":1,"topic":"No day"}]}""",
        )
        // Several topics on one day are kept; the same topic twice is not.
        assertEquals(listOf("Limits", "Derivatives"), back.picks.map { it.topic })
    }

    @Test
    fun version2FilesStillImport() {
        val back = Backup.decode(
            """{"format":"target-backup","version":2,"targets":[{"ref":1,"name":"Gym","kind":"CHECK","days":127,"weeklyTimes":3,"weekTotal":false}],
               "logs":[{"target":1,"epochDay":20000,"type":"DONE","value":1}]}""",
        )
        assertEquals(3, back.targets.single().weeklyTimes)
        assertEquals("CUSTOM", back.targets.single().schedule)
        assertEquals(false, back.targets.single().notify)
        assertEquals(1, back.entries.size)
        assertEquals(emptyList<Course>(), back.courses)
    }

    @Test
    fun brokenAcademicRowsAreSkipped() {
        val back = Backup.decode(
            """{"format":"target-backup","version":3,"targets":[],
               "courses":[{"ref":1,"name":"Maths","target":5000},{"ref":2,"name":""}],
               "assessments":[{"course":1,"name":"As1","weight":500,"score":1200},{"course":2,"name":"X","weight":100},{"course":1,"name":"Y","weight":20000}],
               "lessons":[{"ref":1,"title":"L","weekday":9,"startMinutes":0,"endMinutes":60},{"ref":2,"title":"M","weekday":1,"startMinutes":540,"endMinutes":600,"course":77}],
               "lessonMarks":[{"lesson":2,"epochDay":1,"status":"MAYBE"},{"lesson":2,"epochDay":1,"status":"DONE"}],
               "study":[{"course":1,"startMillis":10,"endMillis":5,"epochDay":1}],
               "goals":[{"title":"G","type":"X","startDay":1,"horizon":"WEEKLY"}]}""",
        )
        assertEquals(1000, back.courses.single().target)
        assertEquals(listOf("As1"), back.assessments.map { it.name })
        assertEquals(null, back.assessments.single().score)
        assertEquals(listOf("M"), back.lessons.map { it.title })
        assertEquals(null, back.lessons.single().courseId)
        assertEquals(listOf("DONE"), back.lessonMarks.map { it.status })
        assertEquals(0, back.study.size)
        assertEquals("LONG", back.goals.single().horizon)
    }

    @Test
    fun everyDaysSurvivesAndAnOldFileMeansZero() {
        val shower = Habit(id = 1, name = "Shower", kind = "CHECK", startDay = 20000, createdAt = 1, everyDays = 3)
        assertEquals(listOf(shower), Backup.decode(Backup.encode(listOf(shower), emptyList())).targets)
        val old = """{"format":"target-backup","version":3,"targets":[{"ref":1,"name":"Gym","kind":"CHECK","startDay":20000}],"logs":[]}"""
        assertEquals(0, Backup.decode(old).targets.single().everyDays)
    }

    @Test
    fun aBedtimeAfterMidnightSurvives() {
        val bed = Habit(id = 1, name = "In bed", kind = "BY_TIME", timeMinutes = 23 * 60 + 45, dayTimes = "5=1560;6=1560", startDay = 20000, createdAt = 1)
        assertEquals(listOf(bed), Backup.decode(Backup.encode(listOf(bed), emptyList())).targets)
    }
}
