package io.github.daioooor36.tripbook.domain

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** 표 한 장 (CSV 파일 하나 또는 엑셀 시트 하나) */
data class SheetTable(val name: String, val rows: List<List<String>>)

/**
 * 외부 라이브러리 없이 .xlsx(zip + XML)를 읽는 최소 구현.
 * 셀 값은 화면에 보이는 서식이 아니라 저장된 원래 값(숫자는 10진 문자열)을 돌려준다.
 * NOL에서 받은 트리플 가계부 엑셀(여행마다 시트), 구글 시트를 엑셀로 내려받은 파일을 읽는 데 쓴다.
 */
object XlsxReader {
    fun isXlsx(bytes: ByteArray): Boolean =
        bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 3.toByte() && bytes[3] == 4.toByte()

    fun read(bytes: ByteArray): List<SheetTable> {
        val files = unzip(bytes)
        val workbook = files["xl/workbook.xml"] ?: throw IllegalArgumentException("엑셀 파일 구조를 읽을 수 없어요 (workbook.xml 없음)")
        val rels = files["xl/_rels/workbook.xml.rels"]?.let(::parse)
        val relTargets = buildMap {
            rels?.getElementsByTagNameNS("*", "Relationship")?.let { list ->
                for (i in 0 until list.length) {
                    val el = list.item(i) as Element
                    val target = el.getAttribute("Target").removePrefix("/")
                    put(el.getAttribute("Id"), if (target.startsWith("xl/")) target else "xl/$target")
                }
            }
        }
        val shared = files["xl/sharedStrings.xml"]?.let { sharedStrings(parse(it)) } ?: emptyList()

        val sheets = parse(workbook).getElementsByTagNameNS("*", "sheet")
        val result = mutableListOf<SheetTable>()
        for (i in 0 until sheets.length) {
            val el = sheets.item(i) as Element
            val name = el.getAttribute("name")
            val rid = el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                .ifEmpty { el.getAttribute("r:id") }
            val path = relTargets[rid] ?: "xl/worksheets/sheet${i + 1}.xml"
            val xml = files[path] ?: continue
            result += SheetTable(name, sheetRows(parse(xml), shared))
        }
        return result
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val out = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) out[entry.name.removePrefix("/")] = zip.readBytes()
            }
        }
        return out
    }

    private fun parse(xml: ByteArray): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            // 외부 엔티티 차단 (XXE 방지)
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            isExpandEntityReferences = false
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
    }

    private fun sharedStrings(doc: org.w3c.dom.Document): List<String> {
        val items = doc.getElementsByTagNameNS("*", "si")
        return (0 until items.length).map { i -> textOf(items.item(i) as Element) }
    }

    /** <si>/<is> 안의 모든 <t> 텍스트를 이어 붙인다 (서식이 섞인 rich text 포함, 발음 표기 rPh 제외) */
    private fun textOf(el: Element): String {
        val sb = StringBuilder()
        val ts = el.getElementsByTagNameNS("*", "t")
        for (j in 0 until ts.length) {
            val t = ts.item(j)
            if (t.parentNode?.localName == "rPh") continue
            sb.append(t.textContent)
        }
        return sb.toString()
    }

    private fun sheetRows(doc: org.w3c.dom.Document, shared: List<String>): List<List<String>> {
        val rows = doc.getElementsByTagNameNS("*", "row")
        val result = mutableListOf<List<String>>()
        var expectedRow = 1
        for (i in 0 until rows.length) {
            val row = rows.item(i) as Element
            val rowNum = row.getAttribute("r").toIntOrNull() ?: expectedRow
            while (expectedRow < rowNum) { result += emptyList<String>(); expectedRow++ } // 빈 행 유지
            val cells = mutableListOf<String>()
            val cs = row.getElementsByTagNameNS("*", "c")
            for (j in 0 until cs.length) {
                val c = cs.item(j) as Element
                val col = columnIndex(c.getAttribute("r")) ?: cells.size
                while (cells.size < col) cells += ""
                cells += cellValue(c, shared)
            }
            result += cells
            expectedRow = rowNum + 1
        }
        return result
    }

    private fun cellValue(c: Element, shared: List<String>): String {
        val type = c.getAttribute("t")
        if (type == "inlineStr") {
            val inline = c.getElementsByTagNameNS("*", "is").item(0) as? Element ?: return ""
            return textOf(inline)
        }
        val v = c.getElementsByTagNameNS("*", "v").item(0)?.textContent ?: return ""
        return when (type) {
            "s" -> shared.getOrElse(v.trim().toIntOrNull() ?: -1) { "" }
            "b" -> if (v == "1") "TRUE" else "FALSE"
            "str", "e" -> v
            else -> normalizeNumber(v)
        }
    }

    /** "20327.999999999996" 같은 부동소수 표기를 15자리 유효숫자로 정리 */
    private fun normalizeNumber(v: String): String {
        val d = v.toDoubleOrNull() ?: return v
        return java.math.BigDecimal(d).round(java.math.MathContext(15)).stripTrailingZeros().toPlainString()
    }

    /** "AB12" → 27 (0부터) */
    fun columnIndex(ref: String): Int? {
        var n = 0
        var any = false
        for (ch in ref) {
            if (ch in 'A'..'Z') { n = n * 26 + (ch - 'A' + 1); any = true } else break
        }
        return if (any) n - 1 else null
    }
}
