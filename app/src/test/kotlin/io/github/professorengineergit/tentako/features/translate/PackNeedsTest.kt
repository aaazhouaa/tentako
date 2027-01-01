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

/** The download question must list exactly the files that are still missing. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class PackNeedsTest {
    private lateinit var app: android.app.Application
    private lateinit var dir: File

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        AppGraph.init(app)
        File(app.filesDir, "tinytranslate").deleteRecursively()
        dir = File(File(app.filesDir, "tinytranslate"), PackCatalog.modelsVersion.toString())
    }

    @Test fun aFreshPairNeedsCoreAndBothLanguages() {
        val missing = Packs.needs("en", "zh")
        assertEquals(
            listOf(
                PackNeed.Role.CORE,
                PackNeed.Role.SOURCE_EMB,
                PackNeed.Role.SOURCE_ENCODER,
                PackNeed.Role.TARGET_EMB,
                PackNeed.Role.TARGET_DECODER,
            ),
            missing.map { it.role },
        )
        assertEquals(PackCatalog.core?.bytes, missing.first().file.bytes)
        assertFalse(Packs.has("en", "zh"))
    }

    @Test fun onlyWhatIsNotOnDiskIsListed() {
        dir.mkdirs()
        for (name in listOf("core.ttpack", "en.ttpack", "en_in.ttpack")) File(dir, name).writeText("TTPACK03")

        assertEquals(
            listOf(PackNeed.Role.TARGET_EMB, PackNeed.Role.TARGET_DECODER),
            Packs.needs("en", "zh").map { it.role },
        )

        for (name in listOf("zh.ttpack", "zh_out.ttpack")) File(dir, name).writeText("TTPACK03")
        Packs.init()
        assertTrue(Packs.has("en", "zh"))
        assertTrue(Packs.needs("en", "zh").isEmpty())
    }
}
