package io.github.daioooor36.tripbook.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import io.github.daioooor36.tripbook.data.TripShare
import io.github.daioooor36.tripbook.data.TripShareLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.DateFormat
import java.util.Date

@Composable
fun TripShareDialog(state: TripState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = remember(context) { FirebaseApp.initializeApp(context.applicationContext) }
    val projectId = app?.options?.projectId
    val user = app?.let { FirebaseAuth.getInstance(it).currentUser }
    if (app == null || projectId == null || user == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("읽기 전용 초대 링크") },
            text = { Text(if (projectId == null) "이 앱 빌드에는 클라우드 프로젝트가 연결되어 있지 않아요."
                else "여행 목록의 클라우드 백업 메뉴에서 이메일 인증을 마친 계정으로 로그인해 주세요.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        )
        return
    }

    val sharing = remember(app) { TripShare(FirebaseFirestore.getInstance(app)) }
    val scope = rememberCoroutineScope()
    val trip = state.trip
    var link by remember(trip.id, user.uid) { mutableStateOf<TripShareLink?>(null) }
    var loaded by remember(trip.id, user.uid) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun run(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                work()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = when (failure) {
                    is IllegalStateException, is IllegalArgumentException -> failure.message
                    else -> "공유 상태를 변경하거나 불러오지 못했어요. 연결을 확인해 주세요."
                }
            } finally {
                busy = false
            }
        }
    }

    fun refresh() {
        run {
            user.reload().await()
            check(user.isEmailVerified) { "이메일 인증을 먼저 완료해 주세요." }
            user.getIdToken(true).await()
            link = sharing.status(user, trip)
            loaded = true
        }
    }

    LaunchedEffect(trip.id, user.uid) { refresh() }
    val activeLink = link?.takeIf { it.expiresAt.after(Date()) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("읽기 전용 초대 링크") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("링크를 가진 사람이 이 여행의 공동 지출과 정산을 브라우저에서 볼 수 있어요. 링크는 7일 후 만료돼요.")
                if (activeLink != null) {
                    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(activeLink.expiresAt)
                    Text("만료 $date")
                    Button(enabled = !busy, onClick = {
                        val intent = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, activeLink.url(projectId))
                        context.startActivity(Intent.createChooser(intent, "초대 링크 보내기"))
                    }) { Text("링크 보내기") }
                }
                if (loaded) {
                    TextButton(enabled = !busy, onClick = {
                        run {
                            link = sharing.publish(user, trip, state.expenses)
                            message = "현재 가계부로 공유 내용을 저장했어요."
                        }
                    }) { Text(if (activeLink == null) "7일 링크 만들기" else "공유 내용 업데이트") }
                } else if (!busy) {
                    TextButton(onClick = ::refresh) { Text("공유 상태 다시 확인") }
                }
                if (link != null) {
                    TextButton(enabled = !busy, onClick = {
                        run {
                            sharing.revoke(user, trip)
                            link = null
                            message = "공유 링크를 종료했어요."
                        }
                    }) { Text("공유 종료") }
                }
                if (busy) Text("처리 중…")
                message?.let { Text(it) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("닫기") } },
    )
}
