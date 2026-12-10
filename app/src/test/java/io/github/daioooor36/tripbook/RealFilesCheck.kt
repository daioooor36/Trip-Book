package io.github.daioooor36.tripbook

import io.github.daioooor36.tripbook.domain.CsvCodec
import io.github.daioooor36.tripbook.domain.LedgerImporter
import io.github.daioooor36.tripbook.domain.LedgerSummary
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.domain.Settler
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * 사용자 PC에 있는 실제 가계부 파일로 확인 (저장소에는 실제 데이터를 넣지 않는다).
 * TRIPBOOK_REAL_DIR=폴더 ./gradlew testDebugUnitTest --tests '*RealFilesCheck*' -i
 * 환경 변수가 없으면 건너뛴다.
 */
class RealFilesCheck {
    @Test
    fun importsRealFiles() {
        val dir = System.getenv("TRIPBOOK_REAL_DIR")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        val files = dir!!.listFiles { f -> f.extension.lowercase() in setOf("csv", "xlsx") }!!.sortedBy { it.name }
        for (f in files) {
            val bytes = f.readBytes()
            for (p in LedgerImporter.parseFile(f.name, bytes)) {
                val me = p.result.people.firstOrNull() ?: "나"
                val members = listOf(me) + p.result.people.filter { it != me }
                val ex = CsvCodec.toExpenses(p.result.rows, 1, members, 0)
                val total = LedgerSummary.of(ex).totalKrw
                // 파일 끝 '총금액' 행
                val table = CsvCodec.splitCsv(CsvCodec.decode(bytes))
                val fileTotal = table.dropWhile { r -> r.none { CsvCodec.nfc(it).startsWith("▼ 총금액") } }
                    .drop(1).firstOrNull()?.getOrNull(1)?.let { Money.parse(it) }?.toLong()
                val s = Settler.settle(members, ex)
                println("== ${p.name} start=${p.startDate} end=${p.endDate} rows=${p.result.rows.size} skipped=${p.result.skipped} people=${members.size}")
                println("   total=$total file=$fileTotal diff=${fileTotal?.let { total - it }} personal=${ex.count { it.isPersonal(members.size) }} multiPayer=${ex.count { it.payersOf(members.size).size > 1 }}")
                println("   shared=${s.sharedTotal} (${s.sharedCount}) transfers=${s.transfers.size} verified=${s.verified}")
                assertTrue(s.verified)
                if (fileTotal != null) assertTrue("${p.name}: $total vs $fileTotal", kotlin.math.abs(total - fileTotal) <= ex.size)
            }
        }
    }
}
