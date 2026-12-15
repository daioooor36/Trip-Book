package io.github.daioooor36.tripbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import io.github.daioooor36.tripbook.data.CloudBackup
import io.github.daioooor36.tripbook.data.CloudBackupInfo
import io.github.daioooor36.tripbook.data.Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.DateFormat
import java.util.Date

@Composable
fun CloudBackupDialog(repository: Repository, hasTrips: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val app = remember(context) { FirebaseApp.initializeApp(context) }
    if (app == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("클라우드 백업") },
            text = { Text("이 앱 빌드에는 클라우드 프로젝트가 연결되어 있지 않아요.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        )
        return
    }

    val auth = remember(app) { FirebaseAuth.getInstance(app) }
    val backup = remember(app, repository) { CloudBackup(FirebaseFirestore.getInstance(app), repository) }
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(auth.currentUser) }
    var verified by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<CloudBackupInfo?>(null) }
    var checked by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var action by remember { mutableStateOf<BackupAction?>(null) }

    fun run(error: String, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                work()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = if (failure is IllegalStateException) failure.message ?: error else error
            } finally {
                busy = false
            }
        }
    }

    fun refresh() {
        run("계정과 백업 상태를 확인하지 못했어요. 연결을 확인해 주세요.") {
            checked = false
            val account = auth.currentUser ?: return@run
            account.reload().await()
            verified = account.isEmailVerified
            if (verified) {
                account.getIdToken(true).await()
                info = backup.status(account)
                checked = true
            }
        }
    }

    LaunchedEffect(user?.uid) {
        if (user != null) refresh()
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("클라우드 백업") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val account = user
                if (account == null) {
                    OutlinedTextField(
                        email, { email = it }, label = { Text("이메일") }, singleLine = true,
                        enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        password, { password = it }, label = { Text("비밀번호") }, singleLine = true,
                        enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                    Button(enabled = !busy && email.isNotBlank() && password.isNotEmpty(), onClick = {
                        run("로그인하지 못했어요. 이메일과 비밀번호를 확인해 주세요.") {
                            user = auth.signInWithEmailAndPassword(email.trim(), password).await().user
                            password = ""
                        }
                    }) { Text("로그인") }
                    OutlinedButton(enabled = !busy && email.isNotBlank() && password.length >= 6, onClick = {
                        run("계정 만들기 또는 인증 메일 발송에 실패했어요.") {
                            val registered = auth.createUserWithEmailAndPassword(email.trim(), password).await().user
                            user = registered
                            password = ""
                            registered?.sendEmailVerification()?.await()
                        }
                    }) { Text("계정 만들기") }
                    TextButton(enabled = !busy && email.isNotBlank(), onClick = {
                        run("재설정 안내를 보내지 못했어요.") {
                            auth.sendPasswordResetEmail(email.trim()).await()
                            message = "비밀번호 재설정 메일을 보냈어요."
                        }
                    }) { Text("비밀번호 재설정") }
                } else {
                    Text(account.email.orEmpty())
                    if (verified) {
                        val date = info?.timeMillis?.let {
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                        }
                        if (checked) Text(when {
                            date != null -> "최근 백업 $date"
                            info != null -> "클라우드 백업이 있어요."
                            else -> "저장된 백업이 없어요."
                        })
                        Button(enabled = checked && hasTrips && !busy, onClick = { action = BackupAction.SAVE }) {
                            Text("지금 백업")
                        }
                        OutlinedButton(enabled = checked && info != null && !hasTrips && !busy, onClick = {
                            action = BackupAction.RESTORE
                        }) { Text("백업 복원") }
                        if (hasTrips && info != null) Text("복원은 저장된 여행이 없는 기기에서 할 수 있어요.")
                        TextButton(enabled = !busy, onClick = ::refresh) { Text("백업 상태 확인") }
                    } else {
                        Text("이메일 확인 후 계정 백업을 사용할 수 있어요.")
                        TextButton(enabled = !busy, onClick = ::refresh) { Text("이메일 확인 상태 확인") }
                        TextButton(enabled = !busy, onClick = {
                            run("인증 메일을 보내지 못했어요.") {
                                account.sendEmailVerification().await()
                                message = "인증 메일을 보냈어요."
                            }
                        }) { Text("인증 메일 보내기") }
                    }
                    TextButton(enabled = !busy, onClick = {
                        auth.signOut()
                        user = null
                        verified = false
                        checked = false
                        info = null
                        message = null
                    }) { Text("로그아웃") }
                }
                if (busy) Text("처리 중…")
                message?.let { Text(it) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("닫기") } },
    )

    action?.let { selected ->
        val save = selected == BackupAction.SAVE
        AlertDialog(
            onDismissRequest = { action = null },
            title = { Text(if (save) "이 기기의 가계부 백업" else "클라우드 백업 복원") },
            text = {
                Text(if (save) {
                    "여행, 개인 지출과 메모를 포함한 가계부를 이 계정에 저장해요. 이전 클라우드 백업이 있으면 이 기기의 데이터로 교체돼요."
                } else {
                    "이 계정의 여행과 지출을 현재 기기에 복원해요."
                })
            },
            confirmButton = {
                TextButton(onClick = {
                    action = null
                    val account = user ?: return@TextButton
                    val current = info
                    run(if (save) "백업하지 못했어요. 연결과 백업 상태를 확인해 주세요." else "복원하지 못했어요.") {
                        if (save) {
                            info = backup.save(account, current)
                            message = "클라우드에 백업했어요."
                        } else {
                            backup.restore(account, checkNotNull(current))
                            message = "가계부를 복원했어요."
                        }
                    }
                }) { Text(if (save) "백업" else "복원") }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("취소") } },
        )
    }
}

private enum class BackupAction { SAVE, RESTORE }
