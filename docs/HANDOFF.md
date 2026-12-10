# 트립북 개발 인수인계 문서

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
| 카테고리 아이콘은 이모지 | `material-icons-extended`(수십 MB)를 피하기 위해. 탭 아이콘도 이모지 |
| 결제자(`paidBy`)는 동행자 목록의 **인덱스** | 단순함. 대신 중간 동행자 삭제를 막음 (→ 한계 참고) |
| release 빌드 R8 축소 | APK 1.4MB (debug는 약 10MB) |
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
- 여행 카드: 상태(D-n / 여행 중 N일차), 이름, 기간(`yyyy.MM.dd – MM.dd · N박 M일`), 건수·통화, 원화 총액
- 카드 메뉴: 여행 정보 수정, 삭제(확인 대화상자, 되돌릴 수 없음 안내)
- 상단 메뉴: **CSV로 새 여행 만들기** (파일 이름이 여행 이름이 됨)
- 빈 화면: 새 여행 / CSV 가져오기 버튼
- 펼친 화면은 카드 최소 폭 300dp, 접힌 화면은 360dp 격자

### 3.2 여행 정보 대화상자 (`ui/trip/TripEditDialog.kt`)
- 이름, 기간(`DateRangePicker`, 선택 사항), 사용 통화(18종 칩, KRW 고정), 통화별 기본 환율(표기 단위 기준), 동행자 목록(0번 = 나)
- 접힌 화면: 전체 화면 / 펼친 화면: 최대 640dp 카드
- 동행자는 **마지막 사람만 삭제 가능** (`paidBy` 인덱스 보존)

### 3.3 여행 화면 (`ui/trip/TripScreen.kt`)
탭 4개: `가계부(📒)`, `통계(📊)`, `1/N 정산(🤝)`, `환율(💱)`.
상단 바: 뒤로, 여행 이름·기간, 여행 정보 수정, 메뉴(CSV로 내보내기, CSV 가져오기 → 추가/바꾸기 선택)

#### 가계부 (`Ledger.kt`)
- 요약 카드: 총 지출(원화), 면세 환급 → 결산액, 통화별 합계
- '내 비용만 보기' ON: 요약 카드가 "내가 쓴 돈 = 개인 지출 + 공동경비 1/N"으로 바뀌고, 목록은 `!shared && paidBy == 0`인 지출만 보여줌
- 카테고리 필터 칩
- 일차별 sticky 헤더(날짜가 있으면 `N일차 · M.d (요일)`), 일차 소계, `+ 추가`(해당 일차로 새 지출)
- 지출 행: 카테고리 배지, 항목명, `카테고리 · 결제수단 · (동행자 2명 이상이면) 결제자`, `공동`/`면세` 태그, 현지 금액, 원화, 환급액

#### 지출 입력 (`ExpenseEditor.kt`)
- 지출 / 반품·환불(음수 저장) 세그먼트
- 금액(숫자·`.`·`,`만 입력), 통화 칩, 환율(KRW 외), `≈ 원화` 미리보기
- 항목명(비우면 카테고리 이름으로 저장), 카테고리, 일차(여행준비~최대일+1), 결제수단
- 동행자 2명 이상: 공동경비 스위치, 결제한 사람
- 면세 환급액 → 결산액 미리보기
- 메모, `저장하고 계속 입력`(새 지출), `이 지출 삭제`(기존 지출)
- 새 지출 기본값 (`TripViewModel.newDraft`): 일차 = 오늘이 여행 기간이면 오늘 일차 → 아니면 마지막 지출 일차 → 아니면 출발 전이면 0, 그 외 1. 통화·결제수단 = 최근 지출과 동일. 공동경비 = 동행자 2명 이상이면 직전 값(기본 true)
- 저장 시 그 통화의 환율이 여행 기본 환율과 다르면 **여행 기본 환율도 갱신**

#### 통계 (`Panes.kt` `StatsPane`)
- 카테고리 도넛 차트 + 막대 목록 (환급이 있으면 '결제 금액 / 환급 반영' 토글)
- 일차별, 통화별(+면세 환급, 총금액, 환급 반영 결산), 결제수단별

#### 1/N 정산 (`Panes.kt` `SettlementPane`)
- 동행자 1명이면 안내 + `동행자 추가` 버튼
- 공동경비 합계·건수·인원, 1인당 금액
- 보낼 돈 목록 (`A → B 금액`)
- 사람별: 공동경비 결제, 공동경비 부담(1/N), 개인 지출, 총 사용액, 받을/보낼 돈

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
| `shared` | Boolean | 공동경비 |
| `paidBy` | Int | `Trip.members` 인덱스 |
| `memo` | String | |
| `sortKey` | Long | 같은 일차 안 정렬. 기본 생성 시각, CSV 가져오기 시 `base + index` |

계산 속성(필드 아님 → DB 컬럼 아님): `net = amount - refund`, `krw = round(amount*rate)`, `refundKrw = round(refund*rate)`, `netKrw = krw - refundKrw`.
**반올림 규칙**: 지출 한 건씩 `roundToLong()`(반올림) 후 합산. 시트는 카테고리 합계를 한 번에 반올림하는 듯해 카테고리 통계가 1원 다를 수 있음(총액은 일치).

### 5.3 TypeConverter 저장 형식 (`Converters`)
- `List<String>` → 줄바꿈(`\n`) 연결
- `Map<String, Double>` → `JPY=8.4;USD=1400.0`

### 5.4 DB 버전과 마이그레이션 규칙
- 현재 `version = 1`, `exportSchema = true`, 스키마 JSON은 `app/schemas/`.
- **엔티티를 바꾸면** 반드시 `version`을 올리고 `Migration`(또는 `autoMigrations`)을 추가하고 새 스키마 JSON을 커밋한다. `fallbackToDestructiveMigration`은 쓰지 않는다 (사용자 가계부 데이터가 사라짐).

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

### 6.4 CSV (`CsvCodec`)
**내보내기 열**: `일차,항목명,카테고리,금액,통화,환율,원화,환급액,결산액,결산액(원),결제수단,공동경비,결제자,메모`
- `일차`: `여행준비` / `N 일차`
- 숫자는 쉼표 없이, `환율`은 표기 단위 기준(JPY 840), KRW는 환율 빈칸
- 환급 없으면 환급·결산 열 빈칸
- `공동경비`: `O` 또는 빈칸, `결제자`: 이름
- UTF-8 + BOM, CRLF 줄바꿈, 필요한 셀은 따옴표

**가져오기 규칙**
1. `decode`: 엄격한 UTF-8 시도 → 실패 시 `MS949`(CP949). BOM 제거
2. 헤더 행 = `항목명` 셀과 `금액`으로 시작하는 셀이 있는 첫 행 (없으면 오류)
3. 열은 **이름 접두사로 찾음**: 일차(`일차`/`날짜`/`Day`), 항목명(`항목명`/`항목`/`내용`), 카테고리(`카테고리`/`분류`), 금액, 통화, 환율, 원화(`원화`로 시작), 환급(`환급`으로 시작 → `환급액(엔)` 대응), 결제수단, 공동, 결제자, 메모
4. 일차 열이 없으면 모두 1일차
5. 행 건너뛰기: 모든 셀 공백(카운트 안 함) / 일차 파싱 실패 / 금액 파싱 실패 / 항목명 빈칸 (→ `skipped` 증가)
6. 통화 빈칸 = KRW
7. 환율 결정 (`resolveRate`): KRW=1. `fromQuote = 환율열/quoteUnit`, `fromKrw = 원화열/금액`. 둘 다 있으면 `|금액×fromQuote − 원화| ≤ max(2, 원화의 1%)`일 때 fromQuote, 아니면 fromKrw (단위가 다른 CSV 보정). 하나만 있으면 그것, 둘 다 없으면 기본 환율
8. 결제수단 열이 없거나 인식 불가 → 항목명에 `현금` → CASH, `IC카드`/`교통카드` → IC, 그 외 CARD
9. 공동경비: `O, Y, YES, TRUE, 1, 예, 공동, V, ✓`
10. 카테고리 별칭: 항공권·비행기→항공, 숙박·호텔→숙소, 교통비→교통, 음식·식당·식사·카페→식비, 쇼핑비→쇼핑, 관광비·액티비티·입장료·투어→관광, 그 외 기타

**새 여행으로 가져오기** (`Repository.importAsNewTrip`): 이름 = 파일명(.csv 제거), 동행자 = `나` + CSV 결제자들, 통화 = 건수 많은 순(KRW는 마지막, 없으면 추가), 환율 = 통화별 마지막 행의 환율, 날짜 없음.
**기존 여행에 가져오기** (`importIntoTrip`): 동행자·통화 병합, 기존에 없는 통화만 환율 추가, `replace=true`면 기존 지출 삭제 후 삽입 (한 트랜잭션).

### 6.5 1/N 정산 (`Settler.settle`)
1. 공동경비(`shared`)의 `netKrw` 합 = `sharedTotal`
2. 각 지출의 `paidBy`(범위 밖이면 coerce)에 공동이면 `paid`, 아니면 `personal`로 누적
3. 1인 부담 = `floorDiv(sharedTotal, n)`, 나머지 `r`원은 **앞사람부터 1원씩** 더 부담 → 부담 합계 = 총액
4. `balance = paidShared − share` (+ 받을 돈 / − 보낼 돈)
5. 송금: 채권자·채무자를 금액 큰 순으로 정렬해 탐욕적으로 짝지음 (송금 횟수 최소화 근사)
6. `totalSpent = share + personal`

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

### 9.1 단위 테스트 (`CsvCodecTest`)
| 테스트 | 확인 내용 |
| --- | --- |
| `parsesGoogleSheetExport` | 시트 CSV 형식, 합계 행 4개 건너뜀, 여행준비=0, JPY 840→8.4, 환급, 현금/IC 추정, 음수 반품, 통화 순서 |
| `krwMatchesSheet` | 행별 원화·결산 원화가 시트 값과 동일 |
| `exportThenImportRoundTrips` | 쉼표·따옴표·줄바꿈 포함 셀, 공동경비, 결제자, 환율, 결제수단 왕복 |
| `decodesCp949` | 엑셀 한글 CSV |
| `settlesSharedExpenses` | 3명 정산, 송금 합계, 개인 지출 포함 총 사용액 |

규칙: `domain/` 로직을 고치면 테스트를 먼저 추가/수정한다.

### 9.2 실제 시트 데이터로 검증하기 (저장소에 넣지 않음)
구글 시트에서 `파일 > 다운로드 > CSV`로 받거나 Google Sheets API로 읽어 **저장소 밖 임시 폴더**에 CSV를 만든 뒤, 임시 테스트를 만들어 실행하고 지운다. 기대값은 시트 하단의 `▼ 통화별 금액`, `▼ 총금액 (원화)` 행과 `카테고리별 통계` 시트 값이다 (건너뜀 행 4개). 시트 위치는 사용자에게 묻는다.

### 9.3 폴더블 에뮬레이터 검증 절차
```bash
# 최초 1회 (이미 생성됨: AVD 이름 fold, 7.6in Foldable, API 35 arm64)
sdkmanager "emulator" "system-images;android-35;google_apis;arm64-v8a"
avdmanager create avd -n fold -k "system-images;android-35;google_apis;arm64-v8a" -d "7.6in Foldable"

# 실행 (창 없이)
$ANDROID_HOME/emulator/emulator -avd fold -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot &
adb wait-for-device; until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 3; done
adb install -r app/build/outputs/apk/release/app-release.apk
adb push 가계부.csv /sdcard/Download/
adb shell am start -n io.github.daioooor36.tripbook/.MainActivity

# 접힘 흉내: adb emu fold 는 이 AVD에서 화면 크기를 바꾸지 않았음 → 해상도·밀도로 흉내
adb shell wm size 1080x2520; adb shell wm density 420   # 폴드7 커버 화면 근사
adb shell wm size reset;     adb shell wm density reset  # 펼침(1768x2208)으로 복귀
adb exec-out screencap -p > shot.png
adb emu kill
```
UI 좌표 찾기: `adb shell uiautomator dump /sdcard/ui.xml` 후 `text`/`content-desc`/`bounds` 파싱. Compose의 `ExtendedFloatingActionButton` 라벨은 덤프에 안 잡힐 수 있어 스크린샷 좌표로 눌렀다.

확인한 시나리오: CSV로 새 여행 만들기(SAF 파일 선택) → 펼침 2분할 표시 → 지출 눌러 오른쪽 패널 편집 → 접힘 전환 시 전체 화면 폼으로 내용 유지 → 뒤로 → 접힌 가계부·통계 → 새 지출(¥1,000) 저장 후 총액이 8,400원 늘어남.

---

## 10. 배포·운영

- 버전 올리기: `app/build.gradle.kts`의 `versionCode`(+1)와 `versionName`
- 릴리스: `git tag v1.0.1 && git push origin v1.0.1` → Actions가 Releases에 APK 업로드
- 사용자 구글 드라이브 `TripBook APK` 폴더에 `TripBook-1.0.0.apk` 업로드됨. 새 버전도 같은 폴더에 올리면 됨
- 폰 설치: APK 열기 → '출처를 알 수 없는 앱' 허용. 같은 키로 서명했으므로 덮어쓰기 업데이트 가능(데이터 유지)
- 데이터 백업: 앱 안의 여행별 'CSV로 내보내기'. `allowBackup=true`라 안드로이드 자동 백업 대상이기도 함

---

## 11. 알려진 한계와 개선 후보 (우선순위 순)

2차 조사(2.1.1) 결과를 반영한 순서다.

1. **트리플 내보내기 파일 가져오기**: 트리플 앱 CSV, NOL에서 받은 .xlsx(여행별 시트 → 여행 여러 개 생성). 열 구성 확인을 위해 사용자 파일 샘플 필요. xlsx는 zip + XML이므로 `java.util.zip` + `XmlPullParser`로 Apache POI 없이 파싱 가능
2. **지출별 '나눌 사람' 지정**: 트리플처럼 결제자 + 사용자(누구를 위해 썼는지) 체크. 현재는 공동경비 = 전원 1/N뿐. `Expense`에 참여자 목록 필드 추가(DB v2 + Migration), `Settler`를 참여자 기준으로 변경, '내 비용만 보기'도 내 몫 기준으로
3. **정산 결과 공유**: `A → B 12,540원` 목록을 안드로이드 공유(카카오톡 등) 텍스트로 보내기
4. **실기기(폴드7) 미검증**: 600dp 기준, 커버 화면 키보드·인셋, 힌지 근처 배치 확인 필요
5. **동행자 중간 삭제 불가**: `paidBy`가 인덱스라서. 2번 작업 때 동행자를 id 기반으로 바꾸면 함께 해결
6. **실제 청구 원화 입력**: 카드 명세서 금액으로 원화를 덮어쓰기 (원화는 참고 금액이라는 후기 반영)
7. **영수증 사진 첨부**
8. **예산·초과 알림** (사용자가 1차에서 선택 안 함 → 요청 시)
9. Actions 액션 버전 갱신 (`setup-java@v5` 등, Node 24)
10. 공유·동기화 없음(트리플은 일행 초대). 현재는 CSV 주고받기로 대체. 서버가 필요해 우선순위 낮음
11. 카테고리 통계가 시트와 1원 차이 (반올림 시점 차이, 총액은 일치), 기본 오프라인 환율은 대략값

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

| 날짜 | 내용 |
| --- | --- |
| 2026-12-10 | 2차 조사: 트리플 종료(2026-11-03)·NOL 엑셀 다운로드·블로그 후기 반영, 개선 후보 재정렬 |
| 2026-12-10 | 트리플 가계부 조사, 프로젝트 생성, 전체 기능 구현, 단위 테스트, 폴더블 에뮬레이터 검증, GitHub 첫 푸시(`492a26b`), Secrets 등록, Actions 빌드 성공, 서명키·APK 구글 드라이브 백업, 이 문서 작성 |
