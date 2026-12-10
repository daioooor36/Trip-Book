package io.github.daioooor36.tripbook.domain

/**
 * 파일(CSV 또는 .xlsx) → 여행별 가계부.
 * - CSV: 표 1개
 * - xlsx: 시트마다 표 1개. 가계부 형식이 아닌 시트(예: '카테고리별 통계')는 건너뛴다.
 *   NOL에서 받은 트리플 가계부 엑셀은 여행마다 시트가 나뉘므로 여행이 여러 개 만들어진다.
 */
object LedgerImporter {
    data class Parsed(
        val name: String,
        val result: CsvCodec.Result,
        /** 파일 이름의 날짜(예: 251121_오사카 가계부 → 2025-11-21)에서 추정한 1일차 */
        val startDate: Long? = null,
    ) {
        val endDate: Long? get() = startDate?.let { it + (result.maxDay - 1).coerceAtLeast(0) }
    }

    private val datePrefix = Regex("""^(\d{2})(\d{2})(\d{2})[_\-\s]+(.+)$""")

    /** "251121_오사카 가계부" → ("오사카", 2025-11-21) */
    fun nameAndDate(base: String): Pair<String, Long?> {
        val clean = CsvCodec.nfc(base)
        val m = datePrefix.find(clean) ?: return clean.removeSuffix(" 가계부").ifBlank { clean } to null
        val (yy, mm, dd, rest) = m.destructured
        val date = runCatching { java.time.LocalDate.of(2000 + yy.toInt(), mm.toInt(), dd.toInt()).toEpochDay() }.getOrNull()
        val name = rest.trim().removeSuffix(" 가계부").removeSuffix("가계부").trim().ifBlank { rest.trim() }
        return name to date
    }

    class ImportException(message: String) : IllegalArgumentException(message)

    fun parseFile(fileName: String, bytes: ByteArray): List<Parsed> {
        if (bytes.isEmpty()) throw ImportException("빈 파일이에요.")
        val base = CsvCodec.nfc(fileName.substringBeforeLast('.', fileName)).ifEmpty { "가져온 여행" }
        val tables = if (XlsxReader.isXlsx(bytes)) {
            XlsxReader.read(bytes)
        } else {
            listOf(SheetTable(base, CsvCodec.splitCsv(CsvCodec.decode(bytes))))
        }
        val parsed = tables.mapNotNull { t ->
            if (CsvCodec.headerIndex(t.rows) < 0) return@mapNotNull null
            val r = CsvCodec.parseTable(t.rows)
            if (r.rows.isEmpty()) null else Parsed(CsvCodec.nfc(t.name), r)
        }
        if (parsed.isEmpty()) {
            val emptyNotice = tables.any { t -> t.rows.any { row -> row.any { it.contains("작성하신 가계부가 없습니다") } } }
            throw ImportException(
                if (emptyNotice) "파일에 작성된 가계부가 없어요."
                else "가계부 형식을 찾지 못했어요. 첫 줄에 '항목명'과 '금액' 열이 있어야 해요."
            )
        }
        // 표가 하나면 파일 이름을, 여러 개면 시트 이름을 여행 이름으로
        return parsed.map { p ->
            val (name, date) = nameAndDate(if (parsed.size == 1) base else p.name)
            p.copy(name = name, startDate = date)
        }
    }

    /** 여러 표를 한 여행에 합칠 때 */
    fun merge(list: List<Parsed>): CsvCodec.Result =
        CsvCodec.Result(list.flatMap { it.result.rows }, list.sumOf { it.result.skipped })
}
