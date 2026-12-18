# 트립북 개발 인수인계 문서

> **현재 상태 (Android 1.2.4):** 아래 2026-12-10 Compose·Room 설명은 과거 구현 기록이다. 현재 앱은 Firebase Hosting의 `web/`을 여는 Android 웹뷰 셸이며, Compose·Room 화면은 제거했다. 로그인은 Google 계정만 지원한다. 현재 구조와 배포 방법은 [`docs/CLOUD.md`](CLOUD.md)를 따른다.

> 이 문서만 읽고도 다른 개발자나 AI가 트립북을 이어서 개발·유지보수할 수 있도록 작성했다.
> 코드와 이 문서가 다르면 **코드가 기준**이다. 고친 뒤에는 이 문서도 함께 고친다.
>
> 최초 작성: 2026-12-10 (v1.0.0, 커밋 `492a26b` 기준)

---

## 0. 한눈에 보기

| 항목 | 내용 |
| --- | --- |
| 앱 이름 | 트립북 (TripBook) |
| 목적 | 서비스가 종료된 여행 앱 '트리플(Triple)'의 **가계부 기능만** 재현한 개인용 안드로이드 앱 |
| 대상 기기 | 사용자의 **갤럭시 Z 폴드7**. 접은 화면(커버)과 펼친 화면(메인)의 UI가 달라야 함 |
| 저장소 | https://github.com/daioooor36/Trip-Book (공개, 기본 브랜치 `main`) |
| 패키지 | `io.github.daioooor36.tripbook` |
| 버전 | `versionCode 1`, `versionName 1.0.0` |
| 언어/UI | Kotlin, Jetpack Compose (Material 3) |
| 저장소(DB) | Room (SQLite), 기기 안에만 저장. 서버 없음 |
| 최소/대상 SDK | minSdk 26 (Android 8.0) / targetSdk·compileSdk 35 |
| 상태 | 기능 구현 완료, 단위 테스트 5개 통과, 폴더블 에뮬레이터 검증 완료, **실기기(폴드7) 미검증** |

사용자 정보 (작업 방식에 영향)
- 사용자는 **한국어**로 소통한다. 답변·UI 문구·커밋 메시지 모두 한국어.
- 사용자의 가계부 원본 데이터는 사용자 구글 시트에 있다. 개인 데이터이므로 시트 ID·항목·금액을 **저장소에 넣지 않는다** (공개 저장소).
- 필요한 결정은 사용자에게 물어보라고 했다.

---

## 1. 요구사항과 결정 기록

### 1.1 원래 요청
1. 지금은 서비스가 끝난 트리플 앱의 가계부 기능을 블로그·기사·예전 사이트로 분석한다.
2. 그 가계부 역할만 하는 안드로이드 APK를 만든다.
3. 갤럭시 폴드7에서 동작해야 하며, 접은 상태와 편 상태의 UI가 다르니 주의한다.
4. 저장소는 `daioooor36/Trip-Book`, 로컬 작업 폴더는 `~/projects/Trip-Book`.
5. 가계부 데이터는 사용자의 구글 시트 데이터를 넣을 예정이다.

### 1.2 사용자에게 물어서 정한 것
| 질문 | 사용자 답 |
| --- | --- |
| 빌드 환경 | 로컬에 JDK·Android SDK 설치 + GitHub Actions 빌드도 추가 |
| GitHub 인증 | gh CLI 설치 후 사용자가 직접 브라우저 로그인 |
| 시트 데이터 반영 방식 | **기본은 앱에서 직접 작성**, 여행별 **CSV 가져오기/내보내기** 지원 (시트 데이터를 앱에 내장하지 않음) |
| 추가 기능 | **1/N 정산·공동경비**, **면세 환급액**, **환율 계산기** (예산 기능은 선택하지 않음) |
| Android SDK 라이선스 | 사용자 동의 하에 `sdkmanager --licenses` 수락 |
| 서명키 | 구글 드라이브에 키·비밀번호 백업, GitHub Secrets 등록까지 위임 |
| APK 배포 | 구글 드라이브 `TripBook APK` 폴더에도 업로드 |

### 1.3 설계 결정과 이유
| 결정 | 이유 |
| --- | --- |
| Room 사용 (JSON 파일 X) | 지출이 수백 건이어도 안전하게 쿼리·트랜잭션 처리. Flow로 화면 자동 갱신 |
| navigation-compose 미사용 | 화면이 2단계(여행 목록 → 여행)뿐. `rememberSaveable`로 열린 여행 id만 관리하는 편이 단순 |
| `configChanges`로 액티비티 재생성 막음 | 접기/펴기 시 재시작 없이 Compose가 새 화면 폭으로 다시 그림 → 스크롤·입력 상태 유지 |
| 입력 폼 상태(`ExpenseDraft`)를 ViewModel에 둠 | 접힘(전체 화면 폼) ↔ 펼침(오른쪽 패널 폼)으로 컴포저블 위치가 바뀌어도 입력값 유지 |
| 지출마다 환율 저장 | 날마다 환율이 다를 수 있음. 시트도 행마다 환율 열이 있음 |
| 엔·동·루피아 환율은 100단위로 **표시/입력** | 시트가 `100엔 = 840원`(값 840) 형식. 내부 저장은 항상 1단위당 원화 |
| 카테고리 아이콘은 이모지, 탭·메뉴는 머티리얼 아이콘 | 2026-12 UI 재설계 때 `material-icons-extended`를 넣음. release는 R8이 안 쓰는 아이콘을 지워 APK 약 1.5MB |
| 결제자(`paidBy`)·나눌 사람은 동행자 목록의 **인덱스** | 단순함. 동행자를 지우면 `AppDao.removeMember`가 한 트랜잭션으로 인덱스를 당김 (결제자로 기록된 사람은 삭제 거부) |
| release 빌드 R8 축소 | APK 약 1.5MB |
| 전용 릴리스 서명키 | 로컬 빌드와 CI 빌드를 같은 키로 서명해야 폰에서 덮어쓰기 업데이트 가능 |

---

## 2. 트리플 가계부 조사 결과

### 2.1 확인한 사실과 출처
- **앱스토어 소개**: '함께 쓰는 여행 가계부', 계산기 없이 여행 경비 정산을 트리플 가계부로 관리하라는 홍보 문구. https://apps.apple.com/KR/app/id1225499481
- **트리플 공식 사용법** (`triple.guide/articles/8e26647d-...`): 검색 요약상 "일정 > 가계부 > 1/N" 메뉴에서 개인별 지출액과 송금할 금액을 확인. 현재는 `nol.yanolja.com`으로 리다이렉트되어 **원문을 읽지 못함**. 웹 아카이브도 가져오기 도구에서 차단됨.
- **한국일보 체험기 (2023.08)**: https://www.hankookilbo.com/News/Read/A2023072415460002381
  - 날짜별 가계부, 여행 준비부터 식비·교통비 등을 장소·항목별로 기록
  - 실시간 환율 계산기로 엔화 지출을 원화로 환산
  - 공동경비 표시 → '내 비용만 보기'로 개인 소비만 보기
  - '1/N' 기능으로 동행자와 정산
  - 귀국 후 총지출 확인 시 '식비'에 가장 많이 씀 (카테고리 통계)
  - 일행 초대로 일정 실시간 공유 (가계부 공유 여부는 기사에 없음)

### 2.1.1 추가 조사 (2026-12-10, 2차)
- **트리플 서비스 종료**: 2026-11-03 종료, NOL(놀유니버스)로 통합. 가계부는 **NOL로 이관되지 않았고 NOL에는 가계부 기능이 없음**.
  - 종료 전 공지(2026-09-10): 앱의 `내 여행 일정 → 가계부 → ··· → 가계부 내보내기(CSV)`로 저장 안내
  - 종료 후: NOL FAQ의 '가계부 다운로드 받으러 가기'에서 트리플 계정으로 로그인 → `[모든 일정의 가계부 다운받기]` → **엑셀(.xlsx)**, **여행마다 시트 분리**, 내역 없으면 시트에 '작성하신 가계부가 없습니다'. **종료일부터 12개월간** 제공
  - 출처: NOL FAQ https://board.yanolja.com/faq/content/index.html?id=768 , 트립팝 블로그 https://tripop.app/blog/triple-expense-book-download
  - **트리플 CSV/xlsx의 열 구성은 아직 확인하지 못함** (사용자 파일 샘플 필요)
- **블로그 후기에서 확인한 트리플 가계부 기능** (검색 요약 기준, 네이버 블로그 본문은 도구 차단으로 직접 읽지 못함)
  - 결제 금액·날짜·**사용자(누구를 위해 썼는지)**를 지정하면 자동 정산. 결제한 사람만 체크하면 됨. 특정 사람 제외 가능(예: 술 안 마신 친구)
  - 일행은 **최대 15명 초대**(트리플 가입 필요) 또는 가계부 안에서 **정산 인원을 수기로 추가**
  - '나만 보기' 모드로 내 소비만 따로 기록
  - **단체정산**: 돌아가며 결제해도 누가 누구에게 얼마 줄지 상계해서 계산
  - 여행 후 **CSV로 저장**해 엑셀에서 분석
  - 원화 금액은 참고용(카드사 환율·해외결제 수수료와 다를 수 있음)
  - 영수증 사진 첨부, 트리플에서 예약한 항공·숙소·투어 비용 자동 반영, 예산 초과 알림(홍보성 글, 신뢰도 낮음)
  - 아쉬운 점: 인터넷 연결 의존, 동행자가 많으면 정산 관리 번거로움
  - 출처(검색 결과 요약): blog.naver.com/dudferry/223900828080, blog.naver.com/armarioo/224080512728, m.blog.naver.com/piggymed/223372741590, m.blog.naver.com/smangel_trip/224385261712, catsolbangwul-33.tistory.com(2024-12), jjangai.blogspot.com(2026-04)

### 2.2 추정해서 채운 것
화면 구성, 입력 필드 순서, 카테고리 목록(항공·숙소·교통·식비·쇼핑·관광·기타), 결제수단(현금/카드), 일차 표기(`여행준비`, `N일차`)는 **사용자의 구글 시트 형식과 일반적인 트리플 사용 경험을 근거로 추정**했다. 사용자가 실제 트리플 화면과 다르다고 하면 그 말을 우선한다.

### 2.3 사용자 구글 시트 구조 (CSV 호환 기준)
- 시트 `가계부` (예: 일본 여행): `일차, 항목명, 카테고리, 금액, 통화, 환율, 원화, 환급액(엔), 결산액(엔), 결산액(원)`
  - `일차`: `여행준비`, `1 일차`, `2 일차` …
  - `환율`: JPY는 100엔당 원화(예: 840)
  - `금액`: 쉼표 포함 문자열(`"2,420"`), 반품은 음수(`-5,480`)
  - 면세 행만 환급액·결산액 열이 채워짐
  - 맨 아래 합계 행: 빈 행, `▼ 통화별 금액`, `JPY ...`, `KRW ...`, `▼ 총금액 (원화)`
- 시트 `카테고리별 통계`: 카테고리, 금액(원), 비율
- 사용자 시트(66건)를 가져와 총액·통화별 합계·환급 합계가 시트와 일치함을 확인했다 (수치는 개인 정보라 생략).

---

## 3. 기능 명세

### 3.1 여행 목록 (`ui/home/HomeScreen.kt`)
- 상단: `트립북` 로고 글자, 큰 제목 `내 여행`, `여행 N개 · 지출 M건 · 총 ○원`
- 여행 카드: 사진을 꽉 채운 카드(높이 208dp, 사진 없으면 이름 해시로 고른 그라데이션 + 비행기 아이콘). 위에 상태 칩(D-n / 여행 중 N일차), 아래에 이름·기간·`건수/인원/외화` 반투명 칩·원화 총액
- 카드 메뉴: 여행 정보·사진 수정, 삭제(확인 대화상자, 사진 파일도 삭제)
- 상단 메뉴: **CSV·엑셀로 여행 가져오기** — 파일 **여러 개를 한 번에** 고를 수 있음(파일마다, 엑셀은 시트마다 여행 하나). 사람 이름에 '나'가 없으면 **'누가 나인가요?'** 대화상자
- 파일 이름 `251121_오사카 가계부.csv` → 여행 이름 `오사카`, 시작일 2025-11-21, 종료일 = 시작일 + 최대 일차 − 1
- 가져오기·내보내기 중에는 화면을 덮는 원형 프로그레스(`BusyOverlay`)와 진행 문구
- 펼친 화면은 카드 최소 폭 300dp, 접힌 화면은 360dp 격자

### 3.2 여행 정보 대화상자 (`ui/trip/TripEditDialog.kt`)
- 대표 사진(사진 선택기 `PickVisualMedia`, 권한 불필요 → `CoverStore`가 긴 변 1280px JPEG로 `files/covers/`에 저장), 이름, 기간(`DateRangePicker`), 사용 통화(18종 칩, KRW 고정), 통화별 기본 환율, 동행자(0번 = 나)
- 접힌 화면: 전체 화면 / 펼친 화면: 최대 640dp 카드
- 동행자 삭제: 0번(나) 외 누구나. 이미 결제자로 기록된 사람은 삭제 거부(안내 문구). 삭제하면 뒤 사람들의 인덱스를 한 칸씩 당기고 '나눌 사람' 목록에서도 뺀다 (`AppDao.removeMember`, 한 트랜잭션)
- 동행자를 추가하면 기존 '전원' 지출은 **추가 전 인원으로 고정**(`updateTripKeepingSplits`) → 새 사람이 예전 지출을 떠안지 않음

### 3.3 여행 화면 (`ui/trip/TripScreen.kt`)
탭 4개(머티리얼 아이콘): `가계부`, `통계`, `1/N 정산`, `환율`. 접힌 화면은 하단 바, 펼친 화면은 왼쪽 레일 + 지출 추가 버튼.
상단 바: 뒤로, 여행 이름(다른 탭이면 `이름 · 탭`), 여행 정보·동행자(⚙), 메뉴(CSV로 내보내기, CSV·엑셀 가져오기 → 추가/바꾸기)

#### 가계부 (`Ledger.kt`)
- 맨 위 **커버 히어로**: 여행 사진 위에 기간, 총 지출, 환급 → 결산, `👥 N명`·통화별 합계 칩
- '내 비용만' ON: 히어로가 "나가 쓴 돈 = 개인 지출 + 함께 쓴 돈 중 내 몫"으로, 목록은 **내 몫이 0이 아닌 지출**(`Settler.shareOf(e, n, 0) != 0`)만, 행마다 `내 몫 ○원`
- 필터: 알약 버튼(선택 = 진한 바탕). 카테고리는 실제로 쓴 것만
- 일차마다 흰 카드 묶음: 머리(`N일차 · M.d (요일)`, `건수 · 소계`, ⊕ 이 날 추가) + 지출 행
- 지출 행: 카테고리 배지(둥근 사각), 항목명, `장소 또는 결제수단 · 결제자`, `N명`(나눠 내는 지출)/`면세` 태그, 현지 금액, 원화, 환급액

#### 지출 입력 (`ExpenseEditor.kt`) — 2026-12 재설계
- 상단: 닫기, 제목, `지출 | 환불` 토글, (수정 시) 삭제(확인 대화상자)
- **금액 카드**: 통화 알약(여행 통화 먼저, 나머지 18종) · 큰 금액(입력 중 쉼표 표시) · `≈ 원화` · 환율 칩(누르면 환율 대화상자)
- **전용 키패드**: 1–9, 00, 0, `.`(소수 없는 통화는 비활성), ⌫, AC, 완료. 정수 12자리·통화 소수 자리 제한. 새 지출은 키패드가 열린 채 시작. 다른 입력칸을 누르면 키패드가 닫히고 저장 버튼이 나옴
- 항목명(비우면 카테고리 이름), 카테고리(동그라미 아이콘), 언제(`여행준비/출발 전`, `N일차/날짜` 알약), 결제수단(회색 바탕 4칸 토글)
- **함께한 사람** (트리플의 '결제 / 함께' 방식): 한 사람에 한 줄, 오른쪽에 `결제`·`함께` 체크 두 개
  - 결제를 여러 명 체크하면 결제액을 결제자 수로 나눈 것으로 기록(`coPayers`), 줄마다 `결제 ○원 · 부담 ○원`(1원 단위)
  - `함께` 머리글을 누르면 전원 ↔ 결제자만
  - 맨 위 요약 줄: 겹친 아바타 + `이건 결제 · 전원 10명 함께` + `1인 54,499~54,500원`. **동행자 5명 이상이면 처음엔 요약 줄만** 보이고 누르면 펼침 (Splitwise식 요약 참고) → 사람이 많아도 스크롤이 길어지지 않음
  - 목록 끝 `동행자 추가` 줄 → 이름 입력 대화상자, 추가된 사람은 '함께'에 자동 체크
  - 아래 안내: 개인 지출이면 "정산에 들어가지 않아요", 나누어떨어지지 않으면 "r원은 결제자부터 1원씩"
- 더보기: 장소, **면세 환급**, 메모
  - 환급받은 금액을 직접 입력하거나 `세율로 계산`: 세율(통화별 프리셋 — JPY 10%/8%, EUR 20/19/10%, THB 7% 등 — 또는 직접), **환급 수수료율(구매 금액 대비 %)**, `가격에 세금 포함` 스위치 → `세금 − 수수료 = 예상 환급액` → `환급액에 넣기`
  - 계산(`domain/Model.kt` `TaxRefund`): 포함가면 세금 = 금액×r/(100+r), 아니면 금액×r/100. 세금은 통화 소수 자리에서 버림, 수수료는 올림, 환급 = max(0, 세금−수수료). BigDecimal
  - 세율(통화별)·수수료율·포함 여부는 `SharedPreferences("tripbook")`에 기억 (`refund.tax.<통화>`, `refund.fee`, `refund.included`). DB에는 결과 환급액만 저장 → CSV·정산 규칙 변화 없음
  - 아래에 `결산액 ¥… (…원) · 통계·정산에 반영돼요`
  - 에뮬레이터 확인(2026-12-10): ¥22,000·10%·1.55% → ¥2,000−¥341=¥1,659, 총 지출·환급 줄·통계 '환급 반영'·정산 송금액이 손 계산과 일치
- 저장 버튼: 새 지출 = `저장 후 계속`(키패드 다시 열림) + `저장`, 수정 = `수정 완료`
- 새 지출 기본값 (`TripViewModel.newDraft`): 일차 = 오늘이 여행 기간이면 오늘 → 마지막 지출 일차 → 출발 전이면 0 → 1. 통화·결제수단·결제자 = 최근 지출과 같게. 나눠 낼 사람 = 전원
- 저장 시 그 통화 환율이 여행 기본 환율과 다르면 여행 기본 환율도 갱신

#### 통계 (`Panes.kt` `StatsPane`)
- 카테고리 도넛 차트 + 막대 목록 (환급이 있으면 '결제 금액 / 환급 반영' 토글)
- 일차별, 통화별(+면세 환급, 총금액, 환급 반영 결산), 결제수단별

#### 1/N 정산 (`Panes.kt` `SettlementPane`)
- 동행자 1명이면 안내 + `동행자 추가`
- 그라데이션 히어로: 함께 쓴 돈 합계·건수·인원, `송금 N번이면 끝`, `✓ 검산 완료`
- 보낼 돈 목록(색 점 아바타 `A → B 금액`), 검산 배지(`Settler.verify`), **`정산 결과 보내기`**(안드로이드 공유 → 카카오톡 등, `Settler.shareText`). 검산이 실패하면 공유 버튼 비활성
- 사람별: 함께 쓴 돈 중 결제, 함께 쓴 돈 중 부담, 개인 지출, 총 사용액, 받을/보낼 돈

#### 환율 (`Panes.kt` `CalculatorPane`)
- 통화 선택(여행 통화 + `다른 통화` 메뉴), 금액 입력, ⇄ 방향 전환
- 빠른 환산표(통화 규모에 따라 단계 자동 선택)
- 적용 환율 직접 수정 → `여행 환율로 저장`
- `최신 환율 불러오기`: `https://open.er-api.com/v6/latest/KRW` (개인 정보 전송 없음) → `이 여행의 기본 환율로 적용`

---

## 4. 아키텍처

### 4.1 구조
```
MainActivity ──> TripBookApp (ui/App.kt)
                   ├─ HomeScreen ── HomeViewModel ──┐
                   └─ TripScreen ── TripViewModel ──┼─> Repository ─> TripDao (Room) ─> tripbook.db
                                                    │        └─ fetchLatestRates (HTTP)
                                     domain/ (순수 Kotlin: CSV, 통계, 정산, 통화, 포맷)
```
- 의존성 주입 프레임워크 없음. `TripBookApplication.repository`(lazy)를 ViewModel 팩토리 람다로 넘긴다.
- `TripViewModel`은 `viewModel(key = "trip-$id")`로 여행마다 하나.
- 화면 상태는 `StateFlow` + `collectAsState`. DB 변경은 Flow로 자동 반영.
- `domain/`은 안드로이드 의존성이 없어 JVM 단위 테스트가 가능하다 (`data/Entities.kt`의 Room 애너테이션만 참조).

### 4.2 파일별 책임
| 파일 | 책임 |
| --- | --- |
| `TripBookApplication.kt` | Repository 싱글턴 보관 |
| `MainActivity.kt` | edge-to-edge, 테마, `TripBookApp()` |
| `data/Entities.kt` | `Trip`, `Expense` 엔티티와 계산 속성 |
| `data/Database.kt` | `Converters`, `TripDao`, `AppDatabase`(v1) |
| `data/Repository.kt` | DAO 래핑, CSV 가져오기/내보내기 조립, 최신 환율 HTTP |
| `domain/Model.kt` | `Category`, `Payment`, `CurrencyInfo`/`Currencies`, `Money`(포맷·파싱), `Days`(일차 라벨·파싱) |
| `domain/Csv.kt` | `CsvCodec`: 내보내기, 파싱, 인코딩 판별, RFC 4180 분리, 행 → `Expense` 변환 |
| `domain/Stats.kt` | `LedgerSummary`, `Stats`(카테고리/일차/결제수단), `Settler`(1/N 정산) |
| `ui/App.kt` | 최상위 화면 전환, `isWideLayout()`, SAF 파일 읽기/쓰기 확장함수 |
| `ui/ViewModels.kt` | `HomeViewModel`, `TripViewModel`, `ExpenseDraft`(입력 폼 상태) |
| `ui/theme/Theme.kt` | 라이트/다크 색상, `RefundColor` |
| `ui/home/HomeScreen.kt` | 여행 목록, 빈 화면, 여행 카드, 삭제 확인 |
| `ui/trip/TripScreen.kt` | 탭/레일, 접힘·펼침 배치, CSV 런처, 뒤로가기 처리 |
| `ui/trip/Ledger.kt` | 가계부 목록, 요약 카드, 지출 행, 펼친 화면 오른쪽 요약 패널, `CategoryBar`, `Tag` |
| `ui/trip/ExpenseEditor.kt` | 지출 입력/수정 폼 |
| `ui/trip/Panes.kt` | 통계·정산·환율 화면, `AdaptiveColumns`(1열/2열) |
| `ui/trip/TripEditDialog.kt` | 여행 정보 대화상자, `periodText`, `dayHeader`, `Section` |
| `app/schemas/.../1.json` | Room 스키마 (exportSchema). **커밋 대상** |
| `src/test/.../CsvCodecTest.kt` | CSV·정산 단위 테스트 |

---

## 5. 데이터 모델

### 5.1 `Trip` (테이블 `trips`)
| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `id` | Long PK auto | |
| `name` | String | 여행 이름 |
| `startDate`, `endDate` | Long? | `LocalDate.toEpochDay()`. 1일차 = startDate |
| `currencies` | List<String> | 사용 통화. `mainCurrency` = 첫 번째 비KRW 통화 |
| `rates` | Map<String, Double> | 통화별 **1단위당 원화** 기본 환율 |
| `members` | List<String> | 동행자. **0번 = 나** |
| `createdAt` | Long | 정렬용 |

계산: `rateOf(code)`(KRW=1, 없으면 `Currencies` 기본값), `dayCount()`, `dateOfDay(day)`.

### 5.2 `Expense` (테이블 `expenses`, `tripId` FK CASCADE, 인덱스)
| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `day` | Int | 0 = 여행준비, n = n일차 |
| `title` | String | 항목명 |
| `category` | `Category` | enum 이름으로 저장 (`FOOD` 등). **enum 상수 이름 변경 금지** |
| `amount` | Double | 결제 통화 기준. 반품·환불은 음수 |
| `currency` | String | ISO 코드 |
| `rate` | Double | 기록 당시 **1단위당 원화** |
| `refund` | Double | 면세 환급액(결제 통화) |
| `payment` | `Payment` | enum 이름 저장 |
| `shared` | Boolean | 나눠 내는 지출인지 (false = 결제자 개인 지출) |
| `paidBy` | Int | 대표 결제자(`Trip.members` 인덱스). 여러 명이면 가장 작은 인덱스 |
| `memo` | String | |
| `sortKey` | Long | 같은 일차 안 정렬 |
| `participants` | List<Int> | **v2** 나눠 낼 사람. `shared`일 때만 의미. **빈 목록 = 전원** |
| `coPayers` | List<Int> | **v2** 결제한 사람 전원(2명 이상일 때만). 빈 목록 = `paidBy` 한 명 |
| `place` | String | **v2** 장소 (트리플 '장소' 열) |

`Trip`에는 **v2** `coverImage: String?`(파일 이름, `files/covers/`) 추가.

계산 속성: `net = amount - refund`, `krw = Exact.krw(amount, rate)`, `refundKrw = Exact.krw(refund, rate)`, `netKrw = krw - refundKrw`,
`payersOf(n)`(정렬·중복 제거, 비면 paidBy), `splitAmong(n)`(비공유 → 결제자들, 빈 participants → 전원, 범위 밖 인덱스 제거), `isPersonal(n)`(부담자가 한 명이고 그 사람이 유일한 결제자).

**반올림 규칙**: `Exact.krw` = `BigDecimal(amount.toString()) × BigDecimal(rate.toString())` → **원 단위 HALF_UP**(음수는 대칭). 지출 한 건씩 반올림 후 합산. 트리플은 `원화 환산`을 소수 첫째 자리까지 두고 합계만 반올림해서 **총액이 지출 건수 이내로(실측 −5~+1원) 다를 수 있음**.

### 5.3 TypeConverter 저장 형식 (`Converters`)
- `List<String>` → 줄바꿈(`\n`) 연결
- `Map<String, Double>` → `JPY=8.4;USD=1400.0`

### 5.4 DB 버전과 마이그레이션 규칙
- 현재 `version = 2`, `exportSchema = true`, 스키마 JSON은 `app/schemas/` (1.json, 2.json)
- `MIGRATION_1_2`: `expenses.participants/coPayers/place`(TEXT NOT NULL DEFAULT ''), `trips.coverImage`(TEXT DEFAULT NULL). 기존 공동경비는 participants가 비어 있어 '전원'으로 그대로 해석됨
- 에뮬레이터에서 v1.0.0 APK(66건) 설치 → v1.1.0 덮어쓰기 → 데이터·총액 그대로 확인함
- **엔티티를 바꾸면** 반드시 `version`을 올리고 `Migration`을 추가하고 새 스키마 JSON을 커밋한다. `fallbackToDestructiveMigration` 금지

---

## 6. 도메인 로직 상세

### 6.1 통화 (`Currencies`)
- 18종: KRW, JPY, USD, EUR, CNY, TWD, HKD, THB, VND, PHP, SGD, MYR, IDR, GBP, CHF, AUD, NZD, CAD
- `quoteUnit`: JPY·VND·IDR = 100, 나머지 1. **화면 표시·CSV의 환율 = 1단위당 원화 × quoteUnit**
- `decimals`: 금액 표시 소수 자리
- `defaultKrw`: 오프라인 기본 환율(대략값). 실제는 여행별로 수정하거나 최신 환율 불러오기

### 6.2 `Money`
- `krw(1234) = "1,234원"`, `amount(2420.0, "JPY") = "¥2,420"`, 음수는 `-¥5,480`
- `parse`: 쉼표·공백·`원`·`₩`·`¥`·`$` 제거 후 Double. 빈 문자열/`-`는 null
- `rateLabel`: `"100 JPY = 840원"`

### 6.3 `Days.parse`
`준비`가 들어가면 0. `^(?:day\s*)?(\d+)\s*(?:일차|일|day)?$` (대소문자 무시) → 숫자. 그 외(예: `JPY`, `▼ ...`)는 null → 그 행은 건너뜀.

### 6.4 CSV (`CsvCodec`) · 엑셀 (`XlsxReader`) · 가져오기 (`LedgerImporter`)
**내보내기 열**: `일차,항목명,카테고리,금액,통화,환율,원화,환급액,결산액,결산액(원),결제수단,공동경비,결제자,메모,나눌 사람,장소`
- 앞 10열은 사용자 구글 시트와 같은 순서 (**바꾸지 말 것**)
- `환율`은 표기 단위(JPY 840), KRW는 빈칸. `공동경비` = 개인 지출이 아니면 `O`
- `결제자`, `나눌 사람`: 이름을 `/`로 연결 (나눌 사람은 개인 지출이면 빈칸)
- UTF-8 + BOM, CRLF, 필요한 셀만 따옴표

**트리플 '가계부 내보내기(CSV)' 실제 형식** (사용자 파일 3개로 확인, 2026-12-10):
```
일차,항목명,카테고리,금액,통화,통화 당 원화,원화 환산,장소,나만보기 비용,결제한 사람,결제한 사람 수,나눠 낼 사람,나눠 낼 사람 수
"여행준비","…","식비","48,000","JPY","9.3125","447,000","","X","이름","1","이름, 이름, 이름","3"
…(빈 줄 2개)
▼ 통화별 금액 / "KRW","…" / "JPY","…" / (빈 줄) / ▼ 총금액 / "KRW","…"
```
- UTF-8 BOM, 모든 셀 따옴표, 숫자에 쉼표, `통화 당 원화` = **1단위당**(예: JPY 9.3125, 여행 전체에 한 값), `원화 환산`은 소수 첫째 자리
- `일차`: `여행준비` / `N 일차`. 카테고리는 트립북과 같은 7종
- `나만보기 비용` = O 이면 결제·나눌 사람이 비어 있음 → 나(0번)의 개인 지출
- 이름은 `, `로 구분. 결제한 사람이 여러 명인 행 있음(예: 8명이 각자 낸 단체 티켓)
- macOS에서 받은 파일 이름은 한글 자모가 분리된 NFD → 이름·머리글을 모두 NFC로 정규화(`CsvCodec.nfc`)

**가져오기 규칙** (`parseTable`)
1. `decode`: 엄격한 UTF-8 → 실패 시 `MS949`. BOM 제거
2. 머리글 행 = `항목명` 셀과 `금액`으로 시작하는 셀이 있는 첫 행
3. 열은 **이름 접두사**로 찾고, 같은 접두사가 여럿이면 앞의 것 (`결제한 사람` vs `결제한 사람 수`): 일차, 항목명, 카테고리, 금액, 통화(정확히 `통화` 우선), 환율, 통화 당 원화, 원화(`원화`/`원화 환산`), 환급, 결제수단, 공동, 결제자/결제한 사람, 메모, 나눌 사람/나눠 낼 사람, 나만보기, 장소
4. 행 건너뛰기: 빈 행(카운트 안 함) / 일차·금액 파싱 실패 / 항목명 빈칸 → `skipped`
5. 환율: KRW=1 → `통화 당 원화`가 있으면 그것 → 아니면 `환율`/quoteUnit과 `원화`/금액을 비교해 맞는 쪽 (6.4 이전 규칙 그대로)
6. 결제수단 열이 없으면 항목명으로 추정(`현금`, `IC카드`/`교통카드`)
7. 지출 변환(`toExpenses`): 결제자 없으면 나. `나만보기`면 나의 개인 지출. 나눌 사람이 결제자 한 명뿐이면 개인 지출, 그 밖에는 나눠 내는 지출. `공동경비=O`인데 나눌 사람이 비어 있으면 전원

**파일 → 여행** (`LedgerImporter.parseFile`): xlsx(ZIP 매직 `PK`)면 시트마다, CSV면 표 하나. 가계부 머리글이 없는 시트는 건너뜀. 하나도 없으면 `ImportException`(한국어 메시지, NOL의 '작성하신 가계부가 없습니다' 감지). 표가 하나면 파일 이름, 여럿이면 시트 이름 → `nameAndDate`(`YYMMDD_이름 가계부`에서 날짜·`가계부` 떼기).
**'누가 나인가요?'**: CSV 이름에 `나`(또는 기존 여행의 0번 이름)가 없으면 고르게 함. 고른 사람이 새 여행의 0번 동행자, 기존 여행에 가져올 때는 그 이름을 0번 이름으로 바꿔 넣음(`Result.renamePerson`).
**구글 시트 파일**(드라이브의 가상 문서)은 `openInputStream`이 실패하므로 `openTypedAssetFileDescriptor`로 xlsx(없으면 CSV)로 변환해 읽는다 (`ui/App.kt readDocument`). v1.0.0에서 '시트를 가져와도 아무것도 안 생김' 버그의 원인이었다(오류를 삼킴).
**실측**: 오사카 92건(10명, 송금 9번), 삿포로 73건(4명), 나고야 73건(2명) 모두 가져오기·검산 통과, 총액 차이 −5/−3/+1원.

### 6.5 1/N 정산 (`Settler`) — 실제 송금 금액이므로 1원도 틀리면 안 됨
1. 지출마다 `netKrw`(정수 원)를 기준으로 계산. 개인 지출(`isPersonal`)은 결제자의 `personal`로만
2. **결제액 분배** `payments(e, n)`: 결제자 k명에게 `floorDiv(netKrw, k)`, 나머지 원은 결제자 순번대로 1원씩 → 합 = netKrw
3. **부담액 분배** `shares(e, n)`: 나눌 사람 k명에게 `floorDiv(netKrw, k)`, 나머지 r원은 **대표 결제자가 나눌 사람에 있으면 그 사람부터**, 그다음 순번대로 1원씩 → 합 = netKrw (음수 환불도 floorDiv로 대칭)
4. `balance = paidShared − share` (+ 받을 돈 / − 보낼 돈), 합은 항상 0
5. 송금: 받을 사람·보낼 사람을 금액 큰 순(같으면 순번)으로 탐욕 매칭 → 결정적, 송금 수 ≤ (잔액 0이 아닌 사람 − 1)
6. `verify(s)`: 부담 합 = 함께 쓴 돈, 결제 합 = 함께 쓴 돈, 잔액 합 = 0, 송금액 모두 양수, 사람마다 받은 돈 − 보낸 돈 = 잔액. 화면에 검산 배지, 실패 시 공유 막음
7. `shareText`: `[여행] 1/N 정산` + `A → B 12,540원` 목록 + 함께 쓴 돈 + `- 트립북`
8. 테스트 `SettlementTest.randomTripsAlwaysBalanceToTheWon`: 무작위 여행 2만 개(1~10명, 외화·환불·여러 결제자·일부만 나누기)에서 위 불변식 전부 확인

---

## 7. 폴드 대응 UI

| 조건 | 판단 | 배치 |
| --- | --- | --- |
| `LocalConfiguration.screenWidthDp < 600` | 접힘(커버 화면, 폴드7 기준 약 410dp로 추정) | 하단 `NavigationBar`, 한 화면씩, 지출 입력은 전체 화면 |
| `>= 600` | 펼침(메인 화면, 약 830dp 이상으로 추정) | 왼쪽 `NavigationRail`(맨 위 + 버튼), 가계부는 `목록(1.1) | 입력 또는 요약(1)` 2분할, 통계·정산·환율은 2열 |

핵심 구현
- `AndroidManifest.xml`의 `configChanges="screenSize|smallestScreenSize|screenLayout|orientation|density|keyboardHidden|uiMode"` → 접기/펴기에 액티비티가 재생성되지 않음. `resizeableActivity=true`
- 입력 폼 상태 `ExpenseDraft`는 `TripViewModel.draft`(StateFlow)에 있음 → 펼침에서 오른쪽 패널로 편집하다가 접으면 같은 내용이 전체 화면 폼으로 이어짐 (에뮬레이터 확인 완료)
- 뒤로가기 (`TripScreen`): 접힘 + 입력 중이면 입력 닫기, 그 외에는 여행 목록으로
- 탭·필터 상태는 `rememberSaveable`
- `windowSoftInputMode="adjustResize"` + 폼에 `imePadding()`
- `enableEdgeToEdge()` (targetSdk 35에서 강제). 전체 화면 폼은 `statusBarsPadding/navigationBarsPadding` 직접 처리

주의: 실제 폴드7의 dp 폭은 **실기기로 확인하지 않았다.** 커버 화면이 600dp를 넘거나 메인 화면이 600dp 미만이면 기준값을 조정해야 한다. `adb shell wm size`와 `dumpsys`로 확인 가능.

### 7.1 디자인 시스템 (2026-12, `ui/theme/Theme.kt`, `ui/trip/Common.kt`)
- 바탕 `#F2F4F6`(연회색) 위에 **그림자 없는 흰 카드**(`SectionCard`, 모서리 24dp). 다크 모드도 같은 구조
- 글자: 진한 `#191F28`, 보조 `#6B7684`. 큰 글자는 Bold + 자간 −0.02em
- 포인트 색 청록 `#0FA394` 하나. 선택 상태는 진한 알약(`PillChip`, inverseSurface)
- 사진 위 정보는 반투명 칩(`GlassChip`)과 아래쪽 어두운 그라데이션(`CoverHero`)
- 탭 아이콘은 `material-icons-extended`(R8이 안 쓰는 아이콘 제거, APK 약 1.5MB)
- 동행자 색은 인덱스별 8색(`memberColor`), 카테고리 색은 `Category.color`
- **앱 아이콘** (`res/drawable/ic_launcher_*.xml`, 미리보기 `docs/icon-preview.png`): 청록→짙은 청색 그라데이션 바탕, 살짝 기운 흰 영수증(톱니 아래 끝, 청록 비행기, 가계부 줄), 오른쪽 아래 금색 ₩ 동전. 전체를 84%로 줄여 적응형 아이콘 안전 영역(지름 66dp) 안에 둠. 테마 아이콘용 단색 버전은 `ic_launcher_monochrome.xml`(외곽선)

---

## 8. 빌드 환경

### 8.1 버전
| 구성요소 | 버전 |
| --- | --- |
| Gradle (wrapper) | 8.11.1 |
| Android Gradle Plugin | 8.7.3 |
| Kotlin / Compose 컴파일러 플러그인 | 2.1.0 |
| KSP | 2.1.0-1.0.29 |
| Compose BOM | 2024.12.01 (Material3 1.3.x) |
| Room | 2.6.1 |
| activity-compose / lifecycle | 1.9.3 / 2.8.7 |
| JDK | 17 (Temurin) |
| build-tools / platform | 35.0.0 / android-35 |

Kotlin을 올리면 KSP 버전도 같은 Kotlin 버전용으로 맞춰야 한다.

### 8.2 이 맥(사용자 PC)의 도구 위치
brew와 시스템 Java가 없어서 **사용자 폴더에 직접 설치**했다. 셸에서 매번 환경변수를 지정해야 한다.
```bash
export JAVA_HOME=~/.jdks/jdk-17.0.21.1+2/Contents/Home
export ANDROID_HOME=~/Library/Android/sdk
export PATH=$JAVA_HOME/bin:$PATH
# gh CLI: ~/.local/bin/gh  (GitHub 계정 daioooor36 로그인됨, git credential helper 설정됨)
# Gradle 배포본: ~/.local/opt/gradle-8.11.1 (wrapper 생성용, 평소엔 ./gradlew 사용)
```
`local.properties`(git 제외)에 `sdk.dir`가 있다. 다른 PC에서는 Android Studio 또는 위와 같이 설치.

### 8.3 명령
```bash
./gradlew testDebugUnitTest          # 단위 테스트
./gradlew assembleDebug              # app/build/outputs/apk/debug/app-debug.apk (~10MB)
./gradlew assembleRelease            # app/build/outputs/apk/release/app-release.apk (~1.4MB, R8)
```

### 8.4 릴리스 서명
- 키스토어: `~/.tripbook-keys/tripbook-release.jks` (저장소 밖), alias `tripbook`, 인증서 SHA-256 `73724e62af4dcb2c61988577160ff2abc9e7747f2bc7e80a5b007e39445a2e26`
- 저장소 루트 `keystore.properties`(git 제외)에 `storeFile/storePassword/keyAlias/keyPassword`
- `app/build.gradle.kts`는 `keystore.properties` → 없으면 환경변수(`TRIPBOOK_KEYSTORE`, `TRIPBOOK_KEYSTORE_PASSWORD`, `TRIPBOOK_KEY_ALIAS`, `TRIPBOOK_KEY_PASSWORD`) → 둘 다 없으면 **디버그 키**로 서명
- 백업: 사용자 구글 드라이브 `TripBook 서명키 백업` 폴더 (키 파일, 비밀번호, 복원 방법). 비공개 폴더
- **키를 잃으면 기존 설치 앱 위에 업데이트 설치 불가** → 키 교체·재생성 금지
- 확인: `$ANDROID_HOME/build-tools/35.0.0/apksigner verify --print-certs <apk>`

### 8.5 GitHub Actions (`.github/workflows/build.yml`)
- 트리거: `main` push, `v*` 태그, PR, 수동 실행
- 단계: JDK 17 → setup-gradle → Secrets의 키스토어 복원(`TRIPBOOK_KEYSTORE_BASE64`) → `testDebugUnitTest assembleRelease` → 아티팩트 `TripBook-apk`
- `v*` 태그면 `gh release create`로 Releases에 `TripBook-<태그>.apk` 업로드
- Secrets 4개 등록 완료: `TRIPBOOK_KEYSTORE_BASE64`, `TRIPBOOK_KEYSTORE_PASSWORD`, `TRIPBOOK_KEY_ALIAS`, `TRIPBOOK_KEY_PASSWORD`
- 첫 실행 성공, CI APK 서명이 로컬 키와 같음을 확인
- 경고: `actions/setup-java@v4` 등 Node 20 기반 액션 지원 종료 예정 → v5로 올리는 것을 권장 (아직 안 함)

---

## 9. 테스트

### 9.1 단위 테스트
| 파일 · 테스트 | 확인 내용 |
| --- | --- |
| `CsvCodecTest.exactKrw` | BigDecimal 반올림(음수 대칭, 소수 넷째 자리 환율) |
| `parsesGoogleSheetExport` | 시트 CSV, 합계 행, 여행준비=0, JPY 840→8.4, 환급, 현금/IC 추정, 음수, 총액 680,096 |
| `parsesTripleExport` | 트리플 형식(예시 이름), 통화 당 원화, 나만보기, 장소, 여러 결제자, 부분 분담, 총액 오차, 검산 |
| `exportThenImportRoundTrips` | 특수문자 셀, 결제자·여러 결제자·나눌 사람·장소 왕복 |
| `decodesCp949`, `nfdHeadersAndNames` | 엑셀 한글 CSV, macOS NFD 한글 |
| `fileNameGivesTripNameAndDate` | `251121_오사카 가계부` → 오사카, 2025-11-21 |
| `readsXlsxWithMultipleSheets` | 메모리에서 만든 xlsx, 요약 시트 건너뜀 |
| `foreignFileGivesClearError` | 가계부가 아닌 파일 → `ImportException` |
| `SettlementTest` | 손 계산 예시 4개 + 무작위 2만 개 불변식 |
| `TaxRefundTest` | 포함가·별도 세금, 수수료 올림·세금 버림, 소수 통화, 수수료>세금 → 0, 환급이 결산·통계·정산에 들어가는지 |
| `RealFilesCheck` | `TRIPBOOK_REAL_DIR` 환경 변수가 있을 때만: 그 폴더의 실제 CSV/xlsx를 가져와 총액·검산 출력. 없으면 건너뜀 |

규칙: `domain/` 로직을 고치면 테스트를 먼저 추가/수정한다.

### 9.2 실제 데이터로 검증하기 (저장소에 넣지 않음)
```bash
TRIPBOOK_REAL_DIR=~/Downloads ./gradlew testDebugUnitTest --tests '*RealFilesCheck*' -i | grep -E '^ *(==|total|shared)'
```
사용자의 트리플 CSV 3개는 사용자 맥 `~/Downloads`에 있다(2026-12-10 기준). 파일을 저장소로 복사하지 않는다.

## 10. 배포·운영

- 버전 올리기: `app/build.gradle.kts`의 `versionCode`(+1)와 `versionName`
- 릴리스: `git tag v1.0.1 && git push origin v1.0.1` → Actions가 Releases에 APK 업로드
- 사용자 구글 드라이브 `TripBook APK` 폴더에 `TripBook-1.0.0.apk`, `TripBook-1.1.0.apk`(새 아이콘 포함 빌드, 2026-12-10) 업로드됨. 새 버전도 같은 폴더에 `TripBook-x.y.z.apk`로 올리면 됨 (사용자 확인 후). 드라이브 커넥터는 파일 내용 교체가 안 돼서, 같은 버전을 다시 올릴 때는 새로 올리고 예전 파일은 휴지통으로 옮겼다
- 1.1.0은 아직 Git 태그·GitHub Release를 만들지 않았다 (`git tag v1.1.0 && git push origin v1.1.0` 하면 Actions가 Release 생성, 사용자 확인 후)
- 폰 설치: APK 열기 → '출처를 알 수 없는 앱' 허용. 같은 키로 서명했으므로 덮어쓰기 업데이트 가능(데이터 유지)
- 데이터 백업: 앱 안의 여행별 'CSV로 내보내기'. `allowBackup=true`라 안드로이드 자동 백업 대상이기도 함

---

## 11. 알려진 한계와 개선 후보 (우선순위 순)

v1.1.0에서 트리플 CSV/NOL 엑셀 가져오기, 지출별 나눌 사람·여러 결제자, 정산 공유·검산, 동행자 중간 삭제, 썸네일, 진행 표시, 입력 화면·전체 UI 재설계를 끝냈다.

1. **실기기(폴드7) 미검증**: 600dp 기준, 커버 화면 키보드·인셋, 힌지 근처 배치 확인 필요
2. **NOL 엑셀 실제 파일 미확인**: 열 구성이 트리플 CSV와 같다고 가정. 사용자 파일을 받으면 `RealFilesCheck`로 확인
3. **실제 청구 원화 입력**: 카드 명세서 금액으로 원화 덮어쓰기
4. **영수증 사진 첨부** (`CoverStore`와 같은 방식으로 저장 가능)
5. **예산·초과 알림** (사용자가 1차에서 선택 안 함 → 요청 시)
6. Actions 액션 버전 갱신 (`setup-java@v5` 등, Node 24)
7. 공유·동기화 없음(트리플은 일행 초대). CSV 주고받기로 대체
8. 기본 오프라인 환율은 대략값

## 12. 작업 규칙 (다음 작업자 필독)

- **한국어**: 사용자 응대, UI 문구, 커밋 메시지는 한국어. 코드 식별자는 영어
- **개인 데이터 금지**: 사용자 시트 데이터·실제 가계부 CSV를 저장소나 테스트 파일에 넣지 않는다 (테스트는 일부 행만 축약해 사용)
- **비밀 정보 금지**: `keystore.properties`, `*.jks`, `local.properties`는 `.gitignore`에 있음. 커밋 전 `git status`로 확인
- **커밋 작성자**: 저장소 로컬 설정 `daioooor36 <24444459+daioooor36@users.noreply.github.com>` (실제 이메일 노출 방지)
- **푸시·릴리스·드라이브 업로드**처럼 밖으로 나가는 작업은 사용자에게 확인 후
- **Room 스키마 변경 시** 버전 올리고 Migration 작성, `app/schemas/` 새 JSON 커밋, 파괴적 마이그레이션 금지
- **enum 상수 이름(`Category`, `Payment`) 변경 금지**: DB에 이름으로 저장됨. 표시 이름은 `label`만 바꾼다
- **CSV 앞 10개 열 순서 유지**: 사용자 구글 시트와 호환
- **서명키 교체 금지**
- 변경 후 최소 확인: `./gradlew testDebugUnitTest assembleRelease`, UI 변경이면 에뮬레이터에서 접힘·펼침 둘 다 스크린샷 확인

---

## 13. 작업 이력

### 웹 화면 개편 (2026-12-15)

- Firebase Hosting의 `web/` 화면을 기존 Compose 가계부 디자인에 가깝게 맞춤: 여행 사진·기간·통화·동행자 편집, 지출 금액 카드·키패드·선택형 입력·면세 환급 계산, 내 비용 필터, 통계 환급 전환, 정산 사람별 내역, 환율 저장·최신 환율 조회.
- 2026-12-16: 사용자가 제공한 접힘·펼침 화면 스크린샷을 기준으로 웹 홈 카드, 가계부, 지출 입력·수정, 통계, 1/N 정산, 환율 화면의 색·아이콘·간격·배치를 조정함. 웹 통계 환급 전환 버튼 동작과 가계부 일차별 결제 금액 합계를 수정함. 폭 390px·820px에서 렌더링 오류와 가로 넘침 없이 확인함.
- 추가 검토: 웹 지출 입력 중 동행자 추가가 작성 중인 내용을 버리던 흐름을 수정했다. 새 동행자를 현재 지출의 '함께'에 넣고 기존 공동 지출의 분담 인원은 유지한다. 사람별 결제·부담 미리보기도 표시한다. 390px·820px 브라우저에서 화면을 다시 확인하고 동행자 추가→지출 저장을 검증했다. Firebase Hosting의 배포 상태는 별도로 확인해야 한다.
- Google 로그인: 브라우저는 Firebase 팝업, WebView는 Android Google 계정 선택을 사용한다. 기존 이메일 계정의 Firebase UID와 백업을 보존하려면 먼저 이메일 계정으로 로그인한 뒤 Google 계정을 연결한다. Android 릴리스 SHA-1 등록과 갱신한 `google-services.json`이 필요하며 네이티브 브리지 추가로 APK 1.2.3이 필요하다.
- 웹 여행 사진은 IndexedDB `covers` 저장소에 이 기기 전용으로 저장한다. 가계부의 금전 데이터는 종전 `ledger` 저장소와 선택한 Firebase 동기화 경로를 그대로 쓴다. IndexedDB 버전은 2이며 기존 가계부 데이터를 유지하는 업그레이드다.
- Android WebView 뒤로가기는 웹의 대화상자·메뉴·여행 화면 순서로 처리한다. 웹 홈에서는 앱을 종료하며, 기존 Compose 화면은 메뉴의 `기존 Android 화면 열기`에서 명시적으로 선택할 수 있다.
- `WebLedgerActivity`의 파일 선택은 이미지 입력 시 이미지 선택기를 사용한다. 새 UI가 들어간 APK를 설치하고 Firebase Hosting의 `web/`도 배포해야 웹 화면과 뒤로가기 수정이 함께 적용된다.

| 날짜 | 내용 |
| --- | --- |
| 2026-12-10 | 앱 아이콘 재디자인(영수증+비행기+₩ 동전, 테마 아이콘), GitHub 푸시(`e58b7db`), 드라이브에 1.1.0 APK 업로드 |
| 2026-12-10 | 면세 환급 계산기(세율·환급 수수료율·세금 포함 여부, `TaxRefund`), 에뮬레이터에서 결산·통계·정산 반영 확인 |
| 2026-12-10 | 지출 입력 '함께한 사람'을 트리플식 `결제/함께` 체크 목록으로 변경, 5명 이상이면 요약 줄로 접힘 |
| 2026-12-10 | v1.1.0: 트리플 CSV(실파일 3개 검증)·NOL 엑셀·구글 시트 가져오기, 여러 파일 한 번에, '누가 나인가요', 지출별 나눌 사람·여러 결제자·장소(DB v2), 정산 검산·공유, 동행자 중간 삭제, 썸네일, 진행 표시, 지출 입력 화면·앱 전체 UI 재설계 |
| 2026-12-10 | 2차 조사: 트리플 종료(2026-11-03)·NOL 엑셀 다운로드·블로그 후기 반영, 개선 후보 재정렬 |
| 2026-12-10 | 트리플 가계부 조사, 프로젝트 생성, 전체 기능 구현, 단위 테스트, 폴더블 에뮬레이터 검증, GitHub 첫 푸시(`492a26b`), Secrets 등록, Actions 빌드 성공, 서명키·APK 구글 드라이브 백업, 이 문서 작성 |
