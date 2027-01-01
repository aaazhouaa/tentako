package io.github.professorengineergit.tentako.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.features.translate.Pack
import io.github.professorengineergit.tentako.features.translate.PackCatalog
import io.github.professorengineergit.tentako.features.translate.Packs
import java.util.Locale

/** Languages of the built-in engine: download them one by one or all at once. */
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
    var askAll by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<PackAsk?>(null) }
    // the settings screen around this page already scrolls; a second scroll here would fail to measure
    Column(Modifier.fillMaxWidth()) {
        SettingsGroup(title = stringResource(R.string.translate_packs)) {
            row {
                NavRow(
                    stringResource(R.string.translate_packs_all),
                    stringResource(R.string.translate_packs_all_summary, formatBytes(totalBytes(languages))),
                ) { askAll = true }
            }
            if (coreMissing) row {
                InfoRow(stringResource(R.string.translate_packs_core), stringResource(R.string.translate_packs_core_summary))
            }
            languages.forEach { pack ->
                row(pack.code) {
                    val name = Locale.forLanguageTag(pack.code).getDisplayLanguage(here).replaceFirstChar { it.titlecase(here) }
                    val running = progress[pack.code]
                    val downloaded = pack.code in installed
                    val size = formatBytes(pack.embBytes + pack.inBytes + pack.outBytes)
                    val stateText = when {
                        running != null -> stringResource(R.string.translate_packs_downloading, (running.bytes * 100 / running.total.coerceAtLeast(1)).toString())
                        downloaded -> size
                        // still on disk from an older generation, but this build wants new files
                        pack.code in outdated -> stringResource(R.string.translate_packs_update_available)
                        else -> size
                    }
                    NavRow(name, stateText, trailing = {
                        if (downloaded && running == null) {
                            Text(
                                stringResource(R.string.translate_packs_downloaded),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.size(8.dp))
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }) {
                        when {
                            running != null -> Packs.cancelDownload(pack.code)
                            downloaded -> ask = PackAsk(pack, name, PackAsk.Kind.REDOWNLOAD)
                            pack.code in outdated -> ask = PackAsk(pack, name, PackAsk.Kind.UPDATE)
                            else -> ask = PackAsk(pack, name, PackAsk.Kind.DOWNLOAD)
                        }
                    }
                }
            }
        }
        SettingsNote(stringResource(R.string.translate_packs_note))
    }
    if (askAll) AlertDialog(
        onDismissRequest = { askAll = false },
        title = { Text(stringResource(R.string.translate_packs_ask_all_title)) },
        text = { Text(stringResource(R.string.translate_packs_all_summary, formatBytes(totalBytes(languages)))) },
        confirmButton = {
            TextButton(onClick = { askAll = false; Packs.downloadAll() }) { Text(stringResource(R.string.translate_packs_ask_download)) }
        },
        dismissButton = { TextButton(onClick = { askAll = false }) { Text(stringResource(R.string.cancel)) } },
    )
    ask?.let { question ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(stringResource(question.title, question.name)) },
            text = {
                val size = formatBytes(question.pack.embBytes + question.pack.inBytes + question.pack.outBytes)
                Text(stringResource(question.text, size))
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = null
                    Packs.downloadLang(question.pack.code, again = question.kind == PackAsk.Kind.REDOWNLOAD)
                }) { Text(stringResource(question.action)) }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private class PackAsk(val pack: Pack, val name: String, val kind: Kind) {
    enum class Kind { DOWNLOAD, UPDATE, REDOWNLOAD }

    @get:StringRes
    val title: Int
        get() = when (kind) {
            Kind.DOWNLOAD -> R.string.translate_packs_ask_download_title
            Kind.UPDATE -> R.string.translate_packs_ask_update_title
            Kind.REDOWNLOAD -> R.string.translate_packs_ask_redownload_title
        }

    @get:StringRes
    val text: Int
        get() = when (kind) {
            Kind.DOWNLOAD -> R.string.translate_packs_ask_download_text
            Kind.UPDATE -> R.string.translate_packs_ask_update_text
            Kind.REDOWNLOAD -> R.string.translate_packs_ask_redownload_text
        }

    @get:StringRes
    val action: Int
        get() = when (kind) {
            Kind.DOWNLOAD -> R.string.translate_packs_ask_download
            Kind.UPDATE -> R.string.translate_packs_ask_update
            Kind.REDOWNLOAD -> R.string.translate_packs_ask_redownload
        }
}

private fun totalBytes(languages: List<Pack>): Long =
    languages.sumOf { it.embBytes + it.inBytes + it.outBytes }

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.0f MB".format(bytes / 1e6)
    else -> "${bytes / 1_000} kB"
}
