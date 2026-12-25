package it.plancia.ha.door

/** Chi può chiamare la porta: le righe "impronta,pacchetto" di myglass_allowlist. */
object Callers {

    private val row = Regex("""\s*([0-9a-f]{64})\s*,\s*([\w.]+)\s*""")

    /** I pacchetti della lista. */
    fun packages(rows: List<String>): List<String> = rows.mapNotNull { row.matchEntire(it)?.groupValues?.get(2) }.distinct()

    /**
     * Le impronte con cui può essere firmato [caller] per passare; nessuna se non è nella lista. Il nome dev'essere
     * proprio quello: con .dev in fondo è un'altra app, e la sua chiave è di tutti. Una riga scritta male non fa passare
     * nessuno.
     */
    fun digests(rows: List<String>, caller: String?): List<ByteArray> =
        rows.mapNotNull { row.matchEntire(it)?.destructured }
            .filter { (_, name) -> name == caller }
            .map { (digest, _) -> digest.chunked(2) { it.toString().toInt(16).toByte() }.toByteArray() }
}
