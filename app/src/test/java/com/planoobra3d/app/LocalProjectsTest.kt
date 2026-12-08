package com.planoobra3d.app

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalProjectsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun emptyStorage() {
        assertTrue(LocalProjects.list(temp.root).isEmpty())
    }

    @Test fun bothRootsRemainIntact() {
        val legacy = temp.newFolder("projects", "same")
        val current = temp.newFolder("captures", "same")
        val original = File(legacy, "old.JPG").apply { writeText("legacy") }
        File(current, "new.jpg").writeText("current")
        File(current, "unfinished.pending").writeText("partial")
        File(current, "directory.jpg").mkdir()
        File(legacy.parentFile, "not-a-project").writeText("ignore")
        val projects = LocalProjects.list(temp.root)
        assertEquals(setOf("projects" to legacy, "captures" to current), projects.toSet())
        assertEquals(1, LocalProjects.photoCount(legacy))
        assertEquals(1, LocalProjects.photoCount(current))
        assertEquals("legacy", original.readText())
        assertEquals("current", File(current, "new.jpg").readText())
        assertTrue(File(current, "unfinished.pending").exists())
    }
}
