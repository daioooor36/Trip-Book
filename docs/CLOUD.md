# 트립북 웹앱과 Firebase

## 현재 구조 (Android 1.2.4)

- Android APK는 `https://tripbook-6f583.web.app/`을 여는 웹뷰 셸이다. Google 계정 선택, CSV 저장·가져오기, 시스템 바 처리를 담당한다. Compose 화면과 Room 데이터베이스 코드는 제거했다.
- 웹 화면과 가계부 기능은 `web/`에 있다. 새 기능은 Firebase Hosting에 배포하면 앱의 다음 로드부터 반영된다.
- 웹 가계부는 기기의 IndexedDB에 저장된다. Google 계정으로 연결하면 금전 데이터가 Firestore의 `ledgerBackups/{uid}`에 동기화된다. 여행 대표 사진은 기기에만 저장된다.
- Google 로그인이 유일한 계정 로그인 방식이다. 일반 브라우저에서는 Firebase 팝업을, Android 웹뷰에서는 기기 Google 계정 선택을 사용한다. Firestore 규칙도 Google 로그인 토큰과 확인된 이메일을 요구한다.
- 여행별 읽기 전용 링크는 `tripShares`에 별도 사본을 발행한다. 링크는 7일 뒤 만료되며, 받는 사람은 앱 설치나 로그인이 필요하지 않다.
- 이전 Android Room 데이터는 1.2.4에서 사용하지 않는다. 기존 설치를 업데이트해도 기기에 파일이 남을 수 있다. 지우려면 Android 설정에서 앱 저장공간을 삭제하거나 앱 제거 후 재설치한다. 새 APK에서는 `allowBackup=false`라 자동 복원을 요청하지 않는다.

## Firebase 연결과 배포

1. 프로젝트 `tripbook-6f583`에서 Google Authentication 제공업체와 Cloud Firestore를 켠다. 기존 이메일·비밀번호 제공업체는 앱이 사용하지 않는다.
2. Android 앱 `io.github.daioooor36.tripbook`에 릴리스 서명 SHA-1 `4B:46:22:F5:11:16:4F:F4:94:E5:B0:96:D5:17:45:C0:85:2E:87:FF`를 등록한다. 기존 APK 서명과 동일해야 업데이트 설치와 Google 로그인이 된다.
3. `google-services.json`은 저장소에 넣지 않고 `app/` 로컬 파일 또는 GitHub Actions의 `TRIPBOOK_GOOGLE_SERVICES_JSON` Secret으로 제공한다. 릴리스 서명 키도 기존 GitHub Secrets를 사용한다.
4. `firebase deploy --project tripbook-6f583 --only firestore:rules,hosting`으로 규칙과 웹을 함께 배포한다. 웹 화면만 바뀌면 `--only hosting`으로 배포한다.
5. `./gradlew testDebugUnitTest assembleRelease`로 APK를 빌드한다. GitHub Actions는 기존 릴리스 인증서 SHA-256과 같은지 검사한다.

## 데이터 연결 주의

- 기기와 클라우드 양쪽에 가계부가 있으면 자동으로 덮어쓰지 않는다. 빈 브라우저에서 Google 계정에 연결하면 클라우드 백업을 받을 수 있다.
- Google Drive의 CSV는 가져오기 원본이다. 앱의 자동 동기화 서버는 Firestore다.
- 앱 삭제나 저장공간 삭제는 기기 IndexedDB도 지운다. 필요한 가계부가 있다면 먼저 Google 계정으로 동기화됐는지 확인한다.
