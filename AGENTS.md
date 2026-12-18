# AGENTS.md — 트립북 작업 안내

사용자와 UI 문구·커밋 메시지는 한국어로 작성한다. 작업 전에 `docs/HANDOFF.md`를 읽되, 그 문서의 2026-12-10 Compose·Room 설계는 과거 기록이며 현재 구조는 아래와 `docs/CLOUD.md`, 실제 코드가 기준이다.

## 현재 구조

- `web/`: 여행 가계부의 화면, 계산, CSV, IndexedDB, Firebase Google 로그인과 Firestore 동기화
- `app/src/main/java/.../WebLedgerActivity.kt`: Android 웹뷰 셸, Google 계정 선택, CSV 파일 입출력
- `firestore.rules`: Google 로그인 사용자만 가계부 백업·공유 발행 가능. 읽기 전용 초대 링크 조회는 기간 제한
- Android 패키지 `io.github.daioooor36.tripbook`, Firebase 프로젝트 `tripbook-6f583`

## 작업 규칙

- 사용자의 실제 가계부 데이터(구글 시트/CSV)는 저장소에 넣지 않는다.
- `keystore.properties`, `*.jks`, `local.properties`, `google-services.json`을 커밋하지 않는다. 기존 릴리스 서명키를 교체하지 않는다.
- CSV 앞 10개 열(`일차,항목명,카테고리,금액,통화,환율,원화,환급액,결산액,결산액(원)`) 순서를 유지한다.
- 웹 UI 변경 시 접힌 화면(폭 < 600px)과 펼친 화면(≥ 600px)을 모두 확인한다.
- 푸시·릴리스·외부 업로드는 사용자에게 확인한다. 이미 해당 작업을 승인받은 대화라면 반복해서 묻지 않는다.
- 빌드 확인: `./gradlew testDebugUnitTest assembleRelease`. 앱은 Google 로그인을 위해 `google-services.json`과 기존 릴리스 서명키가 필요하다.
