# 동기화 API

식단 앱은 **together-ledger-server**(가계부 서버)에 얹혀 동기화한다. 서버 구현은 그 레포의 `src/routes/meal.js`, `src/mealSchema.js`. 주고받는 모양은 이 문서가 기준이다 — 컬럼이 바뀌면 여기부터 고친다.

- 서버: `https://together-ledger-server.onrender.com` (무료 플랜이라 자고 있으면 첫 응답에 20~60초)
- 계정: 가계부와 **같은 계정**을 쓴다. 한 계정(syncId) = 한 집. 식단 전용 가입 절차는 없다
- 테이블: `meal_menus`, `meal_plans` (가계부 테이블과 한 DB를 쓰므로 `meal_` 접두어). 서버가 뜰 때 없으면 만든다

## 로그인

가계부 서버의 것을 그대로 쓴다.

```
POST /auth/login     { syncId, password, androidId, deviceName? }  → { token }
POST /auth/register  { syncId(6자 이상), password(4자 이상), androidId, deviceName? }  → { token }
```

`token`은 30일짜리 JWT. 이후 요청마다 `Authorization: Bearer <token>`. 401이 오면 다시 로그인.

## POST /meal/push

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
- 응답의 `serverId`가 보낸 것과 다를 수 있다(계정을 바꿔 로그인한 기기). 항상 응답 값을 저장

## GET /meal/pull?since=<지난번 pull 응답의 syncedAt>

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
