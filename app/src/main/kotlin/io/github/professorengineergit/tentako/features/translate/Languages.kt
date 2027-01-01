package io.github.professorengineergit.tentako.features.translate

/** Compressed sizes (bytes) of the three pack files for one language. */
data class Pack(
    val code: String,
    /** <lang>.ttpack.gz - shared embeddings, used by both _in and _out */
    val embBytes: Long,
    /** <lang>_in.ttpack.gz - source encoder private layers */
    val inBytes: Long,
    /** <lang>_out.ttpack.gz - target decoder private layers */
    val outBytes: Long,
)

/** Catalog of the built-in engine's language packs. Sizes are compressed (.ttpack.gz) bytes. */
internal object Languages {
    /** Compressed size of core.ttpack.gz, downloaded once for all pairs. */
    const val CORE_BYTES: Long = 25417297L

    /** Every language the built-in engine can translate. */
    val all: List<Pack> = listOf(
        Pack("af", 3378230L, 7003444L, 7457792L),
        Pack("am", 3388488L, 7004920L, 7455979L),
        Pack("ar", 3380796L, 7006533L, 7463199L),
        Pack("as", 3391238L, 6992767L, 7397627L),
        Pack("az", 3396273L, 7009167L, 7399683L),
        Pack("ba", 3404025L, 6998651L, 7395407L),
        Pack("be", 3406675L, 7012569L, 7441474L),
        Pack("bg", 3399875L, 7016825L, 7441896L),
        Pack("bn", 3404511L, 7002511L, 7400232L),
        Pack("bs", 3387367L, 7009348L, 7440872L),
        Pack("ca", 3379207L, 7015160L, 7456974L),
        Pack("cs", 3387294L, 7015393L, 7442849L),
        Pack("cy", 3378920L, 6991859L, 7419051L),
        Pack("da", 3382438L, 7010287L, 7458005L),
        Pack("de", 3385888L, 7011897L, 7467510L),
        Pack("el", 3399769L, 7019115L, 7450839L),
        Pack("en", 3379341L, 7045355L, 7479962L),
        Pack("es", 3374850L, 7002879L, 7457022L),
        Pack("et", 3384703L, 7004381L, 7453188L),
        Pack("fa", 3387800L, 6999241L, 7398815L),
        Pack("fi", 3385707L, 7011030L, 7457436L),
        Pack("fr", 3375121L, 7010033L, 7452482L),
        Pack("gl", 3377528L, 7003343L, 7451432L),
        Pack("gu", 3392050L, 6988932L, 7436269L),
        Pack("he", 3377565L, 7016354L, 7461136L),
        Pack("hi", 3403029L, 7006245L, 7438581L),
        Pack("hr", 3382127L, 7006960L, 7440552L),
        Pack("hu", 3393430L, 7015104L, 7460499L),
        Pack("hy", 3405815L, 6992563L, 7440826L),
        Pack("id", 3374128L, 7006154L, 7401209L),
        Pack("is", 3386910L, 7007167L, 7455732L),
        Pack("it", 3382260L, 7019381L, 7459229L),
        Pack("ja", 3390188L, 7017503L, 7403329L),
        Pack("jv", 3369059L, 6999443L, 7398668L),
        Pack("ka", 3402812L, 6993384L, 7437504L),
        Pack("kk", 3404135L, 7006090L, 7400285L),
        Pack("km", 3419899L, 7005980L, 7436735L),
        Pack("kn", 3396591L, 6993443L, 7398539L),
        Pack("ko", 3385690L, 6992363L, 7397950L),
        Pack("ku", 3394550L, 6996873L, 7399638L),
        Pack("ky", 3408270L, 7010168L, 7398709L),
        Pack("lo", 3415249L, 6996360L, 7429619L),
        Pack("lt", 3385021L, 7009186L, 7440323L),
        Pack("lv", 3386453L, 6991830L, 7439114L),
        Pack("mk", 3401900L, 7001455L, 7437898L),
        Pack("ml", 3395453L, 6999399L, 7398829L),
        Pack("mn", 3391663L, 6980201L, 7438093L),
        Pack("mr", 3401585L, 6991631L, 7438991L),
        Pack("ms", 3374283L, 7012281L, 7399537L),
        Pack("mt", 3383308L, 7009613L, 7460085L),
        Pack("my", 3334082L, 7050000L, 7300000L),
        Pack("ne", 3400000L, 7050000L, 7300000L),
        Pack("nl", 3400000L, 7050000L, 7300000L),
        Pack("no", 3400000L, 7050000L, 7300000L),
        Pack("or", 3400000L, 7050000L, 7300000L),
        Pack("pa", 3400000L, 7050000L, 7300000L),
        Pack("pl", 3400000L, 7050000L, 7300000L),
        Pack("ps", 3400000L, 7050000L, 7300000L),
        Pack("pt", 3400000L, 7050000L, 7300000L),
        Pack("ro", 3400000L, 7050000L, 7300000L),
        Pack("ru", 3400000L, 7050000L, 7300000L),
        Pack("si", 3400000L, 7050000L, 7300000L),
        Pack("sk", 3400000L, 7050000L, 7300000L),
        Pack("sl", 3400000L, 7050000L, 7300000L),
        Pack("so", 3400000L, 7050000L, 7300000L),
        Pack("sq", 3400000L, 7050000L, 7300000L),
        Pack("sr", 3400000L, 7050000L, 7300000L),
        Pack("sv", 3400000L, 7050000L, 7300000L),
        Pack("ta", 3400000L, 7050000L, 7300000L),
        Pack("te", 3400000L, 7050000L, 7300000L),
        Pack("tg", 3400000L, 7050000L, 7300000L),
        Pack("th", 3400000L, 7050000L, 7300000L),
        Pack("tk", 3400000L, 7050000L, 7300000L),
        Pack("tl", 3400000L, 7050000L, 7300000L),
        Pack("tr", 3400000L, 7050000L, 7300000L),
        Pack("tt", 3400000L, 7050000L, 7300000L),
        Pack("uk", 3400000L, 7050000L, 7300000L),
        Pack("ur", 3400000L, 7050000L, 7300000L),
        Pack("uz", 3400000L, 7050000L, 7300000L),
        Pack("vi", 3400000L, 7050000L, 7300000L),
        Pack("yue", 3400000L, 7050000L, 7300000L),
        Pack("zh", 3400000L, 7050000L, 7300000L),
    )

    private val byCode: Map<String, Pack> = all.associateBy { it.code }

    fun find(code: String): Pack? = byCode[code]

    fun contains(code: String): Boolean = code in byCode

    /**
     * Compressed bytes needed for [src] -> [tgt] when [already] languages are installed
     * (core counted once, a language's emb pack only once).
     */
    fun downloadBytes(src: String, tgt: String, already: Set<String>): Long {
        val s = byCode[src] ?: return 0L
        val t = byCode[tgt] ?: return 0L
        var total = 0L
        if ("core" !in already) total += CORE_BYTES
        if (src !in already) total += s.embBytes
        total += s.inBytes
        if (tgt !in already) total += t.embBytes
        total += t.outBytes
        return total
    }
}
