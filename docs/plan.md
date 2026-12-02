# meal-plan 거시 계획

## 1. 기술 스택

| 계층 | 선택 |
|---|---|
| 언어 | Kotlin 2.3.10 |
| UI | Jetpack Compose + Material3 (BOM 2026.02.00) |
| 아키텍처 | MVVM (ViewModel + StateFlow, Repository 최소) |
| DB | Room 2.8.4 (암호화 없음) |
| DI | Hilt 2.59.2 |
| 내비게이션 | Navigation3 1.0.1, 하단 탭 4개 |
| HTTP | Retrofit + Gson (ledger와 동일) |
| 설정 저장 | DataStore Preferences (ledger `SyncSettingsRepository` 이식) |
| 빌드 | AGP 9.0.1, Gradle 9.3.1, KSP 2.3.6, compileSdk 36. `google()` 대신 aliyun 미러 (이 PC는 dl.google.com 차단) |
| 패키지명 | `com.yoshi0311.mealplan` |
| 앱 표시 이름 | 식단 (미정) |
| 서버 | together-ledger-server (Express + Neon PostgreSQL, Render). 별도 레포 `yoshi8867/together-ledger-server` |

---

## 2. 화면

| ID | 화면 | 설명 |
|---|---|---|
| S1 | CalendarScreen | 메인. `VerticalPager`(페이지 높이 = 화면 절반)로 주 단위 스냅, 7열 × 점심/저녁 칸. FAB "뭐 먹지?". 상단 "오늘" |
| S2 | MenusScreen | 메뉴 pool 목록·검색·수정·삭제·신규 등록 |
| S3 | StatsScreen | 월 선택, 외식/집밥 횟수, 메뉴별 TOP |
| S4 | SettingsScreen | 동기화 계정·지금 동기화·마지막 동기화, "빈 칸 먼저 채우기" 토글 |

오버레이:

| 종류 | 설명 |
|---|---|
| DaySheet | `ModalBottomSheet`. 그날 점심/저녁 칸 + 자동완성 띠 + 입력 행. 카드 탭 수정, 롱탭 드래그 |
| DragOverlay | 메인 롱탭 드래그 중 고스트 카드 + 상단 안내 띠 + 되돌리기 |

하단 탭: 달력(S1) · 메뉴(S2) · 통계(S3) · 설정(S4). NavKey 4개, 뒤로가기는 달력으로.

---

## 3. 데이터

### 3.1 Room

```
menus
  id            Int PK auto
  name          String            -- 유일(대소문자 무시)
  isOut         Boolean           -- 외식 true / 집밥 false
  serverId      String?           -- uuid
  syncStatus    String            -- PENDING | SYNCED
  localUpdatedAt Long
  isDeleted     Boolean

plans
  id            Int PK auto
  date          String            -- "yyyy-MM-dd"
  slot          String            -- LUNCH | DINNER
  menuId        Int  FK menus.id
  ord           Int               -- 같은 (date, slot) 안 순서
  serverId      String?
  syncStatus    String
  localUpdatedAt Long
  isDeleted     Boolean
  index(date), index(menuId)
```

- 삭제는 모두 soft delete(isDeleted=true, PENDING). 조회는 `isDeleted = 0`만.
- "먹은 횟수" = `plans.date < today` 인 카드 수. 마지막 먹은 날 = 그중 max(date).
- 2주 안 먹음 = 마지막 먹은 날이 없거나 오늘 − 14일 이전.

### 3.2 서버 (PostgreSQL)

```sql
CREATE TABLE IF NOT EXISTS menus (
  id TEXT PRIMARY KEY, sync_id TEXT NOT NULL, name TEXT NOT NULL,
  is_out INTEGER NOT NULL DEFAULT 0, updated_at BIGINT NOT NULL, is_deleted INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS plans (
  id TEXT PRIMARY KEY, sync_id TEXT NOT NULL, menu_server_id TEXT,
  date TEXT NOT NULL, slot TEXT NOT NULL, ord INTEGER NOT NULL DEFAULT 0,
  updated_at BIGINT NOT NULL, is_deleted INTEGER NOT NULL DEFAULT 0);
```

서버 시작 시 위 두 문장 실행(기존 users/devices/categories/transactions는 그대로).

### 3.3 엔드포인트

기존: `POST /auth/register`, `POST /auth/login`, `GET /health`.

추가:

| 메서드 | 경로 | 설명 |
|---|---|---|
| POST | `/meal/push` | body `{menus:[...], plans:[...]}`. 항목마다 `{localId, serverId, ..., localUpdatedAt, isDeleted}`. 응답 `{syncedAt, menus:[{localId, serverId, status, serverData?}], plans:[...]}`. status = created / updated / conflict_server_wins. 서버 `updated_at`이 더 크면 서버 승 |
| GET | `/meal/pull?since=` | `updated_at > since` 인 menus·plans 전부 |

`sync.js`를 복사해 테이블·컬럼만 바꾼 `meal.js`. menus 먼저 처리해 plans의 `menuServerId`를 채운다(ledger의 categories → transactions와 동일).

---

## 4. 흐름

### 4.1 카드 추가
1. 칸 탭 → DaySheet(date). 입력 포커스.
2. 입력마다 `menus` 에서 `name LIKE %q%` → 칩. 칩 탭 → 이름·외식 채움.
3. 추가 → menus upsert(없으면 PENDING 신규) → plans insert. slot = 설정이 "빈 칸 먼저"이면 점심 비었을 때 LUNCH, 아니면 DINNER. ord = 그 칸 max+1.
4. 쓰기 후 SyncManager.requestSync()(디바운스 3초).

### 4.2 옮기기
- 메인: `detectDragGesturesAfterLongPress`. 칸마다 `onGloballyPositioned`로 bounds를 Map에 기록. 드래그 좌표 → 칸 → 카드 중점 비교로 삽입 index. 놓으면 (date, slot, ord) 갱신 + 원래 칸·목적 칸 renumber. 되돌리기 = 직전 스냅샷 복원(메모리).
- 시트: 같은 로직, 대상은 두 칸.
- 드래그 중 VerticalPager `userScrollEnabled = false`.

### 4.3 동기화 (ledger 이식)
- `SyncApiService`(Retrofit) · `SyncManager` · `SyncSettingsRepository`를 ledger에서 복사, 모델만 menus/plans로.
- 순서: PENDING menus push → serverId 매핑 → PENDING plans push → pull(since lastSyncedAt) → 로컬 upsert(serverId 기준) → lastSyncedAt 저장.
- 트리거: 앱 시작, ON_RESUME, 쓰기 후 디바운스, 설정의 "지금 동기화".

### 4.4 주 단위 스냅
- `VerticalPager(state, pageSize = PageSize { availableSpace / 2 })`, 페이지 = 주. 초기 페이지 = 이번 주(과거 52주 ~ 미래 52주 중 가운데).
- 각 페이지 = 주 라벨(이번 주/다음 주/지난 주/N월 N주 + 날짜 범위) + `Column`(7칸 헤더, 점심 7칸, 저녁 7칸, 두 줄은 weight 1).

---

## 5. 패키지 구조

```
com.yoshi0311.mealplan
  data/            Menu, Plan, MenuDao, PlanDao, AppDatabase, MealRepository
  data/sync/       SyncApiService, SyncManager, SyncSettingsRepository, SyncStatus
  data/di/         DatabaseModule, SyncModule
  ui/calendar/     CalendarScreen, WeekPage, DayCell, DragState, CalendarViewModel
  ui/day/          DaySheet, DaySheetViewModel
  ui/menus/        MenusScreen, MenusViewModel
  ui/stats/        StatsScreen, StatsViewModel
  ui/settings/     SettingsScreen, SettingsViewModel
  ui/              Navigation(NavDisplay + 하단 탭), theme/
```

---

## 6. 위험·결정

- 7열 48dp 칸에서 11sp 두 줄이 한계. 세 글자 넘는 이름은 줄바꿈이 잦음. 시안으로 확인함.
- Compose 드래그는 LazyColumn 밖(일반 Column)이어서 단순. 카드 수가 하루 수 장이라 성능 문제 없음.
- 서버 `sync.js`가 테이블마다 복붙 구조라 `meal.js`도 복붙. 공통화는 하지 않는다(ponytail).
- 추가 위치 기본값은 사용자 결정 대기. 토글만 두고 기본 "맨 끝".
