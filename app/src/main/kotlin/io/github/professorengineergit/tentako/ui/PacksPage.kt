package io.github.professorengineergit.tentako.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.features.translate.Languages
import io.github.professorengineergit.tentako.features.translate.Packs
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Language packs page for the built-in translation engine.
 * Lists all languages with installed/download/remove and a download-all row.
 */
@Composable
internal fun PacksPage() {
    val installed by Packs.installed.collectAsStateWithLifecycle()
    val progress by Packs.progress.collectAsStateWithLifecycle()
    val here = LocalConfiguration.current.locales[0]
    val languages = remember(here) {
        Languages.all.sortedBy { Locale.forLanguageTag(it.code).getDisplayLanguage(here).lowercase(here) }
    }
    val coreMissing = Packs.coreInstalled().not()
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)
    ) {
        SettingsGroup(title = stringResource(R.string.translate_packs)) {
            row {
                NavRow(
                    stringResource(R.string.translate_packs_all),
                    stringResource(R.string.translate_packs_all_summary, formatBytes(totalBytes(languages))),
                ) { Packs.downloadAll() }
            }
            if (coreMissing) row {
                NavRow(stringResource(R.string.translate_packs_core), stringResource(R.string.translate_packs_core_summary)) { Packs.downloadLang("en") }
            }
            languages.forEach { pack ->
                row(pack.code) {
                    val name = Locale.forLanguageTag(pack.code).getDisplayLanguage(here).replaceFirstChar { it.titlecase(here) }
                    val p = progress[pack.code]
                    val stateText = when {
                        installed.contains(pack.code) -> stringResource(R.string.translate_packs_installed)
                        p != null -> stringResource(R.string.translate_packs_downloading, (p.bytes * 100 / p.total.coerceAtLeast(1)).toString())
                        else -> formatBytes(pack.embBytes + pack.inBytes + pack.outBytes)
                    }
                    NavRow(name, stateText) {
                        when {
                            installed.contains(pack.code) -> Packs.removeLang(pack.code)
                            p != null -> Packs.cancelDownload(pack.code)
                            else -> Packs.downloadLang(pack.code)
                        }
                    }
                }
            }
        }
        SettingsNote(stringResource(R.string.translate_packs_note))
    }
}

private fun totalBytes(languages: List<io.github.professorengineergit.tentako.features.translate.Pack>): Long =
    languages.sumOf { it.embBytes + it.inBytes + it.outBytes }

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.0f MB".format(bytes / 1e6)
    else -> "${bytes / 1_000} kB"
}

/** Progress line shown while a pack downloads; unused until rows embed it. */
@Composable
private fun PackProgress(done: Long, total: Long) {
    LinearProgressIndicator(
        progress = { if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    )
}
