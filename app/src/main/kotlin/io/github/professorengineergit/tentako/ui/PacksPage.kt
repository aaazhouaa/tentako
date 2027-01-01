package io.github.professorengineergit.tentako.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.features.translate.Pack
import io.github.professorengineergit.tentako.features.translate.PackCatalog
import io.github.professorengineergit.tentako.features.translate.Packs
import java.util.Locale

/** Languages of the built-in engine: download them one by one, all at once, or remove them. */
@Composable
internal fun PacksPage() {
    val installed by Packs.installed.collectAsStateWithLifecycle()
    val outdated by Packs.outdated.collectAsStateWithLifecycle()
    val progress by Packs.progress.collectAsStateWithLifecycle()
    val here = LocalConfiguration.current.locales[0]
    val languages = remember(here) {
        PackCatalog.all.sortedBy { Locale.forLanguageTag(it.code).getDisplayLanguage(here).lowercase(here) }
    }
    val coreMissing = "core" !in installed
    // the settings screen around this page already scrolls; a second scroll here would fail to measure
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(title = stringResource(R.string.translate_packs)) {
            row {
                NavRow(
                    stringResource(R.string.translate_packs_all),
                    stringResource(R.string.translate_packs_all_summary, formatBytes(totalBytes(languages))),
                ) { Packs.downloadAll() }
            }
            if (coreMissing) row {
                InfoRow(stringResource(R.string.translate_packs_core), stringResource(R.string.translate_packs_core_summary))
            }
            languages.forEach { pack ->
                row(pack.code) {
                    val name = Locale.forLanguageTag(pack.code).getDisplayLanguage(here).replaceFirstChar { it.titlecase(here) }
                    val running = progress[pack.code]
                    val stateText = when {
                        pack.code in installed -> stringResource(R.string.translate_packs_installed)
                        running != null -> stringResource(R.string.translate_packs_downloading, (running.bytes * 100 / running.total.coerceAtLeast(1)).toString())
                        // still on disk from an older generation, but this build wants new files
                        pack.code in outdated -> stringResource(R.string.translate_packs_update_available)
                        else -> formatBytes(pack.embBytes + pack.inBytes + pack.outBytes)
                    }
                    NavRow(name, stateText) {
                        when {
                            pack.code in installed -> Packs.removeLang(pack.code)
                            running != null -> Packs.cancelDownload(pack.code)
                            else -> Packs.downloadLang(pack.code)
                        }
                    }
                }
            }
        }
        SettingsNote(stringResource(R.string.translate_packs_note))
    }
}

private fun totalBytes(languages: List<Pack>): Long =
    languages.sumOf { it.embBytes + it.inBytes + it.outBytes }

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.0f MB".format(bytes / 1e6)
    else -> "${bytes / 1_000} kB"
}
