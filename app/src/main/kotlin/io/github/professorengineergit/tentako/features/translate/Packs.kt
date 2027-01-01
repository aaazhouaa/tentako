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
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Manages tinytranslate model packs on disk.
 *
 * Layout under [dir] (filesDir/tinytranslate):
 *   core.ttpack          – 25 MB, shared by all pairs
 *   <lang>.ttpack        – ~3.5 MB per language (embeddings)
 *   <lang>_in.ttpack     – ~7 MB (source encoder layers)
 *   <lang>_out.ttpack    – ~7 MB (target decoder layers)
 *
 * Downloads come from GitHub raw, decompressed and written atomically.
 */
object Packs {
    private val dir: File get() = File(AppGraph.context.filesDir, "tinytranslate")

    private const val BASE_URL = "https://raw.githubusercontent.com/dkaraush/tinytranslate/main/models"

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
    /** Set of installed language codes plus "core" when core is present. */
    val installed: StateFlow<Set<String>> = _installed.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()

    fun init() {
        _installed.value = scanInstalled()
    }

    private fun scanInstalled(): Set<String> {
        val d = dir.takeIf { it.isDirectory } ?: return emptySet()
        val result = mutableSetOf<String>()
        if (File(d, "core.ttpack").exists()) result += "core"
        for (pack in Languages.all) {
            if (File(d, "${pack.code}.ttpack").exists()) result += pack.code
        }
        return result
    }

    fun isInstalled(lang: String): Boolean = lang in _installed.value
    fun coreInstalled(): Boolean = isInstalled("core")

    // --- ensure a pair is ready -----------------------------------------------

    /**
     * Ensure core + src + tgt packs are present.
     * Downloads anything missing, decompresses, and returns true when everything is on disk.
     * Throws on network error; caller decides whether to show a snack.
     */
    suspend fun ensure(src: String, tgt: String): Boolean = withContext(Dispatchers.IO) {
        dir.mkdirs()
        if (!coreInstalled()) download("core", "core.ttpack.gz", Languages.CORE_BYTES)
        val srcPack = Languages.find(src) ?: return@withContext false
        val tgtPack = Languages.find(tgt) ?: return@withContext false
        if (!isInstalled(src)) {
            download(src, "${src}.ttpack.gz", srcPack.embBytes)
        }
        download("${src}_in", "${src}_in.ttpack.gz", srcPack.inBytes)
        if (!isInstalled(tgt)) {
            download(tgt, "${tgt}.ttpack.gz", tgtPack.embBytes)
        }
        download("${tgt}_out", "${tgt}_out.ttpack.gz", tgtPack.outBytes)
        _installed.update { it + setOf("core", src, tgt) }
        true
    }

    // --- single-language install / remove -------------------------------------

    fun downloadLang(code: String) {
        if (jobs.containsKey(code)) return
        jobs[code] = AppGraph.scope.launch(Dispatchers.IO) {
            try {
                dir.mkdirs()
                val pack = Languages.find(code) ?: return@launch
                if (!coreInstalled()) download("core", "core.ttpack.gz", Languages.CORE_BYTES)
                if (!isInstalled(code)) download(code, "${code}.ttpack.gz", pack.embBytes)
                download("${code}_in", "${code}_in.ttpack.gz", pack.inBytes)
                download("${code}_out", "${code}_out.ttpack.gz", pack.outBytes)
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
        listOf("${code}.ttpack", "${code}_in.ttpack", "${code}_out.ttpack").forEach {
            File(dir, it).delete()
        }
        _installed.update { it - code }
        // if no languages remain, also wipe core to reclaim 25 MB
        if (_installed.value.none { it != "core" }) {
            File(dir, "core.ttpack").delete()
            _installed.update { it - "core" }
        }
    }

    /** Download all 82 languages. Caller should confirm on metered connections. */
    fun downloadAll() {
        for (pack in Languages.all) {
            if (!isInstalled(pack.code)) downloadLang(pack.code)
        }
    }

    fun cancelAll() {
        for (code in jobs.keys.toList()) cancelDownload(code)
    }

    // --- core download helper -------------------------------------------------

    /** Download [fileName] from BASE_URL, decompress, write atomically to [dir]/[destName]. */
    private fun download(key: String, fileName: String, compressedSize: Long) {
        val dest = File(dir, fileName.removeSuffix(".gz"))
        if (dest.exists()) return

        val url = "$BASE_URL/$fileName"
        val req = Request.Builder().url(url).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code} for $url")
            val body = resp.body ?: throw java.io.IOException("Empty body for $url")
            val tmp = File(dir, "${dest.name}.tmp")
            var written = 0L
            GZIPInputStream(body.byteStream()).use { gz ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(65536)
                    var n: Int
                    while (gz.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                        written += n
                        _progress.update { map ->
                            val p = map[key]?.copy(bytes = written) ?: Progress(key, written, compressedSize)
                            map + (key to p)
                        }
                    }
                }
            }
            if (!tmp.renameTo(dest)) {
                tmp.delete()
                throw java.io.IOException("Could not finalize $dest")
            }
        }
    }
}
