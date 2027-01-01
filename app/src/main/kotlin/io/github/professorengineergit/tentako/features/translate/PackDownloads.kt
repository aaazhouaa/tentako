package io.github.professorengineergit.tentako.features.translate

import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.data.AppGraph
import io.github.professorengineergit.tentako.ui.Snack
import io.github.professorengineergit.tentako.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Asks before the built-in engine downloads language packs and keeps the question open
 * while the files arrive. Every text that needs the same pair waits on one question, so
 * a page with many paragraphs asks once.
 */
object PackDownloads {
    data class Ask(
        val src: String,
        val tgt: String,
        val files: List<PackNeed>,
        val total: Long,
        val done: Long = 0,
        val downloading: Boolean = false,
    )

    /** the question was answered with no, or the download failed: leave the page as it is */
    class Declined : Exception()

    private val _ask = MutableStateFlow<Ask?>(null)
    val ask: StateFlow<Ask?> = _ask.asStateFlow()

    private val lock = Any()
    private var waiting: CompletableDeferred<Boolean>? = null

    /** returns when every file of [src] -> [tgt] is on disk; throws [Declined] otherwise */
    suspend fun ready(src: String, tgt: String) {
        while (!Packs.has(src, tgt)) {
            val wait = synchronized(lock) {
                if (waiting == null) {
                    val files = Packs.needs(src, tgt)
                    if (files.isEmpty()) throw Declined()
                    _ask.value = Ask(src, tgt, files, files.sumOf { it.file.bytes })
                    waiting = CompletableDeferred()
                }
                waiting!!
            }
            if (!wait.await()) throw Declined()
        }
    }

    fun approve() {
        val current = synchronized(lock) {
            val ask = _ask.value ?: return
            if (ask.downloading) return
            _ask.value = ask.copy(downloading = true)
            ask
        }
        AppGraph.scope.launch(Dispatchers.IO) {
            var ok = false
            try {
                ok = Packs.ensure(current.src, current.tgt) { done, total ->
                    _ask.update { ask ->
                        if (ask?.src == current.src && ask.tgt == current.tgt) ask.copy(done = done, total = total) else ask
                    }
                }
                if (!ok) Snacks.show(Snack(R.string.translate_failed))
            } catch (e: PackFormatMismatch) {
                Snacks.show(Snack(R.string.translate_format_outdated))
            } catch (e: IOException) {
                Snacks.show(Snack(R.string.translate_download_failed, listOf(e.message ?: "")))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Snacks.show(Snack(R.string.translate_download_failed, listOf(e.message ?: "")))
            } finally {
                val wait = synchronized(lock) {
                    _ask.value = null
                    waiting.also { waiting = null }
                }
                wait?.complete(ok)
                if (!ok) Translations.stopBulk()
            }
        }
    }

    fun decline() {
        val wait = synchronized(lock) {
            val ask = _ask.value ?: return
            if (ask.downloading) return
            _ask.value = null
            waiting.also { waiting = null }
        }
        wait?.complete(false)
        Snacks.show(Snack(R.string.translate_download_cancelled))
        Translations.stopBulk()
    }

    /** the ball was turned off while the question was open: put it away without a message */
    fun dismiss() {
        val wait = synchronized(lock) {
            if (_ask.value?.downloading == true) return
            _ask.value = null
            waiting.also { waiting = null }
        }
        wait?.complete(false)
    }
}

/** A language the reader asked for in a message: how far its download has come, until it is on disk. */
object PackWatch {
    data class Watch(val code: String, val done: Long = 0, val total: Long = 0)

    private val _watch = MutableStateFlow<Watch?>(null)
    val watch: StateFlow<Watch?> = _watch.asStateFlow()

    fun start(code: String) { _watch.value = Watch(code) }

    fun progress(code: String, done: Long, total: Long) {
        _watch.update { current -> current?.takeIf { it.code == code }?.copy(done = done, total = total) }
    }

    fun stop() { _watch.value = null }
}
