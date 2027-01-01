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
 *   - Translators are created on demand and cached by src+tgt key (LRU, max [MAX_CACHED] pairs).
 *   - translate() runs entirely on Dispatchers.IO; the caller suspends until it finishes.
 *
 * Failures are told apart so the UI can react correctly: [TranslationFailed.Reason.NOT_LOADED]
 * when a pack is simply missing (offer a download), [TranslationFailed.Reason.FORMAT] when the
 * pack is there but this build cannot read it (an app update helps, downloading again does not).
 */
object TinyEngine {
    private const val LIB = "tentako_translate_jni"
    private const val THREADS = 4
    private const val MAX_CACHED = 4

    val available: Boolean by lazy {
        runCatching { System.loadLibrary(LIB); true }.getOrElse { false }
    }

    private var coreHandle: Long = 0L
    private val cache = LinkedHashMap<String, Long>(8, 0.75f, true)

    private fun packsDir(): File = File(AppGraph.context.filesDir, "tinytranslate")

    private fun fileOf(name: String): File = File(packsDir(), name)

    /**
     * Translate [text] from [src] to [tgt].
     * [isHtml]: preserve inline HTML tags (the subset tinytranslate supports).
     */
    suspend fun translate(text: String, src: String, tgt: String, isHtml: Boolean = false): String {
        if (!available || !PackCatalog.ready) throw TranslationFailed(TranslationFailed.Reason.UNREACHABLE)
        return withContext(Dispatchers.IO) {
            synchronized(TinyEngine) {
                val translator = translatorFor(src, tgt)
                val result = nativeTranslate(translator, text, if (isHtml) 1 else 0) ?: ""
                if (result.isBlank() && text.isNotBlank()) throw TranslationFailed(TranslationFailed.Reason.FAILED)
                result
            }
        }
    }

    // --- native handle cache --------------------------------------------------

    private fun key(src: String, tgt: String) = "$src>$tgt"

    private fun translatorFor(src: String, tgt: String): Long {
        val key = key(src, tgt)
        cache[key]?.let { return it }
        val srcEntry = PackCatalog.entry(src) ?: throw TranslationFailed(TranslationFailed.Reason.NOT_LOADED, src)
        val tgtEntry = PackCatalog.entry(tgt) ?: throw TranslationFailed(TranslationFailed.Reason.NOT_LOADED, tgt)
        val handle = nativeTranslatorLoad(
            core(),
            requirePack(srcEntry.emb.file, src),
            requirePack(srcEntry.encoder.file, src),
            requirePack(tgtEntry.emb.file, tgt),
            requirePack(tgtEntry.decoder.file, tgt),
            THREADS,
        )
        // the files were readable and in the right format, so this is a real failure
        if (handle == 0L) throw TranslationFailed(TranslationFailed.Reason.FAILED)
        if (cache.size >= MAX_CACHED) {
            val oldest = cache.keys.first()
            cache.remove(oldest)?.let { nativeTranslatorRelease(it) }
        }
        cache[key] = handle
        return handle
    }

    private fun core(): Long {
        if (coreHandle != 0L) return coreHandle
        val path = requirePack(PackCatalog.coreFile, null)
        val handle = nativeCoreLoad(path)
        if (handle == 0L) throw TranslationFailed(TranslationFailed.Reason.FAILED)
        coreHandle = handle
        return handle
    }

    /**
     * Absolute path of an installed pack, after checking it is actually there and
     * carries the container version this library was built for.
     */
    private fun requirePack(servedName: String, language: String?): String {
        val file = fileOf(PackCatalog.installedName(servedName))
        if (!file.isFile) throw TranslationFailed(TranslationFailed.Reason.NOT_LOADED, language)
        val expected = PackCatalog.packFormat
        val header = ByteArray(expected.length)
        val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
        if (expected.isEmpty() || read < header.size || String(header, Charsets.US_ASCII) != expected) {
            throw TranslationFailed(TranslationFailed.Reason.FORMAT)
        }
        return file.absolutePath
    }

    // --- JNI declarations -----------------------------------------------------

    @JvmStatic private external fun nativeCoreLoad(path: String): Long
    @JvmStatic private external fun nativeCoreRelease(handle: Long)
    @JvmStatic private external fun nativeTranslatorLoad(
        core: Long, srcEmb: String, srcIn: String, tgtEmb: String, tgtOut: String, threads: Int,
    ): Long
    @JvmStatic private external fun nativeTranslatorRelease(handle: Long)
    @JvmStatic private external fun nativeTranslate(handle: Long, text: String, isHtml: Int): String?
}
