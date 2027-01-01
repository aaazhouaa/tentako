package io.github.professorengineergit.tentako.features.translate

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import dev.davidv.translator.ErrorType
import dev.davidv.translator.ITranslationCallback
import dev.davidv.translator.ITranslationService
import dev.davidv.translator.TranslationError
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.data.AppGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale

/** an app on this phone that translates. [inPlace] = it hands the text back, the others open on top */
data class Translator(val packageName: String, val label: String, val activity: ComponentName? = null, val action: String = "") {
    val inPlace get() = packageName == Translators.OFFLINE || packageName == Translators.BUILT_IN
    val isBuiltIn get() = packageName == Translators.BUILT_IN
}

/** [why]: what the translator itself says about it */
class TranslationFailed(val reason: Reason, val language: String? = null, val why: String? = null) : Exception() {
    /** UNREACHABLE: it could not be started, or never answered */
    enum class Reason { NO_LANGUAGE, NOT_LOADED, FORMAT, SAME, UNREACHABLE, FAILED }

    /** another translator may still manage, for reasons that are about this engine only */
    val fallbackAllowed: Boolean get() = reason == Reason.FORMAT || reason == Reason.FAILED || reason == Reason.UNREACHABLE
}

object Translators {
    /** Offline Translator, free software, works on the phone itself */
    const val OFFLINE = "dev.davidv.translator"
    const val OFFLINE_PAGE = "https://github.com/DavidVentura/offline-translator"

    /** Built-in translation engine (tinytranslate), no external app needed */
    const val BUILT_IN = "io.github.tentako.builtin.translate"

    private const val ACTION_TRANSLATE = "android.intent.action.TRANSLATE"

    /** what [installed] saw last: a page with many blocks asks once, not once per block */
    private var cached: Pair<Long, List<Translator>>? = null

    /** Languages the built-in engine knows; Offline Translator knows a subset of these */
    private val builtInLanguages: List<String> get() = PackCatalog.all.map { it.code }

    /** true when the built-in engine can be offered: library loaded and catalog readable */
    private val builtInReady: Boolean get() = TinyEngine.available && PackCatalog.ready

    /** All languages an in-place translator can target */
    val languages: List<String> get() = if (builtInReady) builtInLanguages else offlineLanguages

    /** what Offline Translator can translate into */
    private val offlineLanguages = listOf(
        "bg", "bn", "ca", "cs", "da", "de", "el", "en", "es", "et", "fa", "fi", "fr", "hi", "hr", "hu", "id", "it", "ja", "ko",
        "lt", "lv", "nl", "pl", "pt", "ro", "ru", "sk", "sl", "sr", "sv", "tr", "uk", "vi", "zh",
    )

    /** [chosen] is a setting, empty = the language of the app */
    fun target(chosen: String, app: Locale): String = chosen.ifEmpty { app.language.takeIf { it in languages } ?: "en" }

    fun installed(context: Context, refresh: Boolean = false): List<Translator> {
        val now = android.os.SystemClock.elapsedRealtime()
        // a page asks once per block, the package manager is not asked again for all of them
        if (!refresh) cached?.let { (at, list) -> if (now - at < 30_000L) return list }
        val pm = context.packageManager
        // built-in engine comes first when the native library and its catalog are there
        val builtIn = if (builtInReady) Translator(BUILT_IN, context.getString(R.string.translate_builtin)) else null
        val offline = runCatching { pm.getApplicationInfo(OFFLINE, 0) }.getOrNull()?.takeIf { it.enabled }?.let { Translator(OFFLINE, pm.getApplicationLabel(it).toString()) }
        val others = listOf(ACTION_TRANSLATE, Intent.ACTION_PROCESS_TEXT).flatMap { action ->
            val intent = Intent(action).apply { if (action == Intent.ACTION_PROCESS_TEXT) type = "text/plain" }
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo }.filter { it.exported && it.packageName != OFFLINE && it.packageName != context.packageName }
                // anything may offer itself for marked text, search or notes for example
                .filter { action == ACTION_TRANSLATE || translates(it.packageName) }
                .map { Translator(it.packageName, it.applicationInfo.loadLabel(pm).toString(), ComponentName(it.packageName, it.name), action) }
        }
        val all = listOfNotNull(builtIn, offline) + others.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
        cached = now to all
        return all
    }

    internal fun translates(packageName: String) = listOf("translat", "deepl", "traduct", "uebersetz").any { it in packageName.lowercase() }

    /** null = ask. Only the one that works on the phone itself is taken without asking, the others may send the text away */
    fun choose(installed: List<Translator>, setting: String): Translator? = installed.firstOrNull { it.packageName == setting } ?: installed.firstOrNull { it.inPlace }

    /** true when the translator app could be opened */
    fun openOffline(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(OFFLINE) ?: return false
        return runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** Offline Translator's list of languages, where a missing one can be downloaded */
    fun openLanguageManager(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(OFFLINE) ?: return
        // without CLEAR_TOP | SINGLE_TOP an existing task is only brought to the front, and the extra never reaches onNewIntent
        intent.putExtra("dev.davidv.translator.OPEN_LANGUAGE_MANAGER", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { context.startActivity(intent) }
    }

    /** the name the reader knows a language by */
    fun languageName(code: String, locale: Locale): String {
        val tag = code.takeIf { it in builtInLanguages || it in offlineLanguages } ?: codeOf(code) ?: code
        return Locale.forLanguageTag(tag).getDisplayLanguage(locale).ifEmpty { code }.replaceFirstChar { it.titlecase(locale) }
    }

    /** Offline Translator names a language by its display name ("Japanese"), not by its code */
    private fun codeOf(name: String): String? {
        val wanted = name.trim()
        if (wanted.isEmpty()) return null
        return languages.firstOrNull { code ->
            val tag = Locale.forLanguageTag(code)
            tag.getDisplayLanguage(Locale.ENGLISH).equals(wanted, ignoreCase = true) ||
                tag.getDisplayLanguage(Locale.getDefault()).equals(wanted, ignoreCase = true)
        }
    }

    /** false when the app is gone */
    fun open(context: Context, translator: Translator, text: String): Boolean = try {
        // an intent has room for about 500 KB
        val sent = text.take(100_000)
        context.startActivity(
            Intent(translator.action).setComponent(translator.activity).setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, sent).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true).putExtra(Intent.EXTRA_TEXT, sent),
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    /** two letters, null when the phone isn't sure */
    suspend fun languageOf(text: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || text.count(Char::isLetter) < 12) return null
        return withContext(Dispatchers.Default) {
            runCatching {
                val found = AppGraph.context.getSystemService(TextClassificationManager::class.java).textClassifier.detectLanguage(TextLanguage.Request.Builder(text.take(2_000)).build())
                if (found.localeHypothesisCount == 0) null else found.getLocale(0).let { l -> l.language.takeIf { found.getConfidenceScore(l) >= 0.6f } }
            }.getOrNull()
        }
    }

    /** one text per entry, in the same order */
    suspend fun translate(texts: List<String>, from: String?, to: String, translator: Translator? = null): List<String> {
        if (texts.isEmpty()) return texts
        val active = translator ?: installed(AppGraph.context).let { choose(it, AppGraph.settings.value.translateWith) }
        if (active?.isBuiltIn != true) return translateInApp(texts, from, to)
        try {
            return translateBuiltIn(texts, from, to)
        } catch (e: TranslationFailed) {
            // the built-in engine cannot do it here (missing library, unreadable or outdated pack):
            // another translator that works on the phone may still manage
            if (!e.fallbackAllowed) throw e
            val fallback = try {
                translateInApp(texts, from, to)
            } catch (_: TranslationFailed) {
                null
            }
            return fallback ?: throw e
        }
    }

    /** the app on this phone, asked over its service */
    private suspend fun translateInApp(texts: List<String>, from: String?, to: String): List<String> = try {
        connected { service ->
            chunks(texts).flatMap { chunk ->
                val lines = service.ask(chunk.joinToString("\n"), from, to).split('\n')
                // a translator that joins or splits lines gets them one at a time
                if (lines.size == chunk.size) lines else chunk.map { service.ask(it, from, to).replace('\n', ' ') }
            }
        }
    } catch (e: TranslationFailed) {
        // the missing language is the source we detected, the service only knows its display name
        if (e.reason == TranslationFailed.Reason.NOT_LOADED) {
            val code = from ?: e.language?.let(::codeOf)
            if (code != null && code != e.language) throw TranslationFailed(e.reason, code, e.why)
        }
        throw e
    }

    private suspend fun translateBuiltIn(texts: List<String>, from: String?, to: String): List<String> {
        val src = from ?: languageOf(texts.joinToString("\n")) ?: throw TranslationFailed(TranslationFailed.Reason.NO_LANGUAGE)
        if (src == to) throw TranslationFailed(TranslationFailed.Reason.SAME)
        if (!PackCatalog.contains(src)) throw TranslationFailed(TranslationFailed.Reason.NOT_LOADED, src)
        if (!PackCatalog.contains(to)) throw TranslationFailed(TranslationFailed.Reason.NOT_LOADED, to)
        // the built-in engine keeps its models on disk: ask once before downloading them
        PackDownloads.ready(src, to)
        // a line the engine cannot do stays as it is: one bad line must not send the whole block back to the original
        var failed: TranslationFailed? = null
        var done = 0
        var logged = 0
        val answers = texts.map { text ->
            var answer: String? = null
            var error: TranslationFailed? = null
            // one more try: a line that came back empty is often the engine catching its breath, not the sentence
            for (attempt in 0..1) {
                try {
                    answer = TinyEngine.translate(text, src, to)
                    break
                } catch (e: TranslationFailed) {
                    if (e.reason != TranslationFailed.Reason.FAILED && e.reason != TranslationFailed.Reason.UNREACHABLE) throw e
                    error = e
                }
            }
            if (answer != null) {
                done++
                answer
            } else {
                failed = error
                if (logged++ < 5) android.util.Log.w("Translate", "line of ${text.length} chars failed: ${error?.reason}: ${text.take(80)}", error)
                text
            }
        }
        // every line failed: the engine itself is the problem, not one sentence
        if (done == 0) throw failed ?: TranslationFailed(TranslationFailed.Reason.FAILED)
        return answers
    }

    internal fun chunks(texts: List<String>, room: Int = 3_000): List<List<String>> {
        val out = mutableListOf<MutableList<String>>()
        var used = 0
        texts.forEach {
            if (out.isEmpty() || used + it.length > room) { out += mutableListOf<String>(); used = 0 }
            out.last() += it
            used += it.length + 1
        }
        return out
    }

    private class Service(val remote: ITranslationService, val gone: CompletableDeferred<String>) {
        suspend fun ask(text: String, from: String?, to: String): String {
            val answer = CompletableDeferred<String>()
            gone.invokeOnCompletion { answer.completeExceptionally(TranslationFailed(TranslationFailed.Reason.UNREACHABLE)) }
            remote.translate(text, from, to, object : ITranslationCallback.Stub() {
                override fun onTranslationResult(translatedText: String?) { answer.complete(translatedText.orEmpty()) }
                override fun onTranslationError(error: TranslationError?) {
                    answer.completeExceptionally(
                        TranslationFailed(
                            when (error?.type) {
                                ErrorType.COULD_NOT_DETECT_LANGUAGE -> TranslationFailed.Reason.NO_LANGUAGE
                                ErrorType.DETECTED_BUT_UNAVAILABLE -> TranslationFailed.Reason.NOT_LOADED
                                else -> TranslationFailed.Reason.FAILED
                            },
                            error?.language, error?.message?.trim()?.ifEmpty { null },
                        ),
                    )
                }
            })
            return try {
                withTimeout(60_000) { answer.await() }
            } catch (e: TimeoutCancellationException) {
                throw TranslationFailed(TranslationFailed.Reason.FAILED)
            }
        }
    }

    private suspend fun <T> connected(block: suspend (Service) -> T): T {
        val context = AppGraph.context
        val binder = CompletableDeferred<IBinder>()
        val gone = CompletableDeferred<String>()
        val failed = TranslationFailed(TranslationFailed.Reason.UNREACHABLE)
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) { binder.complete(service) }
            override fun onServiceDisconnected(name: ComponentName) { gone.complete("") }
            override fun onBindingDied(name: ComponentName) { gone.complete(""); binder.completeExceptionally(failed) }
            override fun onNullBinding(name: ComponentName) { binder.completeExceptionally(failed) }
        }
        try {
            val explicit = Intent("$OFFLINE.ITranslationService").setComponent(ComponentName(OFFLINE, "$OFFLINE.AidlTranslationService"))
            val implicit = Intent("$OFFLINE.ITranslationService").setPackage(OFFLINE)
            // some ROMs refuse to wake another app just for a binding, an explicit start of its service gets the process up
            runCatching { context.startService(explicit) }
            if (!context.bindService(explicit, connection, Context.BIND_AUTO_CREATE) && !context.bindService(implicit, connection, Context.BIND_AUTO_CREATE)) throw failed
            val remote = try {
                withTimeout(10_000) { binder.await() }
            } catch (e: TimeoutCancellationException) {
                throw failed
            }
            return block(Service(ITranslationService.Stub.asInterface(remote), gone))
        } catch (e: android.os.RemoteException) {
            throw failed
        } catch (e: SecurityException) {
            throw failed
        } finally {
            runCatching { context.unbindService(connection) }
        }
    }
}
