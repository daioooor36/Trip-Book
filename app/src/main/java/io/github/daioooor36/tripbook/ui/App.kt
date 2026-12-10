package io.github.daioooor36.tripbook.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
    val home: HomeViewModel = viewModel { HomeViewModel(app.repository) }
    var openTripId by rememberSaveable { mutableStateOf<Long?>(null) }
    val wide = isWideLayout()

    when (val id = openTripId) {
        null -> HomeScreen(home, wide, onOpen = { openTripId = it })
        else -> {
            val vm: TripViewModel = viewModel(key = "trip-$id") { TripViewModel(app.repository, id) }
            TripScreen(vm, wide, onBack = { openTripId = null })
        }
    }
}

fun Context.readBytes(uri: Uri): ByteArray =
    contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("파일을 열 수 없습니다")

fun Context.displayName(uri: Uri): String? =
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }

fun Context.writeText(uri: Uri, text: String) {
    contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        ?: error("파일을 저장할 수 없습니다")
}
