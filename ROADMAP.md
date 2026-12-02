# meal-plan ROADMAP

## 개요
부부 공용 식단 계획 앱. 7열 × (점심 칸·저녁 칸) 격자에 메뉴 카드를 꽂고, 롱탭으로 옮기고, 자동완성·제안으로 고르고, together-ledger 서버로 두 폰을 동기화한다.

## 참조
- 요구사항: docs/req.md
- 계획: docs/plan.md
- 시안: https://claude.ai/artifact/NTXwcNYk79VtCXEjV55cMS

## 규칙
- `[ ]` 미착수 / `[~]` 진행 중 / `[x]` 기기에서 확인 완료
- 항목 하나 = 폰에 설치해 확인할 수 있는 크기. 완료 시 commit + push.

---

## 작업

### 초기 세팅
- [~] 1. architecture-templates `base` clone + `customizer.sh com.yoshi0311.mealplan Menu MealPlan`. 검증된 버전 조합(AGP 9.0.1 · Kotlin 2.3.10 · KSP 2.3.6 · Gradle 9.3.1 · BOM 2026.02.00 · compileSdk 36) + aliyun 미러로 교체, CLI 빌드 성공. GitHub `yoshi8867/meal-plan` 생성·push. 폰에 템플릿 앱 설치 확인

### 데이터
- [~] 2. Room: `Menu`, `Plan` 엔티티(동기화 컬럼 포함) + `MenuDao`/`PlanDao` + `AppDatabase` + Hilt 모듈. 템플릿의 Menu 예제 코드 제거. 빈 앱 실행 확인

### 메인 격자
- [~] 3. CalendarScreen: `VerticalPager`(페이지 높이 절반) 주 단위 스냅, 페이지마다 주 라벨 + 7칸 헤더 + 점심 7칸 + 저녁 7칸. 오늘 강조·지난 날 흐림, 상단 "오늘" 버튼. 카드 렌더(이름만, 외식/집밥 글자색, 두 줄 말줄임). 하단 탭 4개 뼈대(달력·메뉴·통계·설정, 나머지는 placeholder)

### 입력 시트
- [~] 4. DaySheet: 칸 탭 → `ModalBottomSheet`. 위에 그날 점심/저녁 칸, 아래에 입력창 · 외식/집밥 토글 · 추가. 추가 = menus upsert + plans insert(맨 끝 규칙). 키보드 올라온 상태에서 시트가 가려지지 않는지 확인
- [~] 5. 자동완성 띠: 입력 글자 포함 메뉴 칩(외식/집밥 · 마지막 먹은 날 · 횟수), "새로 등록" 칩, 칩 선택 시 외식/집밥 자동 세팅
- [~] 6. 시트 안 수정: 카드 탭 → 입력창에 이름, 저장/삭제/수정 취소 칩. 롱탭 드래그로 점심↔저녁 이동·순서 변경(삽입 위치선)

### 옮기기
- [~] 7. 메인 롱탭 드래그: 고스트 카드, 대상 칸 강조 + 삽입 위치선, 상단 안내 띠("토 6일 · 저녁 2번째"), 원래 칸 안 재배치 포함. 놓으면 "옮겼습니다 · 되돌리기" 2.5초. 드래그 중 페이저 스크롤 잠금

### 제안
- [~] 8. 빈 입력창 띠: 하나 뽑기(2주 안 먹은 것 우선 무작위) · 2주 안 먹은 것 목록 · 외식만/집밥만 필터. FAB "뭐 먹지?" → 오늘 시트 + 뽑기

### 메뉴 · 통계
- [~] 9. MenusScreen: 전체 목록(횟수·마지막 먹은 날), 검색, 외식/집밥 토글, 이름 수정, 삭제(soft), 신규 등록
- [~] 10. StatsScreen: 월 선택, 외식/집밥 횟수, 메뉴별 횟수 TOP 10. 오늘 이전 카드만 집계

### 동기화
- [ ] 11. 서버(together-ledger-server 레포): `menus`/`plans` 테이블 `CREATE TABLE IF NOT EXISTS` 시작 시 실행, `routes/meal.js`(`/meal/push`, `/meal/pull`) 추가, Render 배포 후 `/health`와 curl로 push/pull 확인
- [ ] 12. 앱 동기화: ledger의 `SyncApiService`/`SyncManager`/`SyncSettingsRepository` 이식(menus → plans 순). SettingsScreen에 계정 등록/로그인·지금 동기화·마지막 동기화. 트리거: 앱 시작·ON_RESUME·쓰기 후 3초 디바운스. 두 폰에서 양방향 확인

### 마무리
- [~] 13. 앱 이름·아이콘, 빈 상태 문구, 설정의 "빈 칸 먼저 채우기" 토글(완료), 지난 주/다음 주/N월 N주 라벨 점검

### 메모
- [~] 14. 카드 메모: 입력 행 = [외식/집밥] [메뉴 입력] [메모 버튼] [추가]. 메모 버튼 → 아래에 메모 입력창 하나 더. 메모는 메뉴가 아니라 **메뉴 인스턴스(Plan 카드)**에 귀속 → 다른 날짜·영역으로 옮기면 따라감. `plans.memo` 컬럼(마이그레이션 1→2). 메인 카드엔 메뉴명 끝에 작은 점으로 표시, 시트 카드엔 메모 글 한 줄. 수정 진입 시 메모 채워져 열림

---

### 보류
- 즐겨찾기, 사진, 가격
- 끼니 추가(아침·간식·야식)
- 추가 위치 기본값(맨 끝 vs 빈 칸 먼저) 결정
