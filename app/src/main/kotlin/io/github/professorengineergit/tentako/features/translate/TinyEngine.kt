package io.github.professorengineergit.tentako.features.translate

import io.github.professorengineergit.tentako.data.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Kotlin wrapper around libtentako_translate_jni.so.
 *
 * Threading model:
 *   - The core (SharedCore) is loaded once and kept for the process lifetime.
 *   - Translators are created on demand and cached by src+tgt key (LRU-ish, max 4 pairs).
 *   - translate() runs entirely on Dispatchers.IO; the caller suspends until it finishes.
 *
 * Memory contract:
 *   - Every nativeXxxLoad returns a Long handle (raw pointer); the matching release must be called.
 *   - nativeTranslate returns a Java String built inside the native layer; no extra free needed.
 */
object TinyEngine {
    private const val LIB = "tentako_translate_jni"

    val available: Boolean by lazy {
        runCatching { System.loadLibrary(LIB); true }.getOrElse { false }
    }

    private var coreHandle: Long = 0L
    private val cache = LinkedHashMap<String, Long>(8, 0.75f, true)
    private val MAX_CACHED = 4

    private fun packsDir(): File = File(AppGraph.context.filesDir, "tinytranslate")

    private fun path(name: String): String = File(packsDir(), "$name.ttpack").absolutePath

    private fun loadCore(): Long {
        if (coreHandle != 0L) return coreHandle
        val h = nativeCoreLoad(File(packsDir(), "core.ttpack").absolutePath)
        if (h != 0L) coreHandle = h
        return h
    }

    private fun key(src: String, tgt: String) = "$src>$tgt"

    private fun loadTranslator(src: String, tgt: String): Long {
        val k = key(src, tgt)
        cache[k]?.let { return it }
        val core = loadCore().takeIf { it != 0L } ?: return 0L
        val h = nativeTranslatorLoad(core, path(src), path("${src}_in"), path(tgt), path("${tgt}_out"), 4)
        if (h == 0L) return 0L
        if (cache.size >= MAX_CACHED) {
            val oldest = cache.keys.first()
            nativeTranslatorRelease(cache.remove(oldest)!!)
        }
        cache[k] = h
        return h
    }

    /**
     * Translate [text] from [src] to [tgt].
     * [isHtml]: preserve inline HTML tags (the subset tinytranslate supports).
     *
     * Throws [TranslationFailed] when the library is not available or packs are missing.
     */
    suspend fun translate(text: String, src: String, tgt: String, isHtml: Boolean = false): String {
        if (!available) throw TranslationFailed(TranslationFailed.Reason.UNREACHABLE)
        return withContext(Dispatchers.IO) {
            synchronized(TinyEngine) {
                val tr = loadTranslator(src, tgt)
                if (tr == 0L) throw TranslationFailed(TranslationFailed.Reason.NOT_LOADED, tgt)
                val result = nativeTranslate(tr, text, if (isHtml) 1 else 0) ?: ""
                if (result.isBlank() && text.isNotBlank()) throw TranslationFailed(TranslationFailed.Reason.FAILED)
                result
            }
        }
    }

    // --- JNI declarations ----------------------------------------------------

    @JvmStatic private external fun nativeCoreLoad(path: String): Long
    @JvmStatic private external fun nativeCoreRelease(handle: Long)
    @JvmStatic private external fun nativeTranslatorLoad(
        core: Long, srcEmb: String, srcIn: String, tgtEmb: String, tgtOut: String, threads: Int,
    ): Long
    @JvmStatic private external fun nativeTranslatorRelease(handle: Long)
    @JvmStatic private external fun nativeTranslate(handle: Long, text: String, isHtml: Int): String?
    @JvmStatic private external fun nativeStringRelease(ptr: Long)
}
