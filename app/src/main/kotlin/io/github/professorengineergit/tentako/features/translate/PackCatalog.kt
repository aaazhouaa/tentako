package io.github.professorengineergit.tentako.features.translate

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One downloadable model file: name as served, and its compressed size.
 *
 * [bytes] must be the length the server really serves, not an estimate: a finished
 * download whose length differs is thrown away as a bad mirror response, every source
 * is tried the same way, and the reader ends up with a download that never succeeds.
 */
@Serializable
data class PackFile(val file: String, val bytes: Long)

/** The three private parts of one language plus the shared embeddings pack. */
@Serializable
data class LanguageEntry(
    val code: String,
    /** <lang>.ttpack.gz: vocabulary and embeddings, used by both encoder and decoder */
    val emb: PackFile,
    /** <lang>_in.ttpack.gz: source encoder layers */
    val encoder: PackFile,
    /** <lang>_out.ttpack.gz: target decoder layers */
    val decoder: PackFile,
)

/**
 * Everything about the models that upstream may change: file names, sizes, where they
 * are served from, and the container format version.
 */
@Serializable
data class Manifest(
    val version: Int,
    /** magic at the start of every unpacked pack, e.g. TTPACK03 */
    val packFormat: String,
    /**
     * Generation of the model files. Bump it whenever the files behind [baseUrl] change,
     * so installed packs are dropped and downloaded again instead of being kept forever.
     */
    val modelsVersion: Int = 1,
    val baseUrl: String,
    /**
     * Fallbacks for networks that cannot reach [baseUrl]. Each entry contains {url}, which
     * becomes the full file address, so a mirror can simply prepend itself.
     */
    val mirrors: List<String> = emptyList(),
    val core: PackFile,
    val languages: List<LanguageEntry>,
)

/** Compressed sizes of one language, what the language list shows. */
data class Pack(val code: String, val embBytes: Long, val inBytes: Long, val outBytes: Long)

/**
 * Language packs, read from assets/tinytranslate/packs.json.
 *
 * Keeping the catalog in a JSON asset means a new model release only needs a new
 * packs.json: no Kotlin or Rust change, as long as [packFormat] still matches what
 * the native library understands.
 */
internal object PackCatalog {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var manifest: Manifest? = null

    /** false when the asset is missing or unreadable, which disables the built-in engine */
    val ready: Boolean get() = manifest != null

    /** container magic the native library expects; packs of another format would not load */
    val packFormat: String get() = manifest?.packFormat.orEmpty()

    /** which generation of model files the catalog describes */
    val modelsVersion: Int get() = manifest?.modelsVersion ?: 1

    val baseUrl: String get() = manifest?.baseUrl.orEmpty()

    val mirrors: List<String> get() = manifest?.mirrors.orEmpty()

    val core: PackFile? get() = manifest?.core

    val coreBytes: Long get() = manifest?.core?.bytes ?: 0L
    val coreFile: String get() = manifest?.core?.file ?: "core.ttpack.gz"

    val all: List<Pack>
        get() = manifest?.languages.orEmpty().map { Pack(it.code, it.emb.bytes, it.encoder.bytes, it.decoder.bytes) }

    fun load(context: Context) {
        if (manifest != null) return
        manifest = runCatching {
            context.assets.open("tinytranslate/packs.json").use { stream ->
                json.decodeFromString<Manifest>(stream.readBytes().decodeToString())
            }
        }.getOrNull()
    }

    fun entry(code: String): LanguageEntry? = manifest?.languages?.firstOrNull { it.code == code }

    /** the name a pack has once it is unpacked on disk ("x.ttpack.gz" -> "x.ttpack") */
    fun installedName(file: String): String = file.removeSuffix(".gz")

    fun find(code: String): Pack? = all.firstOrNull { it.code == code }

    fun contains(code: String): Boolean = entry(code) != null

    /**
     * Compressed bytes needed for [src] -> [tgt] when [already] languages are installed
     * (core counted once, a language's emb pack only once).
     */
    fun downloadBytes(src: String, tgt: String, already: Set<String>): Long {
        val s = entry(src) ?: return 0L
        val t = entry(tgt) ?: return 0L
        var total = 0L
        if ("core" !in already) total += coreBytes
        if (src !in already) total += s.emb.bytes
        total += s.encoder.bytes
        if (tgt !in already) total += t.emb.bytes
        total += t.decoder.bytes
        return total
    }
}
