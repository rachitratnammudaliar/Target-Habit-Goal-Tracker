package com.rachitratnammudaliar.target.backup

import androidx.room.withTransaction
import com.rachitratnammudaliar.target.data.AppDatabase

/** Reads everything for a backup, and adds a backup's contents to the database. */
class BackupStore(private val db: AppDatabase) {

    suspend fun read(): Backup.Contents {
        val a = db.academic()
        return Backup.Contents(
            db.dao().targets(), db.dao().logs(), a.courses(), a.assessments(), a.lessons(), a.lessonMarks(), a.studySessions(), a.goals(), a.picks(),
        )
    }

    /**
     * Adds [c] after what's already here, in one transaction: new ids are given out and every reference
     * in the file is pointed at them. Returns how many targets and courses were added.
     */
    suspend fun add(c: Backup.Contents): Pair<Int, Int> = db.withTransaction {
        val dao = db.dao()
        val a = db.academic()
        val sortStart = dao.maxSort() + 1
        val targetIds = c.targets.mapIndexed { i, t ->
            t.id to dao.insertWithEntries(t.copy(id = 0, sortOrder = sortStart + i), c.entries.filter { it.targetId == t.id })
        }.toMap()
        val courseStart = (a.courses().maxOfOrNull { it.sortOrder } ?: 0) + 1
        val courseIds = c.courses.mapIndexed { i, course ->
            course.id to a.insertCourse(course.copy(id = 0, sortOrder = courseStart + i), c.assessments.filter { it.courseId == course.id })
        }.toMap()
        val lessonIds = c.lessons.associate { l -> l.id to a.insert(l.copy(id = 0, courseId = l.courseId?.let { courseIds[it] })) }
        c.lessonMarks.forEach { m -> lessonIds[m.lessonId]?.let { a.putMark(m.copy(id = 0, lessonId = it)) } }
        // Only one timer can run at a time: a running session from the file is kept only if none runs here.
        var running = a.runningSession() != null
        c.study.forEach { s ->
            val course = courseIds[s.courseId] ?: return@forEach
            if (s.endMillis == null) {
                if (running) return@forEach
                running = true
            }
            a.insert(s.copy(id = 0, courseId = course))
        }
        c.goals.forEach { g -> a.insert(g.copy(id = 0, courseId = g.courseId?.let { courseIds[it] }, targetId = g.targetId?.let { targetIds[it] })) }
        // A topic already planned here for that day and subject is kept; the file's other topics are added.
        val taken = a.picks().map { Triple(it.epochDay, it.courseId, it.topic.lowercase()) }.toMutableSet()
        c.picks.forEach { p ->
            val course = courseIds[p.courseId] ?: return@forEach
            if (taken.add(Triple(p.epochDay, course, p.topic.lowercase()))) a.putPick(p.copy(id = 0, courseId = course))
        }
        c.targets.size to c.courses.size
    }
}
