package io.github.professorengineergit.tentako.features.translate

import android.content.Context
import io.github.professorengineergit.tentako.R
import io.github.professorengineergit.tentako.data.AppGraph
import io.github.professorengineergit.tentako.ui.Snack
import io.github.professorengineergit.tentako.ui.Snacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/** A pack was downloaded but its contents are not in the format this build understands. */
class PackFormatMismatch(message: String) : IOException(message)

/** One file a translation pair still needs, and the part of the model it belongs to. */
data class PackNeed(val role: Role, val code: String?, val file: PackFile) {
    enum class Role { CORE, SOURCE_EMB, SOURCE_ENCODER, TARGET_EMB, TARGET_DECODER }
}

/**
 * Manages tinytranslate model packs on disk.
 *
 * Layout under filesDir/tinytranslate/<modelsVersion>/, names come from [PackCatalog]:
 *   core.ttpack          - shared by all pairs, downloaded once
 *   <lang>.ttpack        - embeddings, used by both encoder and decoder
 *   <lang>_in.ttpack     - source encoder layers
 *   <lang>_out.ttpack    - target decoder layers
 *
 * The version folder means a catalog with new model files starts from an empty folder:
 * old packs are dropped instead of being reused forever under the same names.
 * Files are downloaded from [PackCatalog.baseUrl] or a mirror, unpacked and written
 * atomically, then checked against the pack format the native library was built for.
 */
object Packs {
    private fun root(): File = File(AppGraph.context.filesDir, "tinytranslate")

    /** where the model generation in the catalog lives */
    private val dir: File get() = File(root(), PackCatalog.modelsVersion.toString())

    /** the pack file of the current generation, the only place callers should look */
    internal fun file(name: String): File = File(dir, name)

    // dedicated client: no GitHub rate-limit interceptors, longer timeouts for large files.
    // No proxy is pinned: OkHttp follows the system proxy or VPN, so a phone that reaches
    // GitHub through one keeps working; the mirrors are only tried after the official source fails.
    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    // --- progress state -------------------------------------------------------

    data class Progress(val lang: String, val bytes: Long, val total: Long)

    private val _progress = MutableStateFlow<Map<String, Progress>>(emptyMap())
    val progress: StateFlow<Map<String, Progress>> = _progress.asStateFlow()

    private val _installed = MutableStateFlow<Set<String>>(emptySet())
    /** Installed language codes, plus "core" when the shared part is present. */
    val installed: StateFlow<Set<String>> = _installed.asStateFlow()

    private val _outdated = MutableStateFlow<Set<String>>(emptySet())
    /**
     * Languages still lying in an older generation folder. They keep working for
     * translating, but the catalog in this build expects new files for them.
     */
    val outdated: StateFlow<Set<String>> = _outdated.asStateFlow()

    private val _updatePending = MutableStateFlow(false)
    /** true while the reader has neither updated nor ignored the new generation */
    val updatePending: StateFlow<Boolean> = _updatePending.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()

    private val prefs get() = AppGraph.context.getSharedPreferences("tinytranslate", Context.MODE_PRIVATE)

    /** the source that last worked, so the next file does not wait for a blocked host again */
    private var lastSource: String
        get() = prefs.getString("download_source", null).orEmpty()
        set(value) { prefs.edit().putString("download_source", value.ifEmpty { null }).apply() }

    /** the remembered source first, then the official one, then the mirrors from the catalog */
    private fun sources(): List<String> {
        val official = PackCatalog.baseUrl
        val all = listOf(official) + PackCatalog.mirrors
        return (listOfNotNull(lastSource.takeIf { it in all }) + all).distinct()
    }

    private fun urlOf(source: String, fileName: String): String {
        val direct = "${PackCatalog.baseUrl.trimEnd('/')}/$fileName"
        if (source == PackCatalog.baseUrl) return direct
        return source.replace("{url}", direct).let { if (it == source) "$source$direct" else it }
    }

    private fun remember(source: String) {
        lastSource = if (source == PackCatalog.baseUrl) "" else source
    }

    /** the generation the reader said to leave alone; asking again only after another bump */
    private var ignoredVersion: Int
        get() = prefs.getInt("ignored_models_version", 0)
        set(value) { prefs.edit().putInt("ignored_models_version", value).apply() }

    fun init() {
        _installed.value = scanInstalled()
        _outdated.value = languagesIn(previous())
        refreshPending()
    }

    private fun refreshPending() {
        _updatePending.value = _outdated.value.isNotEmpty() && ignoredVersion < PackCatalog.modelsVersion
    }

    /** all three files of [code] are on disk in this generation */
    private fun isComplete(code: String): Boolean =
        File(dir, embName(code)).exists() && File(dir, encoderName(code)).exists() && File(dir, decoderName(code)).exists()

    /**
     * Drop the files of [codes] from the previous generation once this one has them.
     * Languages still only in the old folder are left alone, so nothing is lost;
     * the old folder itself goes away when it runs empty.
     */
    internal fun dropPreviousFilesFor(codes: Collection<String>) {
        val old = previous() ?: return
        var changed = false
        for (code in codes) {
            if (!isComplete(code)) continue
            listOf(embName(code), encoderName(code), decoderName(code)).forEach { name ->
                if (File(old, name).delete()) changed = true
            }
        }
        if (!changed) return
        val remaining = languagesIn(old)
        if (remaining.isEmpty()) {
            // only the shared part or nothing is left: the whole folder can go
            old.deleteRecursively()
            _outdated.value = emptySet()
        } else {
            _outdated.value = remaining
        }
        refreshPending()
    }

    /** leaves the old generation alone until the next modelsVersion, manually updatable in the packs page */
    fun ignoreUpdate() {
        ignoredVersion = PackCatalog.modelsVersion
        _updatePending.value = false
    }

    /** the newest generation folder older than the catalog, if an update left one behind */
    private fun previous(): File? {
        val current = PackCatalog.modelsVersion
        return root().listFiles().orEmpty()
            .filter { it.isDirectory }
            .mapNotNull { old -> old.name.toIntOrNull()?.let { version -> version to old } }
            .filter { (version, _) -> version < current }
            .maxByOrNull { (version, _) -> version }
            ?.second
    }

    /** languages whose packs are in [folder], read off the file names so old naming still counts */
    private fun languagesIn(folder: File?): Set<String> {
        if (folder == null || !folder.isDirectory) return emptySet()
        if (File(folder, coreName()).exists().not()) return emptySet()
        return folder.listFiles().orEmpty()
            .map { it.name.removeSuffix(".ttpack").removeSuffix("_in").removeSuffix("_out") }
            .filter { it != "core" && PackCatalog.contains(it) }
            .toSet()
    }

    /**
     * Download the current generation for every language that is still in the older one,
     * and only drop the old folder once all of it is on disk.
     */
    fun updateFromPrevious() {
        val old = previous() ?: return
        val codes = languagesIn(old)
        if (codes.isEmpty()) {
            old.deleteRecursively()
            _outdated.value = emptySet()
            refreshPending()
            return
        }
        _updatePending.value = false
        jobs["#update"] = AppGraph.scope.launch(Dispatchers.IO) {
            try {
                dir.mkdirs()
                if (!coreInstalled()) download("core", PackCatalog.coreFile, PackCatalog.coreBytes)
                for (code in codes) {
                    val entry = PackCatalog.entry(code) ?: continue
                    if (!isInstalled(code)) download(code, entry.emb.file, entry.emb.bytes)
                    download("${code}_in", entry.encoder.file, entry.encoder.bytes)
                    download("${code}_out", entry.decoder.file, entry.decoder.bytes)
                }
                _installed.update { it + "core" + codes }
                // everything arrived: the previous generation is no longer needed
                old.deleteRecursively()
                _outdated.value = emptySet()
            } catch (_: IOException) {
                // keep the old folder so nothing is lost; the packs page offers the update again
            } finally {
                jobs -= "#update"
                refreshPending()
            }
        }
    }

    private fun scanInstalled(): Set<String> {
        val d = dir.takeIf { it.isDirectory } ?: return emptySet()
        val result = mutableSetOf<String>()
        if (File(d, coreName()).exists()) result += "core"
        for (pack in PackCatalog.all) {
            if (File(d, embName(pack.code)).exists()) result += pack.code
        }
        return result
    }

    fun isInstalled(lang: String): Boolean = lang in _installed.value
    fun coreInstalled(): Boolean = isInstalled("core")

    // --- names ----------------------------------------------------------------

    private fun nameOf(file: String) = PackCatalog.installedName(file)

    private fun coreName() = nameOf(PackCatalog.coreFile)

    private fun embName(code: String): String {
        val entry = PackCatalog.entry(code)
        return if (entry != null) nameOf(entry.emb.file) else "$code.ttpack"
    }

    private fun encoderName(code: String): String {
        val entry = PackCatalog.entry(code)
        return if (entry != null) nameOf(entry.encoder.file) else "${code}_in.ttpack"
    }

    private fun decoderName(code: String): String {
        val entry = PackCatalog.entry(code)
        return if (entry != null) nameOf(entry.decoder.file) else "${code}_out.ttpack"
    }

    // --- ensure a pair is ready -----------------------------------------------

    /** true when every file of [src] -> [tgt] is on disk */
    fun has(src: String, tgt: String): Boolean {
        PackCatalog.entry(src) ?: return false
        PackCatalog.entry(tgt) ?: return false
        return File(dir, coreName()).exists() &&
            File(dir, embName(src)).exists() && File(dir, encoderName(src)).exists() &&
            File(dir, embName(tgt)).exists() && File(dir, decoderName(tgt)).exists()
    }

    /** the files of [src] -> [tgt] still missing, core first so it is not downloaded twice */
    fun needs(src: String, tgt: String): List<PackNeed> {
        val s = PackCatalog.entry(src) ?: return emptyList()
        val t = PackCatalog.entry(tgt) ?: return emptyList()
        val core = PackCatalog.core ?: return emptyList()
        return buildList {
            if (!File(dir, coreName()).exists()) add(PackNeed(PackNeed.Role.CORE, null, core))
            if (!File(dir, embName(src)).exists()) add(PackNeed(PackNeed.Role.SOURCE_EMB, src, s.emb))
            if (!File(dir, encoderName(src)).exists()) add(PackNeed(PackNeed.Role.SOURCE_ENCODER, src, s.encoder))
            if (!File(dir, embName(tgt)).exists()) add(PackNeed(PackNeed.Role.TARGET_EMB, tgt, t.emb))
            if (!File(dir, decoderName(tgt)).exists()) add(PackNeed(PackNeed.Role.TARGET_DECODER, tgt, t.decoder))
        }
    }

    private fun keyOf(need: PackNeed): String = when (need.role) {
        PackNeed.Role.CORE -> "core"
        PackNeed.Role.SOURCE_EMB -> need.code.orEmpty()
        PackNeed.Role.SOURCE_ENCODER -> "${need.code}_in"
        PackNeed.Role.TARGET_EMB -> need.code.orEmpty()
        PackNeed.Role.TARGET_DECODER -> "${need.code}_out"
    }

    /**
     * Ensure core + both languages are present, downloading whatever is missing.
     * [onProgress] gets the bytes of all missing files together, so one bar can show them.
     * Returns true when everything is on disk.
     */
    suspend fun ensure(src: String, tgt: String, onProgress: ((Long, Long) -> Unit)? = null): Boolean = withContext(Dispatchers.IO) {
        val missing = needs(src, tgt)
        if (missing.isEmpty()) return@withContext has(src, tgt)
        dir.mkdirs()
        val total = missing.sumOf { it.file.bytes }
        var done = 0L
        onProgress?.invoke(done, total)
        val keys = missing.map(::keyOf).toSet()
        try {
            for (need in missing) {
                download(keyOf(need), need.file.file, need.file.bytes) { delta ->
                    done = (done + delta).coerceIn(0, total)
                    onProgress?.invoke(done, total)
                }
            }
            _installed.update { it + setOf("core", src, tgt) }
            dropPreviousFilesFor(listOf(src, tgt))
            true
        } finally {
            _progress.update { it - keys }
        }
    }

    // --- single-language install / remove -------------------------------------

    /**
     * [again] downloads a language that is already on disk once more and replaces its files.
     * [onProgress] gets the bytes of the files this download fetches, so one bar can show them.
     * [onDone] hears whether every file of [code] is on disk afterwards; a download already
     * running for [code] is joined rather than started twice.
     */
    fun downloadLang(code: String, again: Boolean = false, onProgress: ((Long, Long) -> Unit)? = null, onDone: ((Boolean) -> Unit)? = null) {
        jobs[code]?.let { running ->
            if (onDone != null) AppGraph.scope.launch { running.join(); onDone(has(code, code)) }
            return
        }
        jobs[code] = AppGraph.scope.launch(Dispatchers.IO) {
            try {
                dir.mkdirs()
                val entry = PackCatalog.entry(code) ?: return@launch
                val fetch = buildList {
                    if (!coreInstalled()) add(Triple("core", PackCatalog.coreFile, PackCatalog.coreBytes))
                    if (again || !isInstalled(code)) add(Triple(code, entry.emb.file, entry.emb.bytes))
                    if (again || !File(dir, encoderName(code)).exists()) add(Triple("${code}_in", entry.encoder.file, entry.encoder.bytes))
                    if (again || !File(dir, decoderName(code)).exists()) add(Triple("${code}_out", entry.decoder.file, entry.decoder.bytes))
                }
                val total = fetch.sumOf { it.third }
                var done = 0L
                onProgress?.invoke(done, total)
                for ((key, file, bytes) in fetch) {
                    download(key, file, bytes, again) { delta ->
                        done = (done + delta).coerceIn(0, total)
                        onProgress?.invoke(done, total)
                    }
                }
                _installed.update { it + setOf("core", code) }
                dropPreviousFilesFor(listOf(code))
            } catch (e: PackFormatMismatch) {
                Snacks.show(Snack(R.string.translate_format_outdated))
            } catch (e: IOException) {
                Snacks.show(Snack(R.string.translate_download_failed, listOf(e.message ?: "")))
            } finally {
                jobs -= code
                _progress.update { it - code }
                onDone?.invoke(has(code, code))
            }
        }
    }

    fun cancelDownload(code: String) {
        jobs.remove(code)?.cancel()
        _progress.update { it - code }
    }

    fun removeLang(code: String) {
        cancelDownload(code)
        listOf(embName(code), encoderName(code), decoderName(code)).forEach { File(dir, it).delete() }
        _installed.update { it - code }
        // nothing left to translate with: reclaim the shared part too
        if (_installed.value.none { it != "core" }) {
            File(dir, coreName()).delete()
            _installed.update { it - "core" }
        }
    }

    /** Download every language of the catalog. */
    fun downloadAll() {
        for (pack in PackCatalog.all) {
            if (!isInstalled(pack.code)) downloadLang(pack.code)
        }
    }

    fun cancelAll() {
        for (code in jobs.keys.toList()) cancelDownload(code)
    }

    // --- download -------------------------------------------------------------

    /**
     * Download [fileName] from the first source that answers, unpack it and write it atomically.
     * The system proxy stays untouched, so a proxy or VPN that works for GitHub is used as before;
     * the mirrors are only tried after the official source failed.
     */
    private fun download(key: String, fileName: String, compressedSize: Long, overwrite: Boolean = false, onChunk: ((Long) -> Unit)? = null) {
        val dest = File(dir, nameOf(fileName))
        if (!overwrite && dest.exists()) return
        val tmp = File(dir, "${dest.name}.tmp")
        var failure: IOException? = null
        for (source in sources()) {
            var received = 0L
            var total = compressedSize
            try {
                val url = urlOf(source, fileName)
                http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
                    val body = response.body
                    total = body.contentLength().takeIf { it > 0 } ?: compressedSize
                    GZIPInputStream(CountingStream(body.byteStream()) { delta ->
                        received += delta
                        onChunk?.invoke(delta)
                        _progress.update { map -> map + (key to Progress(key, received, total)) }
                    }).use { gz ->
                        FileOutputStream(tmp).use { out ->
                            val buffer = ByteArray(65_536)
                            var read: Int
                            while (gz.read(buffer).also { read = it } != -1) out.write(buffer, 0, read)
                        }
                    }
                    // a mirror must serve the same bytes the catalog lists, not a page or a short file
                    if (compressedSize > 0 && received != compressedSize) {
                        throw IOException("$url: got $received bytes, expected $compressedSize")
                    }
                    checkFormat(tmp)
                    if (!tmp.renameTo(dest)) throw IOException("Could not finalize $dest")
                }
                remember(source)
                return
            } catch (e: PackFormatMismatch) {
                tmp.delete()
                throw e
            } catch (e: IOException) {
                tmp.delete()
                // the next source starts from zero: take the bytes already counted back
                if (received > 0) onChunk?.invoke(-received)
                _progress.update { it - key }
                failure = e
            } catch (e: IllegalArgumentException) {
                tmp.delete()
                if (received > 0) onChunk?.invoke(-received)
                _progress.update { it - key }
                failure = IOException("Bad download source $source", e)
            }
        }
        throw failure ?: IOException("No download source for $fileName")
    }

    /** counts the compressed bytes that come over the wire, before the gzip stream inflates them */
    private class CountingStream(input: InputStream, private val onRead: (Long) -> Unit) : FilterInputStream(input) {
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) onRead(it.toLong()) }
        override fun read(): Int = super.read().also { if (it >= 0) onRead(1) }
    }

    /**
     * Refuse packs whose container version this build does not know.
     * Without this an upstream format change would silently store files the native
     * library can never load, and the user would be told to download them again.
     */
    private fun checkFormat(file: File) {
        val expected = PackCatalog.packFormat
        if (expected.isEmpty()) throw PackFormatMismatch("pack catalog has no format")
        val header = ByteArray(expected.length)
        val read = file.inputStream().use { it.read(header) }
        if (read < header.size || String(header, Charsets.US_ASCII) != expected) {
            throw PackFormatMismatch("$file is not $expected")
        }
    }
}
