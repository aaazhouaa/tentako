package io.github.professorengineergit.tentako.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.professorengineergit.tentako.data.AppGraph
import io.github.professorengineergit.tentako.data.Settings
import io.github.professorengineergit.tentako.features.translate.PackCatalog
import io.github.professorengineergit.tentako.features.translate.Packs
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class PacksPageTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: android.app.Application
    private lateinit var root: File

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        root = File(app.filesDir, "tinytranslate")
        root.deleteRecursively()
        AppGraph.init(app)
    }

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalSettings provides Settings()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    PacksPage()
                }
            }
        }
        compose.waitForIdle()
    }

    private fun put(folder: File, code: String) {
        folder.mkdirs()
        for (name in listOf("core.ttpack", "$code.ttpack", "${code}_in.ttpack", "${code}_out.ttpack")) {
            File(folder, name).writeText("TTPACK03")
        }
    }

    /** the settings screen scrolls around every page: the page itself must not add another scroll */
    @Test fun scrollsInsideTheSettingsScreenWithoutFallingOver() = show()

    @Test fun asksBeforeDownloadingALanguage() {
        show()
        compose.onNodeWithText("Chinese").performScrollTo().performClick()
        compose.onNodeWithText("Download the Chinese language pack?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Download the Chinese language pack?").assertDoesNotExist()
    }

    @Test fun asksBeforeDownloadingEveryLanguage() {
        show()
        compose.onNodeWithText("Download all languages").performClick()
        compose.onNodeWithText("Download all languages?").assertExists()
    }

    @Test fun asksBeforeUpdatingAnOldLanguage() {
        put(File(root, "0"), "zh")
        Packs.init()
        show()
        compose.onNodeWithText("Chinese").performScrollTo().performClick()
        compose.onNodeWithText("Update the Chinese language pack?").assertExists()
    }

    @Test fun downloadedPackIsMarkedAndAsksBeforeDownloadingAgain() {
        put(File(root, PackCatalog.modelsVersion.toString()), "zh")
        Packs.init()
        show()
        compose.onNodeWithText("Downloaded").assertExists()
        compose.onNodeWithText("Chinese").performScrollTo().performClick()
        compose.onNodeWithText("Download the Chinese language pack again?").assertExists()
    }
}
