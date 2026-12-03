# 동기화 API

식단 앱은 **shared-ledger**(가계부)의 서버에 얹혀 동기화한다. 서버 구현은 shared-ledger 레포의 `server/routes/meal.js`, `server/db/mealSchema.js`. 주고받는 모양은 이 문서가 기준이다 — 컬럼이 바뀌면 여기부터 고친다.

> together-ledger(옛 가계부)와 그 서버 `together-ledger-server`는 다른 것이다. 처음에 그쪽에 잘못 올렸다가 걷어냈다(2026-12-03).

- 서버: `https://shared-ledger-api.onrender.com` (무료 플랜이라 자고 있으면 첫 응답에 20~60초)
- 계정: 가계부와 **같은 계정**(이메일 / 구글 / 네이버). 식단 전용 가입 절차는 없다
- 범위: 식단은 **장부(ledger)에 딸린다**. 그 장부의 소유자와 공유받은 사람이 같은 식단을 본다. 권한도 장부 권한 그대로 — 보기 권한이면 pull만, 편집 권한·소유자면 push도
- 테이블: `meal_menus`, `meal_plans` (가계부 테이블과 한 DB를 쓰므로 `meal_` 접두어). 서버가 뜰 때 없으면 만든다
- 이 서버의 다른 API는 JSON 키가 snake_case인데 `/api/meal`만 camelCase다(앱의 필드 이름 그대로)

## 로그인과 장부 고르기

가계부 서버의 것을 그대로 쓴다. 자세한 것은 shared-ledger 레포 `server/routes/auth.js`, `server/controllers/authController.js`.

```
POST /api/auth/oauth/naver   { access_token: <네이버 SDK가 준 토큰> }   → { access_token, refresh_token, ledger_id }
POST /api/auth/oauth/google  (구글 ID 토큰)                              → 같은 모양
POST /api/auth/login         { email, password }                        → 같은 모양 + user
POST /api/auth/refresh       { refresh_token }                          → { access_token, refresh_token }
```

- `access_token`은 7일, `refresh_token`은 30일. 이후 요청마다 `Authorization: Bearer <access_token>`. 401이면 refresh, 그것도 401이면 다시 로그인
- 네이버 로그인은 앱에 네이버 로그인 SDK를 붙여 토큰을 받아야 한다(가계부 앱의 `auth/NaverSignInHelper.kt` 참고). 네이버 개발자센터에 식단 앱의 패키지명도 등록해야 한다
- 어느 장부의 식단인지: `GET /api/ledgers`(내 장부) + `GET /api/ledgers/shared`(공유받은 장부)에서 고른다. 로그인 응답의 `ledger_id`는 **자기 소유 장부**라서, 배우자 장부를 공유받아 쓰는 쪽은 그 값이 아니라 공유받은 장부의 id를 써야 두 폰이 같은 식단을 본다

아래 경로의 `:ledgerId`가 그 장부 id다. 권한이 없으면 403.

## POST /api/meal/:ledgerId/push

기기의 PENDING 행을 올린다. 메뉴와 카드를 한 번에 보내도 된다(서버가 메뉴부터 처리).

```json
{
  "menus": [
    { "localId": 5, "serverId": null, "name": "삼겹살", "isOut": false, "localUpdatedAt": 1796262022307, "isDeleted": false }
  ],
  "plans": [
    { "localId": 6, "serverId": null, "menuServerId": null, "menuLocalId": 5,
      "date": "2026-12-02", "slot": "DINNER", "ord": 0, "memo": null, "isOut": true,
      "localUpdatedAt": 1796262521090, "isDeleted": false }
  ]
}
```

- `serverId`: 아직 올린 적 없으면 null
- 카드의 메뉴는 `menuServerId`로 가리킨다. 메뉴도 이번에 처음 올리는 거라 아직 모르면 `menuLocalId`(같은 요청의 `menus[].localId`)로 가리키면 서버가 이어 준다
- `menus[].isOut`은 메뉴 기본값, `plans[].isOut`은 그 카드의 외식/집밥
- `slot`은 `LUNCH` | `DINNER`, `date`는 `yyyy-MM-dd`

응답:

```json
{
  "syncedAt": 1796266086948,
  "menus": [ { "localId": 5, "serverId": "uuid", "status": "created" } ],
  "plans": [ { "localId": 6, "serverId": "uuid", "status": "created" } ]
}
```

| status | 뜻 | 기기가 할 일 |
|---|---|---|
| `created` / `updated` | 반영됨 | `serverId` 저장, SYNCED로 |
| `conflict_server_wins` | 서버 것이 더 최신(또는 같은 이름 메뉴가 이미 있음). `serverData`에 서버 값 | `serverId` 저장, 로컬을 `serverData`로 덮고 SYNCED로 |
| `rejected` | 이름이 비었거나 날짜·끼니·메뉴가 잘못됨 | 그대로 둠(버그이므로 로그) |

- 충돌 판정: 서버 행의 `updatedAt` > 기기의 `localUpdatedAt` 이면 서버 승
- **같은 이름 메뉴**: 두 폰이 각자 "삼겹살"을 새로 등록해 올리면, 나중에 올린 쪽은 `conflict_server_wins`와 함께 먼저 있던 메뉴의 `serverId`를 받는다(대소문자 무시). 기기는 자기 메뉴를 그 `serverId`에 붙이면 된다
- 응답의 `serverId`가 보낸 것과 다를 수 있다(장부를 바꿔 붙인 기기). 항상 응답 값을 저장

## GET /api/meal/:ledgerId/pull?since=<지난번 pull 응답의 syncedAt>

그 뒤로 서버가 받은 변경을 내려준다. 처음이면 `since=0`.

```json
{
  "syncedAt": 1796266087000,
  "menus": [ { "serverId": "uuid", "name": "삼겹살", "isOut": false, "updatedAt": 1796262022307, "isDeleted": false } ],
  "plans": [ { "serverId": "uuid", "menuServerId": "uuid", "date": "2026-12-02", "slot": "DINNER", "ord": 0,
               "memo": null, "isOut": true, "updatedAt": 1796262521090, "isDeleted": false } ]
}
```

- 기준은 **서버가 받은 시각**이다(기기에서 고친 시각이 아님). 오프라인에서 한참 전에 고친 것이나 시계가 틀린 폰의 변경도 빠지지 않는다
- 자기가 방금 올린 것도 다시 내려온다. 경계의 같은 밀리초 행은 두 번 올 수 있다 → 받는 쪽은 `serverId`로 찾아 덮어쓰면 된다
- 받은 행 적용: `serverId`로 로컬 행을 찾아, 로컬이 PENDING이고 `localUpdatedAt`이 더 크면 건너뛰고(곧 push됨), 아니면 덮어쓴다. 메뉴는 `serverId`로 못 찾으면 **같은 이름의 로컬 메뉴**에 붙인다. 카드는 `menuServerId`로 로컬 메뉴를 찾는다 → 메뉴부터 적용
- 다음 pull의 `since`는 이 응답의 `syncedAt`

## 순서

push → pull. (메뉴 → 카드 순서는 서버와 적용 로직이 지킨다)
