package io.github.professorengineergit.tentako.features.translate

import android.content.Context
import android.text.format.Formatter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.data.AppGraph
import io.github.professorengineergit.tentako.data.AppLanguage
import io.github.professorengineergit.tentako.features.people.markdown.Emoji
import io.github.professorengineergit.tentako.ui.LocalSettings
import io.github.professorengineergit.tentako.ui.Snack
import io.github.professorengineergit.tentako.ui.Snacks
import io.github.professorengineergit.tentako.ui.TentakoIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.saveable.rememberSaveable
import java.util.Locale

/** what is shown translated right now. Kept until the app is closed, so a comment stays translated when it scrolls away */
object Translations {
    /** how much of the opening a language is read from; a page can go on in another one */
    private const val LANGUAGE_SAMPLE = 500

    data class Key(val text: String, val into: String)

    private class Entry(val text: String, val title: Pair<String, String>?)

    /** how far the page the reader is looking at has come */
    data class Progress(val done: Int, val total: Int)

    private val done = object : LinkedHashMap<Key, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>) = size > 600
    }
    private val shown = mutableStateMapOf<Key, String>()
    private val titles = mutableStateMapOf<Key, String>()
    private val working = mutableStateMapOf<Key, Job>()

    /** the page being translated right now, and how far it has come: page text to its blocks */
    private val pages = mutableStateMapOf<String, Progress>()
    private val runs = mutableMapOf<String, Job>()

    /** what the ball shows while the pages go in */
    val progress: Progress? get() {
        val all = pages.values
        if (all.isEmpty()) return null
        return Progress(all.sumOf { it.done }, all.sumOf { it.total })
    }

    /** a comment that scrolls back in must not jump */
    internal val foreign = android.util.LruCache<Key, Boolean>(500)

    /** the floating ball: true while the page is shown translated */
    var bulk by mutableStateOf(false)
        private set
    private var tick by mutableIntStateOf(0)

    /** a tap on the ball is waiting for its page to say whether there is anything to translate */
    private var waiting = false

    /** changes with every tap of the ball, the texts on the page follow it */
    val ballTick: Int get() = tick

    fun of(key: Key): String? = shown[key]
    fun title(key: Key): String? = titles[key]
    fun busy(key: Key): Boolean = key in working

    fun original(key: Key, title: String?) {
        working.remove(key)?.cancel()
        shown -= key
        if (title != null) titles -= Key(title, key.into)
    }

    /** the prompt sent the reader to the translator app: try the page again once they are back */
    private var awaitingReturn = false
    private var translatorOpenedAt = 0L

    fun retryWhenBack() {
        if (!awaitingReturn) return
        awaitingReturn = false
        if (bulk) tick++
    }

    /** the reader asked for the missing pack in the message: translate the page again once it is on disk */
    private fun downloadPack(code: String) {
        PackWatch.start(code)
        Packs.downloadLang(
            code,
            onProgress = { done, total -> PackWatch.progress(code, done, total) },
            onDone = { ok ->
                PackWatch.stop()
                if (ok) AppGraph.scope.launch(Dispatchers.Main) { if (bulk) tick++ }
            },
        )
    }

    /** brings the translator app up when its service could not be woken; the page translates again once the reader is back */
    private fun startTranslator(): Boolean {
        if (awaitingReturn) return true
        val now = android.os.SystemClock.elapsedRealtime()
        // one try at a time: coming back and failing again must not bounce between the two apps
        if (now - translatorOpenedAt < 15_000L) return false
        if (!Translators.openOffline(AppGraph.context)) return false
        translatorOpenedAt = now
        awaitingReturn = true
        return true
    }

    /** another tap of the ball puts the originals back everywhere, also on pages that are not open right now */
    fun toggleBulk() {
        if (bulk) {
            stopBulk()
        } else {
            bulk = true
            tick++
            waiting = true
        }
    }

    /** stops translating and puts the originals back, also after a declined download */
    internal fun stopBulk() {
        if (!bulk) return
        bulk = false
        waiting = false
        working.values.forEach { it.cancel() }
        working.clear()
        runs.values.forEach { it.cancel() }
        runs.clear()
        pages.clear()
        shown.clear()
        titles.clear()
        tick++
        PackDownloads.dismiss()
    }

    /** true when the text is in another language than the reader's: only then is there anything to translate */
    suspend fun isForeign(key: Key, text: String, breaks: Boolean): Boolean {
        foreign[key]?.let { return it }
        val words = withContext(Dispatchers.Default) { MarkdownPieces.of(text, breaks).texts }
        // not knowing the language is not the same as it being foreign: the classifier often
        // has no confidence on a short French or Chinese sentence, and guessing "foreign" there
        // only ends in "could not tell which language this is"
        val detected = words.takeIf { it.isNotEmpty() }?.let { languageOf(it) }
        val value = detected != null && detected != key.into
        foreign.put(key, value)
        return value
    }

    private suspend fun languageOf(texts: List<String>): String? =
        Translators.languageOf(leading(texts)) ?: Translators.languageOf(texts.joinToString("\n"))

    /**
     * The opening of a page says what language it is written in. A sample from further in can
     * be a different one (a README's sponsor table, a quoted paragraph) and would flip the answer.
     */
    private fun leading(texts: List<String>): String = buildString {
        for (text in texts) {
            if (length >= LANGUAGE_SAMPLE) break
            append(text, 0, minOf(text.length, LANGUAGE_SAMPLE - length))
            append('\n')
        }
    }

    private fun show(key: Key, entry: Entry) {
        shown[key] = entry.text
        entry.title?.let { (from, to) -> titles[Key(from, key.into)] = to }
    }

    fun translate(key: Key, title: String?, breaks: Boolean) {
        if (key in working) return
        done[key]?.takeIf { title == null || it.title?.first == title }?.let { return show(key, it) }
        working[key] = AppGraph.scope.launch(Dispatchers.Main) {
            try {
                val entry = withContext(Dispatchers.Default) { work(key, title, breaks) }
                done[key] = entry
                show(key, entry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TranslationFailed) {
                if (e.reason == TranslationFailed.Reason.UNREACHABLE && startTranslator()) return@launch
                Snacks.show(message(e))
            } catch (_: PackDownloads.Declined) {
                // no download, so the ball already went back to the originals
            } catch (_: Exception) {
                Snacks.show(Snack(R.string.translate_failed))
            } finally {
                if (working[key] === coroutineContext[Job]) working -= key
            }
        }
    }

    /**
     * Translates the blocks of a page one after another, so each one shows as soon as it is there
     * instead of the page waiting for its last paragraph. Language and translator are asked once
     * for the whole page.
     */
    fun prefetch(page: String, blocks: List<String>, title: String?, breaks: Boolean, into: String, tapped: Boolean) {
        if (!bulk || blocks.isEmpty() || runs[page]?.isActive == true) return
        val texts = (listOfNotNull(title) + blocks).filter { it.any(Char::isLetter) }.distinct()
        if (texts.isEmpty()) return
        val keys = texts.map { Key(it, into) }
        runs[page] = AppGraph.scope.launch(Dispatchers.Main) {
            try {
                // what was translated before is there at once
                keys.forEach { key -> done[key]?.let { show(key, it) } }
                val todo = keys.filter { it !in shown && done[it] == null && it !in working }
                pages[page] = Progress(keys.size - todo.size, keys.size)
                if (todo.isEmpty()) return@launch
                val from = withContext(Dispatchers.Default) { languageOf(todo.flatMap { MarkdownPieces.of(it.text, breaks).texts }) }
                if (from == null) {
                    Snacks.show(Snack(R.string.translate_no_language))
                    return@launch
                }
                if (from == into) {
                    // a page that comes in the reader's language on its own needs no telling, only the page the ball was tapped on does
                    if (tapped && waiting) {
                        waiting = false
                        Snacks.show(Snack(R.string.translate_same))
                    }
                    return@launch
                }
                val active = withContext(Dispatchers.Default) {
                    Translators.installed(AppGraph.context).let { Translators.choose(it, AppGraph.settings.value.translateWith) }
                }
                // another app is bound for every block: the page stays on the old road
                if (active?.isBuiltIn != true) return@launch
                var counted = keys.size - todo.size
                var skipped = 0
                for (key in todo) {
                    if (!bulk) return@launch
                    try {
                        val entry = withContext(Dispatchers.Default) { work(key, null, breaks, from, active) }
                        done[key] = entry
                        show(key, entry)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: PackDownloads.Declined) {
                        // no download, so the ball already went back to the originals
                        return@launch
                    } catch (e: TranslationFailed) {
                        when (e.reason) {
                            TranslationFailed.Reason.NOT_LOADED, TranslationFailed.Reason.FORMAT -> {
                                Snacks.show(message(e))
                                return@launch
                            }
                            // the block stays as it is, the rest of the page goes on
                            else -> {
                                skipped++
                                android.util.Log.w("Translate", "block of ${key.text.length} chars failed: ${e.reason}", e)
                            }
                        }
                    } catch (e: Exception) {
                        skipped++
                        android.util.Log.w("Translate", "block of ${key.text.length} chars failed", e)
                    }
                    pages[page] = Progress(++counted, keys.size)
                }
                if (skipped > 0) Snacks.show(Snack(R.string.translate_skipped, listOf(skipped)))
            } finally {
                pages -= page
                runs -= page
            }
        }
    }

    private suspend fun work(key: Key, title: String?, breaks: Boolean, language: String? = null, translator: Translator? = null): Entry {
        val pieces = MarkdownPieces.of(key.text, breaks)
        val head = title?.let { MarkdownPieces.of(it, breaks = true) }
        val texts = head?.texts.orEmpty() + pieces.texts
        val from = language ?: languageOf(pieces.texts)
        if (from == key.into) throw TranslationFailed(TranslationFailed.Reason.SAME)
        val active = translator ?: Translators.installed(AppGraph.context).let { Translators.choose(it, AppGraph.settings.value.translateWith) }
        val answers = Translators.translate(texts, from, key.into, active)
        val cut = head?.texts?.size ?: 0

        suspend fun built(of: MarkdownPieces, translated: List<String>): String {
            val broken = of.broken(translated)
            if (broken.isEmpty()) return of.build(translated)
            val again = Translators.translate(broken.values.flatten(), from, key.into, active).iterator()
            return of.build(translated, broken.mapValues { (_, bits) -> bits.map { again.next() } })
        }
        val text = built(pieces, answers.drop(cut))
        return Entry(HeadingLinks.repair(key.text, text), if (head != null) title to built(head, answers.take(cut)) else null)
    }

    internal fun message(e: TranslationFailed): Snack = when (e.reason) {
        TranslationFailed.Reason.NO_LANGUAGE -> Snack(R.string.translate_no_language)
        TranslationFailed.Reason.SAME -> Snack(R.string.translate_same)
        TranslationFailed.Reason.NOT_LOADED -> {
            val tag = AppLanguage.current(AppGraph.context)
            val locale = if (tag.isEmpty()) Locale.getDefault() else Locale.forLanguageTag(tag)
            val active = Translators.installed(AppGraph.context).let { Translators.choose(it, AppGraph.settings.value.translateWith) }
            e.language?.let { code ->
                val name = listOf(Translators.languageName(code, locale))
                when {
                    // another app translates: a missing language is downloaded in that app's own list
                    active?.isBuiltIn != true ->
                        Snack(R.string.translate_not_loaded, name, action = R.string.translate_download) { Translators.openLanguageManager(AppGraph.context) }
                    // built-in engine: offer to download the missing language pack
                    PackCatalog.contains(code) ->
                        Snack(R.string.translate_not_loaded_builtin, name, action = R.string.translate_download) { downloadPack(code) }
                    // the catalog has no pack for this language: a download button would do nothing
                    else -> Snack(R.string.translate_language_unsupported, name)
                }
            } ?: Snack(R.string.translate_failed)
        }
        TranslationFailed.Reason.FORMAT -> Snack(R.string.translate_format_outdated)
        TranslationFailed.Reason.UNREACHABLE -> Snack(R.string.translate_unreachable, action = R.string.translate_open) {
            awaitingReturn = true
            Translators.openOffline(AppGraph.context)
        }
        TranslationFailed.Reason.FAILED -> e.why?.let { Snack(R.string.translate_failed_why, listOf(it)) } ?: Snack(R.string.translate_failed)
    }
}

@Composable
fun translationKey(text: String): Translations.Key =
    Translations.Key(text, Translators.target(LocalSettings.current.translateInto, LocalConfiguration.current.locales[0]))

/** a title that is translated together with the text below it, or on its own by the ball */
@Composable
fun translatedTitle(title: String): String {
    if (!LocalSettings.current.translate) return title
    val key = translationKey(title)
    return Translations.title(key) ?: Translations.of(key) ?: title
}

/** a text the floating ball translates; a [title] is translated together with it */
@Composable
fun TranslateOnBall(text: String, title: String? = null, breaks: Boolean = true) {
    if (!LocalSettings.current.translate) return
    val key = translationKey(text)
    val ball = Translations.ballTick
    LaunchedEffect(ball, key) {
        if (ball == 0 || !Translations.isForeign(key, text, breaks)) return@LaunchedEffect
        if (Translations.bulk) {
            if (Translations.of(key) == null && Translations.title(key) == null && !Translations.busy(key)) Translations.translate(key, title, breaks)
        } else if (Translations.of(key) != null || Translations.busy(key)) {
            Translations.original(key, title)
        }
    }
}

/** a plain text the floating ball translates in place, in the style of the place it stands in */
@Composable
fun TranslatedText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
) {
    val on = LocalSettings.current.translate
    val key = translationKey(text)
    // a description translated together with the README arrives as its title
    val shown = if (on) Translations.title(key) ?: Translations.of(key) else null
    if (on) TranslateOnBall(text)
    Text(Emoji.replace(shown ?: text), modifier, color = color, style = style, maxLines = maxLines, overflow = overflow)
}

/**
 * The ball in the lower left corner: one tap translates the texts on the page, another shows the originals again.
 * [room] stays free below it and [side] at its left, so the bars a page hides still give it the same place.
 */
@Composable
fun TranslateBall(room: Dp = 0.dp, side: Dp = 0.dp) {
    val settings = LocalSettings.current
    if (!settings.translate) return
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { Translations.retryWhenBack() }
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val on = Translations.bulk
    val progress = Translations.progress
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(start = 12.dp + side, bottom = 12.dp + room), contentAlignment = Alignment.BottomStart) {
        Column(horizontalAlignment = Alignment.Start) {
            if (progress != null) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurfaceVariant, shadowElevation = 2.dp) {
                    Text(
                        stringResource(R.string.translate_progress, progress.done, progress.total),
                        Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
            Surface(
                onClick = {
                    if (on) return@Surface Translations.toggleBulk()
                    val apps = Translators.installed(context, refresh = true)
                    if (apps.any { it.inPlace }) Translations.toggleBulk()
                    else if (apps.isEmpty()) Snacks.show(Snack(R.string.translate_no_app, action = R.string.translate_get) { links.openUri(Translators.OFFLINE_PAGE) })
                    else Snacks.show(Snack(R.string.translate_ball_offline, action = R.string.translate_get) { links.openUri(Translators.OFFLINE_PAGE) })
                },
                shape = CircleShape,
                color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                shadowElevation = 4.dp,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(TentakoIcons.Translate, stringResource(if (on) R.string.translate_original else R.string.translate_action), Modifier.size(22.dp))
                }
            }
        }
    }
    val download by PackDownloads.ask.collectAsStateWithLifecycle()
    PackDownloadPrompt(download)
    PackWatchPrompt()
    if (download == null) PacksUpdatePrompt()
}

/** the language pack the reader asked for in the message: how far it has come, until it is on disk */
@Composable
private fun PackWatchPrompt() {
    val watch = PackWatch.watch.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.translate_downloading_title)) },
        text = {
            Column {
                Text(Translators.languageName(watch.code, locale), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                if (watch.total > 0) {
                    val fraction = (watch.done.toFloat() / watch.total).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(
                            R.string.translate_downloading_text,
                            Formatter.formatShortFileSize(context, watch.done),
                            Formatter.formatShortFileSize(context, watch.total),
                            (fraction * 100).toInt().toString(),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {},
    )
}

/**
 * Before the built-in engine downloads anything: what it needs, and how far it has come.
 * The question stays until the last file is on disk (or the download failed).
 */
@Composable
private fun PackDownloadPrompt(ask: PackDownloads.Ask?) {
    val current = ask ?: return
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = { if (!current.downloading) PackDownloads.decline() },
        title = { Text(stringResource(if (current.downloading) R.string.translate_downloading_title else R.string.translate_ask_download_title)) },
        text = {
            Column {
                Text(stringResource(R.string.translate_download_needed), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                current.files.forEach { need ->
                    Text(packFileLine(need, locale, context), style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.translate_download_total, Formatter.formatShortFileSize(context, current.total)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                if (current.downloading) {
                    val fraction = if (current.total > 0) (current.done.toFloat() / current.total).coerceIn(0f, 1f) else 0f
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(
                            R.string.translate_downloading_text,
                            Formatter.formatShortFileSize(context, current.done),
                            Formatter.formatShortFileSize(context, current.total),
                            (fraction * 100).toInt().toString(),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text(
                        stringResource(R.string.translate_download_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (!current.downloading) {
                TextButton(onClick = { PackDownloads.approve() }) { Text(stringResource(R.string.translate_packs_ask_download)) }
            }
        },
        dismissButton = {
            if (!current.downloading) {
                TextButton(onClick = { PackDownloads.decline() }) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** one file of the download, named by the part of the model it is and its language */
@Composable
private fun packFileLine(need: PackNeed, locale: Locale, context: Context): String {
    val name = when (need.role) {
        PackNeed.Role.CORE -> stringResource(R.string.translate_pack_core)
        PackNeed.Role.SOURCE_EMB -> stringResource(R.string.translate_pack_source_emb, Translators.languageName(need.code.orEmpty(), locale))
        PackNeed.Role.SOURCE_ENCODER -> stringResource(R.string.translate_pack_source_encoder, Translators.languageName(need.code.orEmpty(), locale))
        PackNeed.Role.TARGET_EMB -> stringResource(R.string.translate_pack_target_emb, Translators.languageName(need.code.orEmpty(), locale))
        PackNeed.Role.TARGET_DECODER -> stringResource(R.string.translate_pack_target_decoder, Translators.languageName(need.code.orEmpty(), locale))
    }
    return stringResource(R.string.translate_pack_file, name, Formatter.formatShortFileSize(context, need.file.bytes))
}

/**
 * Asks once per catalog generation: fetch the language files this build expects, or keep
 * the ones on the phone. "Not now" is remembered, the packs page still offers the update.
 */
@Composable
private fun PacksUpdatePrompt() {
    val pending by Packs.updatePending.collectAsStateWithLifecycle()
    var handled by rememberSaveable { mutableStateOf(false) }
    if (!pending || handled) return
    AlertDialog(
        onDismissRequest = { handled = true; Packs.ignoreUpdate() },
        title = { Text(stringResource(R.string.packs_update_title)) },
        text = { Text(stringResource(R.string.packs_update_text)) },
        confirmButton = {
            TextButton(onClick = { handled = true; Packs.updateFromPrevious() }) { Text(stringResource(R.string.packs_update_now)) }
        },
        dismissButton = {
            TextButton(onClick = { handled = true; Packs.ignoreUpdate() }) { Text(stringResource(R.string.packs_update_ignore)) }
        },
    )
}

/** which app translates, asked once */
@Composable
private fun TranslatorDialog(onDismiss: () -> Unit, onChoose: (Translator) -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val apps = remember { Translators.installed(context, refresh = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_translate_with)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (apps.isEmpty()) R.string.translate_no_app else R.string.translate_choose_text))
                Spacer(Modifier.height(8.dp))
                apps.forEach { app ->
                    Text(app.label, Modifier.fillMaxWidth().clip(CircleShape).clickable { onChoose(app) }.padding(vertical = 14.dp, horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDismiss(); links.openUri(Translators.OFFLINE_PAGE) }) { Text(stringResource(R.string.translate_get)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
