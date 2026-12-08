package com.planoobra3d.app

import java.io.File

internal object LocalProjects {
    fun list(filesDir: File): List<Pair<String, File>> =
        listOf("projects", "captures").flatMap { root ->
            File(filesDir, root).listFiles()?.filter { it.isDirectory }
                ?.map { root to it }.orEmpty()
        }.sortedByDescending { it.second.lastModified() }

    fun photoCount(dir: File): Int =
        dir.listFiles()?.count { it.isFile && it.extension.equals("jpg", true) } ?: 0
}
