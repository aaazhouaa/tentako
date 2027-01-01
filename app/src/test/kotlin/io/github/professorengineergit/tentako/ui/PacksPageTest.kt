package io.github.professorengineergit.tentako.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.professorengineergit.tentako.data.Settings
import io.github.professorengineergit.tentako.features.translate.PackCatalog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class PacksPageTest {
    @get:Rule val compose = createComposeRule()

    /** the settings screen scrolls around every page: the page itself must not add another scroll */
    @Test fun scrollsInsideTheSettingsScreenWithoutFallingOver() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        PackCatalog.load(app)
        compose.setContent {
            CompositionLocalProvider(LocalSettings provides Settings()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    PacksPage()
                }
            }
        }
        compose.waitForIdle()
    }
}
