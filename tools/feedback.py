"""앱에서 보낸 버그 리포트·요청을 읽고, 처리한 것에 표시한다. (서버 쪽: shared-ledger 레포 server/routes/meal.js)

    python tools/feedback.py                    아직 처리 안 한 것
    python tools/feedback.py all                처리한 것까지 전부
    python tools/feedback.py done <id> "한 줄"   처리했다고 찍는다(id 는 앞 몇 글자만 줘도 된다)

동기화 비밀번호는 저장소 밖에서만 읽는다: 환경변수 MEAL_SYNC_PASSWORD, 없으면 ~/.gradle/gradle.properties 의
    mealSyncPassword=<앱 설정 화면에 넣은 그 동기화 비밀번호>
"""
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE = "https://shared-ledger-api.onrender.com/api/meal/feedback"
NICK = "개발"   # 서버는 별명을 요구한다. 리포트를 읽는 쪽 표시


def password():
    pw = os.environ.get("MEAL_SYNC_PASSWORD")
    f = Path.home() / ".gradle" / "gradle.properties"
    if not pw and f.is_file():
        for line in f.read_text(encoding="utf-8").splitlines():
            if line.startswith("mealSyncPassword="):
                pw = line.split("=", 1)[1].strip()
    if not pw:
        sys.exit("동기화 비밀번호가 없습니다: MEAL_SYNC_PASSWORD 또는 ~/.gradle/gradle.properties 의 mealSyncPassword")
    return pw


def call(method, path="", body=None):
    req = urllib.request.Request(BASE + path, method=method, data=json.dumps(body).encode() if body is not None else None,
                                 headers={"X-Meal-Password": password(), "X-Meal-Nick": urllib.parse.quote(NICK),
                                          "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=120) as r:   # 무료 서버가 자고 있으면 한참 걸린다
            return json.load(r)
    except urllib.error.HTTPError as e:
        sys.exit(f"서버 {e.code}: {e.read().decode('utf-8', 'replace')}")


def show(items):
    if not items:
        print("없음")
    for f in items:
        when = time.strftime("%Y-%m-%d %H:%M", time.localtime(f["createdAt"] / 1000))
        kind = "버그" if f["kind"] == "bug" else "요청"
        print(f"[{f['id'][:8]}] {kind} · {f['nick']} · {when} · 판 {f['appVersion']} · {f['device']}")
        if f["doneAt"]:
            print(f"  처리함: {f['doneNote'] or ''}")
        for line in f["text"].splitlines():
            print("  " + line)
        print()


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    a = sys.argv[1:]
    if a[:1] == ["done"] and len(a) == 3:
        hits = [f for f in call("GET", "?all=1")["feedback"] if f["id"].startswith(a[1])]
        if len(hits) != 1:
            sys.exit(f"id '{a[1]}' 에 맞는 것이 {len(hits)}개입니다")
        show([call("POST", f"/{hits[0]['id']}/done", {"note": a[2]})])
    elif a in ([], ["all"]):
        show(call("GET", "?all=1" if a else "")["feedback"])
    else:
        sys.exit(__doc__)
