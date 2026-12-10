# AGENTS.md — AI 작업자 안내

트립북(TripBook): 서비스가 끝난 트리플 앱의 **가계부 기능만** 재현한 안드로이드 앱. 대상 기기는 갤럭시 Z 폴드7(접은/펼친 화면 UI가 다름).

**작업 전에 [`docs/HANDOFF.md`](docs/HANDOFF.md)를 끝까지 읽는다.** 요구사항, 설계 결정, 데이터 모델, CSV 명세, 정산 알고리즘, 빌드·서명·CI, 에뮬레이터 검증 절차, 한계와 개선 후보가 모두 있다.

## 꼭 지킬 것
- 사용자와는 **한국어**로 소통. UI 문구·커밋 메시지도 한국어
- 사용자의 실제 가계부 데이터(구글 시트/CSV)는 저장소에 넣지 않는다
- `keystore.properties`, `*.jks`, `local.properties` 커밋 금지. 서명키 교체 금지
- Room 엔티티 변경 시 DB 버전 + Migration + `app/schemas/` JSON 커밋. 파괴적 마이그레이션 금지
- `Category`/`Payment` enum 상수 이름 변경 금지 (DB에 이름으로 저장)
- CSV 앞 10개 열(`일차,항목명,카테고리,금액,통화,환율,원화,환급액,결산액,결산액(원)`) 순서 유지
- UI 변경 시 접힘(폭 < 600dp)과 펼침(≥ 600dp) 모두 확인
- 푸시·릴리스·외부 업로드는 사용자 확인 후

## 빠른 시작
```bash
export JAVA_HOME=~/.jdks/jdk-17.0.21.1+2/Contents/Home   # 사용자 맥 기준. 다른 환경은 JDK 17
export ANDROID_HOME=~/Library/Android/sdk
./gradlew testDebugUnitTest assembleRelease
```

## 코드 지도
- `domain/` 순수 로직 (CSV `Csv.kt`, 통계·정산 `Stats.kt`, 통화·포맷 `Model.kt`) — 단위 테스트 대상
- `data/` Room 엔티티·DAO·Repository
- `ui/` Compose 화면. 접힘/펼침 분기는 `ui/App.kt`의 `isWideLayout()`과 `ui/trip/TripScreen.kt`
