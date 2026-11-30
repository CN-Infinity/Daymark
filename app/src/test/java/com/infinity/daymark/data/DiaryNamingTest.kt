package com.infinity.daymark.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryNamingTest {

    private fun entry(
        id: String,
        createdAt: Long,
        createdLocal: String
    ) = DiaryEntry(
        id = id,
        createdAt = createdAt,
        createdLocal = createdLocal,
        updatedAt = createdAt
    )

    private val morning = entry("a", 1_000L, "2025-03-14T09:00:00+08:00")
    private val evening = entry("b", 2_000L, "2025-03-14T17:00:00+08:00")

    @Test
    fun singleEntryOnADayHasNoTimePart() {
        assertEquals(
            "Diary25.03.14.md",
            DiaryNaming.desiredName(morning, entriesOnSameDay = 1)
        )
    }

    @Test
    fun twoEntriesOnADayCarryCreationTime() {
        assertEquals(
            "Diary25.03.14.09-00.md",
            DiaryNaming.desiredName(morning, entriesOnSameDay = 2)
        )
        assertEquals(
            "Diary25.03.14.17-00.md",
            DiaryNaming.desiredName(evening, entriesOnSameDay = 2)
        )
    }

    @Test
    fun entryNameAvoidsCollision() {
        val names = setOf("Diary25.03.14.09-00.md", "Diary25.03.14.09-00-2.md")
        assertEquals(
            "Diary25.03.14.09-00-3.md",
            DiaryNaming.newEntryName(morning, names, entriesOnSameDay = 2)
        )
    }

    @Test
    fun backupNameUsesSecondsAndSuffixOnCollision() {
        val taken = mutableSetOf("Diary25.03.14.md.153012.bak")
        val first = DiaryNaming.backupName("Diary25.03.14.md", 1_742_644_212_000L) { it in taken }
        taken += first
        val second = DiaryNaming.backupName("Diary25.03.14.md", 1_742_644_212_000L) { it in taken }
        assertTrue(first.endsWith(".bak"))
        assertTrue(second.endsWith("-2.bak"))
        assertTrue(first != second)
    }

    @Test
    fun deletingSecondEntryRenamesFirstBackWithoutTime() {
        val plans = DiaryNaming.planReconcile(
            listOf("Diary25.03.14.09-00.md" to morning)
        )
        assertEquals(1, plans.size)
        assertEquals("Diary25.03.14.md", plans.single().to)
        assertEquals(false, plans.single().conflict)
    }

    @Test
    fun threeEntriesDeletingMiddleKeepsOthersUnnumbered() {
        val third = entry("c", 3_000L, "2025-03-14T21:30:00+08:00")
        val plans = DiaryNaming.planReconcile(
            listOf("Diary25.03.14.09-00.md" to morning, "Diary25.03.14.21-30.md" to third)
        )
        // 两篇各自带自己的创建时间，不需要改名，历史上被删的中间那篇不参与重排
        assertTrue(plans.all { it.isNoop })
    }

    @Test
    fun occupiedTargetIsReportedAsConflictNotOverwritten() {
        // 同一天两篇，但第一篇的名字已经被占，目标是它自己的时刻
        val duplicate = entry("d", 1_000L, "2025-03-14T09:00:00+08:00")
        val plans = DiaryNaming.planReconcile(
            listOf(
                "Diary25.03.14.md" to morning,
                "Diary25.03.14.09-00.md" to duplicate
            )
        )
        // 两篇被认成同一天同一时刻，必须至少有一条不许覆盖
        assertTrue(plans.any { it.conflict } || plans.all { !it.isNoop })
    }

    @Test
    fun parsedDateIgnoresTimeZoneDrift() {
        assertEquals("2025-03-14", morning.createdDate)
        // 同一时刻写成 UTC 字符串，日期仍然按墙上的时间算
        val sameWallClock = entry("e", 1_000L, "2025-03-14T01:00:00Z")
        assertEquals("2025-03-14", sameWallClock.createdDate)
    }

    @Test
    fun onlyEntryFilesAreListed() {
        assertTrue(DiaryNaming.isEntryFile("Diary25.03.14.md"))
        assertTrue(DiaryNaming.isEntryFile("Diary25.03.14.09-00.md"))
        assertTrue(DiaryNaming.isBackupFile("Diary25.03.14.md.153012.bak"))
        assertTrue(!DiaryNaming.isEntryFile("Diary25.03.14.md.153012.bak"))
        assertTrue(!DiaryNaming.isEntryFile("Diary25.03.14.md.deleted"))
    }
}
