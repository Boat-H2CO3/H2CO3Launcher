package org.koishi.launcher.h2co3.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koishi.launcher.h2co3core.download.DefaultCacheRepository
import org.koishi.launcher.h2co3core.download.DefaultDependencyManager
import org.koishi.launcher.h2co3core.download.MojangDownloadProvider
import org.koishi.launcher.h2co3core.download.game.GameLibrariesTask
import org.koishi.launcher.h2co3core.download.game.LibraryDownloadTask
import org.koishi.launcher.h2co3core.game.Artifact
import org.koishi.launcher.h2co3core.game.DefaultGameRepository
import org.koishi.launcher.h2co3core.game.Library
import org.koishi.launcher.h2co3core.game.Version

class GameLibrariesTaskDependenciesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun exposesLibraryDownloadTasksAsDependencies() {
        val dependencyManager = DefaultDependencyManager(
            DefaultGameRepository(temp.newFolder("mc")),
            MojangDownloadProvider(),
            DefaultCacheRepository(temp.newFolder("cache").toPath())
        )
        val version = Version("game-test").setLibraries(emptyList())
        val task = GameLibrariesTask(
            dependencyManager,
            version,
            true,
            listOf(
                Library(Artifact("net.sf.jopt-simple", "jopt-simple", "5.0.4")),
                Library(Artifact("org.lwjgl", "lwjgl", "3.4.3"))
            )
        )
        assertTrue(task.getDependencies().isEmpty())

        task.execute()

        val pending = task.getDependencies()
        assertEquals(1, pending.size)
        assertTrue(pending.single() is LibraryDownloadTask)
    }

    @Test
    fun skipsLwjglLibraries() {
        val dependencyManager = DefaultDependencyManager(
            DefaultGameRepository(temp.newFolder("mc")),
            MojangDownloadProvider(),
            DefaultCacheRepository(temp.newFolder("cache").toPath())
        )
        val task = GameLibrariesTask(
            dependencyManager,
            Version("game-test").setLibraries(emptyList()),
            true,
            listOf(Library(Artifact("org.lwjgl", "lwjgl", "3.4.3")))
        )

        task.execute()

        assertTrue(task.getDependencies().isEmpty())
    }
}
