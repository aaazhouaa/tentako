package io.github.professorengineergit.tentako.features.translate

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.professorengineergit.tentako.data.AppGraph
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Updating some languages of an older generation must not throw away what was not replaced. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class PacksUpdateTest {
    private lateinit var root: File
    private lateinit var old: File
    private lateinit var current: File

    @Before fun setUp() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        AppGraph.init(app)
        PackCatalog.load(app)
        root = File(app.filesDir, "tinytranslate")
        root.deleteRecursively()
        // an older generation with two languages, and the empty folder of this build
        old = File(root, "0").apply { mkdirs() }
        current = File(root, PackCatalog.modelsVersion.toString()).apply { mkdirs() }
        for (name in listOf("core.ttpack", "en.ttpack", "en_in.ttpack", "en_out.ttpack", "ja.ttpack", "ja_in.ttpack", "ja_out.ttpack")) {
            File(old, name).writeText("TTPACK03")
        }
    }

    @Test fun seesWhatTheOldGenerationStillHolds() {
        Packs.init()
        assertEquals(setOf("en", "ja"), Packs.outdated.value)
        assertTrue(Packs.updatePending.value)
    }

    @Test fun keepsLanguagesThatHaveNotArrivedYet() {
        Packs.init()
        // only English made it into this generation
        for (name in listOf("core.ttpack", "en.ttpack", "en_in.ttpack", "en_out.ttpack")) File(current, name).writeText("TTPACK03")
        Packs.dropPreviousFilesFor(listOf("en", "ja"))

        assertFalse(File(old, "en.ttpack").exists())
        // Japanese has not arrived yet, so its old files stay
        assertTrue(File(old, "ja.ttpack").exists())
        assertEquals(setOf("ja"), Packs.outdated.value)
    }

    @Test fun takesTheEmptyFolderWithIt() {
        Packs.init()
        for (code in listOf("en", "ja")) {
            for (name in listOf("$code.ttpack", "${code}_in.ttpack", "${code}_out.ttpack")) File(current, name).writeText("TTPACK03")
        }
        File(current, "core.ttpack").writeText("TTPACK03")
        Packs.dropPreviousFilesFor(listOf("en"))
        Packs.dropPreviousFilesFor(listOf("ja"))

        assertFalse(old.exists())
        assertEquals(emptySet<String>(), Packs.outdated.value)
        assertFalse(Packs.updatePending.value)
    }

    @Test fun ignoringStopsTheQuestion() {
        Packs.init()
        assertTrue(Packs.updatePending.value)
        Packs.ignoreUpdate()
        assertFalse(Packs.updatePending.value)
        // the languages are still listed as updatable in the packs page
        assertEquals(setOf("en", "ja"), Packs.outdated.value)
    }
}
