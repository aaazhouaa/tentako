package io.github.professorengineergit.tentako.features.translate

import io.github.professorengineergit.tentako.data.AppGraph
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
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/** A pack was downloaded but its contents are not in the format this build understands. */
class PackFormatMismatch(message: String) : IOException(message)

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
 * Files are downloaded from [PackCatalog.baseUrl], unpacked and written atomically,
 * then checked against the pack format the native library was built for.
 */
object Packs {
    private fun root(): File = File(AppGraph.context.filesDir, "tinytranslate")

    /** where the model generation in the catalog lives */
    private val dir: File get() = File(root(), PackCatalog.modelsVersion.toString())

    /** the pack file of the current generation, the only place callers should look */
    internal fun file(name: String): File = File(dir, name)

    // dedicated client: no GitHub rate-limit interceptors, longer timeouts for large files
    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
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

    private val jobs = mutableMapOf<String, Job>()

    fun init() {
        _installed.value = scanInstalled()
        // an updated catalog leaves the previous generation behind: drop it off the main thread
        val current = dir
        AppGraph.scope.launch(Dispatchers.IO) {
            root().listFiles()?.forEach { old -> if (old.name != current.name) old.deleteRecursively() }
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

    /**
     * Ensure core + both languages are present, downloading whatever is missing.
     * Returns true when everything is on disk and loadable.
     */
    suspend fun ensure(src: String, tgt: String): Boolean = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val srcEntry = PackCatalog.entry(src) ?: return@withContext false
        val tgtEntry = PackCatalog.entry(tgt) ?: return@withContext false
        if (!coreInstalled()) download("core", PackCatalog.coreFile, PackCatalog.coreBytes)
        if (!isInstalled(src)) download(src, srcEntry.emb.file, srcEntry.emb.bytes)
        download("${src}_in", srcEntry.encoder.file, srcEntry.encoder.bytes)
        if (!isInstalled(tgt)) download(tgt, tgtEntry.emb.file, tgtEntry.emb.bytes)
        download("${tgt}_out", tgtEntry.decoder.file, tgtEntry.decoder.bytes)
        _installed.update { it + setOf("core", src, tgt) }
        true
    }

    // --- single-language install / remove -------------------------------------

    fun downloadLang(code: String) {
        if (jobs.containsKey(code)) return
        jobs[code] = AppGraph.scope.launch(Dispatchers.IO) {
            try {
                dir.mkdirs()
                val entry = PackCatalog.entry(code) ?: return@launch
                if (!coreInstalled()) download("core", PackCatalog.coreFile, PackCatalog.coreBytes)
                if (!isInstalled(code)) download(code, entry.emb.file, entry.emb.bytes)
                download("${code}_in", entry.encoder.file, entry.encoder.bytes)
                download("${code}_out", entry.decoder.file, entry.decoder.bytes)
                _installed.update { it + setOf("core", code) }
            } finally {
                jobs -= code
                _progress.update { it - code }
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

    /** Download [fileName] from the catalog's base URL, unpack it and write it atomically. */
    private fun download(key: String, fileName: String, compressedSize: Long) {
        val dest = File(dir, nameOf(fileName))
        if (dest.exists()) return

        val url = "${PackCatalog.baseUrl}/$fileName"
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            val body = response.body ?: throw IOException("Empty body for $url")
            val tmp = File(dir, "${dest.name}.tmp")
            var written = 0L
            try {
                GZIPInputStream(body.byteStream()).use { gz ->
                    FileOutputStream(tmp).use { out ->
                        val buffer = ByteArray(65_536)
                        var read: Int
                        while (gz.read(buffer).also { read = it } != -1) {
                            out.write(buffer, 0, read)
                            written += read
                            _progress.update { map ->
                                map + (key to (map[key]?.copy(bytes = written) ?: Progress(key, written, compressedSize)))
                            }
                        }
                    }
                }
                checkFormat(tmp)
                if (!tmp.renameTo(dest)) throw IOException("Could not finalize $dest")
            } catch (e: IOException) {
                tmp.delete()
                throw e
            }
        }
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
