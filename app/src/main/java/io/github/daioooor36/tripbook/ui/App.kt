package io.github.daioooor36.tripbook.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.daioooor36.tripbook.TripBookApplication
import io.github.daioooor36.tripbook.ui.home.HomeScreen
import io.github.daioooor36.tripbook.ui.trip.TripScreen

/**
 * 갤럭시 Z 폴드 대응: 커버 화면(접힘, 약 410dp)은 한 화면씩, 메인 화면(펼침, 약 830dp 이상)은
 * 목록과 상세를 나란히 보여준다. 접고 펼 때 액티비티를 다시 만들지 않고(configChanges) 같은 상태로 배치만 바꾼다.
 */
@Composable
fun isWideLayout(): Boolean = LocalConfiguration.current.screenWidthDp >= 600

@Composable
fun TripBookApp() {
    val app = LocalContext.current.applicationContext as TripBookApplication
    val home: HomeViewModel = viewModel {
        HomeViewModel(app.repository, app.getSharedPreferences("home", Context.MODE_PRIVATE))
    }
    var openTripId by rememberSaveable { mutableStateOf<Long?>(null) }
    val wide = isWideLayout()

    when (val id = openTripId) {
        null -> HomeScreen(home, wide, app.repository, onOpen = { openTripId = it })
        else -> {
            val vm: TripViewModel = viewModel(key = "trip-$id") { TripViewModel(app.repository, id) }
            TripScreen(vm, wide, onBack = { openTripId = null })
        }
    }
}

/** 작업 중 표시: 화면을 어둡게 덮고 원형 프로그레스와 설명을 보여준다. 터치는 막는다. */
@Composable
fun BusyOverlay(text: String?) {
    if (text == null) return
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Card {
            Column(
                Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator(Modifier.size(40.dp))
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

fun Context.displayName(uri: Uri): String? = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()

private fun Context.isVirtualDocument(uri: Uri): Boolean = runCatching {
    if (!DocumentsContract.isDocumentUri(this, uri)) return false
    contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { c ->
        c.moveToFirst() && (c.getInt(0) and DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT) != 0
    } ?: false
}.getOrDefault(false)

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

/**
 * 문서 읽기. 구글 드라이브의 '구글 스프레드시트'처럼 실제 파일이 없는 가상 문서는
 * 엑셀(.xlsx) 또는 CSV로 변환해서 받는다 (모든 시트를 받기 위해 엑셀 우선).
 * 반환: (확장자를 포함한 이름, 바이트)
 */
fun Context.readDocument(uri: Uri): Pair<String, ByteArray> {
    val name = displayName(uri) ?: "가져온 여행"
    if (isVirtualDocument(uri)) {
        val types = contentResolver.getStreamTypes(uri, "*/*")?.toList().orEmpty()
        val type = listOf(XLSX_MIME, "text/csv", "text/comma-separated-values").firstOrNull { it in types }
            ?: throw IllegalStateException("이 문서는 엑셀이나 CSV로 받을 수 없어요. 시트에서 '다운로드 > CSV'로 저장한 파일을 골라 주세요.")
        val bytes = contentResolver.openTypedAssetFileDescriptor(uri, type, null)?.use { fd ->
            fd.createInputStream().use { it.readBytes() }
        } ?: throw IllegalStateException("문서를 열 수 없어요")
        return (if (type == XLSX_MIME) "$name.xlsx" else "$name.csv") to bytes
    }
    val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IllegalStateException("파일을 열 수 없어요")
    return name to bytes
}

fun Context.writeText(uri: Uri, text: String) {
    contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        ?: throw IllegalStateException("파일을 저장할 수 없어요")
}

/** 가져오기에서 고를 수 있는 파일 형식 */
val IMPORT_MIME_TYPES = arrayOf(
    "text/csv", "text/comma-separated-values", "text/plain", "application/csv",
    XLSX_MIME, "application/vnd.google-apps.spreadsheet", "application/vnd.ms-excel", "application/octet-stream",
)
