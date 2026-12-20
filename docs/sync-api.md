# 동기화 API

식단 앱은 **shared-ledger**(가계부)의 서버와 DB에 얹혀 동기화한다. 얹혀 있을 뿐 가계부의 계정·장부와는 상관없다. 서버 구현은 shared-ledger 레포의 `server/routes/meal.js`, `server/middleware/mealAuth.js`, `server/db/mealSchema.js`. 주고받는 모양은 이 문서가 기준이다 — 컬럼이 바뀌면 여기부터 고친다.

> together-ledger(옛 가계부)와 그 서버 `together-ledger-server`는 다른 것이다. 처음에 그쪽에 잘못 올렸다가 걷어냈다(2026-12-03).

- 서버: `https://shared-ledger-api.onrender.com` (무료 플랜이라 자고 있으면 첫 응답에 20~60초)
- 테이블: `meal_auth`, `meal_menus`, `meal_plans` (가계부 테이블과 한 DB를 쓰므로 `meal_` 접두어). 서버가 뜰 때 없으면 만든다
- 식단은 **한 벌**이다(한 집). 계정도 장부도 없다
- 이 서버의 다른 API는 JSON 키가 snake_case인데 `/api/meal`만 camelCase다(앱의 필드 이름 그대로)

## 인증: 동기화 비밀번호 + 별명

계정 로그인이 없다. 요청마다 헤더 두 개를 보낸다.

```
X-Meal-Password: <동기화 비밀번호>
X-Meal-Nick:     <폰 별명, encodeURIComponent>      예: %EA%B8%B0%ED%98%B8
```

- **비밀번호**는 서버에 bcrypt 해시로만 있다(`meal_auth` 한 줄). 코드·레포 어디에도 적지 않는다. 아직 등록된 게 없으면 **처음 온 비밀번호(8자 이상)가 그대로 등록**되고, 그 뒤로는 그 비밀번호만 통한다. 바꾸려면 DB에서 `meal_auth` 줄을 지우고 새 비밀번호로 한 번 요청한다
- **별명**(1~20자)은 누가 올렸는지 DB에 남기는 용도다(`updated_by` 컬럼). 앱 화면에는 쓰지 않는다
- 응답: 비밀번호 없음·틀림 401, 별명 없음 400, 같은 IP에서 10분 안에 10번 틀리면 429
- 앱은 설정 화면에서 별명과 비밀번호를 받는다. 비밀번호는 Android Keystore 키로 암호화해 저장한다(`data/sync/SyncSettings.kt`). 둘 다 넣기 전에는 동기화 없이 로컬로만 돈다

## POST /api/meal/push

기기의 PENDING 행을 올린다. 메뉴와 카드를 한 번에 보내도 된다(서버가 메뉴부터 처리).

```json
{
  "menus": [
    { "localId": 5, "serverId": "앱이 지은 uuid", "name": "삼겹살", "isOut": false, "localUpdatedAt": 1796262022307, "isDeleted": false }
  ],
  "plans": [
    { "localId": 6, "serverId": "앱이 지은 uuid", "menuServerId": "메뉴의 serverId", "menuLocalId": 5,
      "date": "2026-12-02", "slot": "DINNER", "ord": 0, "memo": null, "isOut": true,
      "localUpdatedAt": 1796262521090, "isDeleted": false }
  ]
}
```

- `serverId`: 처음 올리는 행이면 **앱이 uuid를 지어 로컬에 먼저 저장하고** 보낸다. 응답을 못 받아 같은 것을 다시 보내도 서버에 두 번 생기지 않는다(null로 보내면 서버가 짓지만 재전송에 약하다)
- 카드의 메뉴는 `menuServerId`와 `menuLocalId`(같은 요청의 `menus[].localId`)를 둘 다 보낸다. 같은 요청에서 메뉴의 serverId가 정해지면(아래 "같은 이름 메뉴"로 바뀔 수 있음) 서버는 그쪽을 쓴다
- `menus[].isOut`은 메뉴 기본값, `plans[].isOut`은 그 카드의 외식/집밥
- `plans[].menuServerId`가 null이면 **메모만 있는 카드**(메뉴 없음). 이때 `memo`는 비어 있으면 안 된다(서버가 rejected)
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
- 응답의 `serverId`가 보낸 것과 다를 수 있다(같은 이름 메뉴에 붙은 경우 등). 항상 응답 값을 저장. 그 `serverId`를 이미 가진 로컬 메뉴가 따로 있으면 둘을 합친다(카드를 옮기고 한쪽은 로컬에서만 지움)

## GET /api/meal/pull?since=<지난번 pull 응답의 syncedAt>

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

## 버그 리포트·요청

동기화와 같은 헤더(비밀번호 + 별명)를 쓴다. 테이블은 `meal_feedback`. 앱은 설정 화면에서 올리기만 하고, 읽고 처리 표시하는 것은 `tools/feedback.py`가 한다.

### POST /api/meal/feedback

```json
{ "id": "앱이 지은 uuid", "kind": "bug", "text": "무엇을 하다가 어떻게 됐는지", "appVersion": "1.6", "device": "SM-S911N · Android 16" }
```

- `kind`는 `bug` | `request`, `text`는 1~2000자. 어기면 400
- `id`가 이미 있으면 아무것도 바꾸지 않고 성공으로 답한다(재전송해도 한 줄). 그래서 앱은 글이 바뀌면 `id`를 새로 짓는다
- 올린 사람은 헤더의 별명으로 남는다. 응답: `{ "id": "..." }`

### GET /api/meal/feedback

아직 처리 안 한 것을 오래된 것부터. `?all=1`이면 처리한 것까지.

```json
{ "feedback": [ { "id": "uuid", "kind": "bug", "text": "...", "appVersion": "1.6", "device": "...", "nick": "기호",
                  "createdAt": 1797000000000, "doneAt": null, "doneNote": null } ] }
```

### POST /api/meal/feedback/:id/done

`{ "note": "어떻게 처리했는지 한 줄" }` → `doneAt`·`doneNote`를 찍고 그 리포트를 돌려준다. 없는 id면 404.
