"""앱 릴리스: 판 올리기 → 빌드 → 키 회전 서명 → (폰에서 업데이트 확인) → GitHub Releases 에 올리기.

    python tools/release.py build "고친 것 한 줄"
        깨끗한 main 에서 판 번호를 올려 커밋하고, 서명한 APK 와 update.json 을 release/ 에 만든다(밀지 않는다).
    → 이전 판이 깔린 폰에 `adb install -r release/<apk>` 로 덮어 깔아 자료·설정·로그인이 그대로인지 확인
    python tools/release.py publish "확인 결과 한 줄"
        태그를 달아 밀고, APK·update.json 을 GitHub Releases 에 올린다. 확인 결과는 릴리스 노트에 적힌다.

서명 키·계보 파일·비밀번호는 저장소 밖 ~/.gradle/gradle.properties 에서만 읽는다:
    appReleaseStore=<새 키 .jks 절대 경로>
    appReleaseKeyAlias=<별칭>
    appReleaseStorePassword=<비밀번호>
    appReleaseKeyPassword=<비밀번호>
    appReleaseLineage=<apksigner rotate 로 만든 계보 파일 절대 경로>
비밀번호는 명령줄에 싣지 않고 환경변수로 apksigner 에 넘긴다(작업 관리자·로그에 남지 않게).

처음 한 번(사람이 직접, 저장소 밖 폴더에서. 뭐먹·공유가계부는 옛 키가 같아 키·계보 하나를 같이 쓸 수 있다):
    keytool -genkeypair -keystore D:/keys/app-release.jks -alias release -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=yoshi0311"
    apksigner rotate --out D:/keys/app-release.lineage
        --old-signer --ks %USERPROFILE%/.android/debug.keystore --ks-key-alias androiddebugkey --ks-pass pass:android --set-rollback false
        --new-signer --ks D:/keys/app-release.jks --ks-key-alias release
    apksigner lineage --in D:/keys/app-release.lineage --print-certs -v   → Signer #1 의 rollback 이 false 인지, Signer #2 의 SHA-256 지문
    그 지문(소문자, 콜론 없이)을 gradle.properties 의 appReleaseCert 에 넣고 커밋. 키·계보 파일은 따로 백업(잃으면 다시는 업데이트 못 한다).

옛 키 = 지금 폰에 깔린 앱을 서명한 ~/.android/debug.keystore. 안드로이드 8.x(API 26·27)용 v1/v2 서명에만 쓰이고,
안드로이드 9 이상은 v3 계보를 따라 새 키를 본다. 계보에서 옛 키의 롤백 권한을 빼 두었으므로
옛 키만으로 서명한 APK(디버그 빌드 등)는 업데이트로 받아들여지지 않는다 — 그래서 디버그는 ".debug" 로 따로 깔린다.
"""
import hashlib
import json
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PROPS = ROOT / "gradle.properties"
OUT = ROOT / "release"   # .gitignore 에 들어 있다
OLD_KEY = Path.home() / ".android" / "debug.keystore"
BRANCH = "main"
MESSAGE = ROOT / "tools" / "update-message.txt"   # 달력 업데이트 단추 옆 말풍선에 띄우는 말(한 줄)
MESSAGE_MAX = 40   # Updater.kt 의 MESSAGE_MAX 와 같게
NEED = ("appReleaseStore", "appReleaseKeyAlias", "appReleaseStorePassword", "appReleaseKeyPassword", "appReleaseLineage")


def die(msg):
    sys.exit("릴리스 멈춤: " + msg)


def run(*cmd, env=None, out=False):
    r = subprocess.run(cmd, cwd=ROOT, env=env, text=True, encoding="utf-8", errors="replace", capture_output=out)
    if r.returncode:
        die(f"{Path(cmd[0]).name} 실패 ({r.returncode})" + (f"\n{r.stdout}{r.stderr}" if out else ""))
    return r.stdout + r.stderr if out else None


def props(path):
    d = {}
    if path.is_file():
        for line in path.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                k, v = line.split("=", 1)
                d[k.strip()] = v.strip()
    return d


def sdk_tool(name):
    sdk = os.environ.get("ANDROID_HOME") or props(ROOT / "local.properties").get("sdk.dir", "").replace("\\:", ":").replace("\\\\", "\\")
    tools = sorted((Path(sdk) / "build-tools").glob("*"), key=lambda p: [int(x) for x in re.findall(r"\d+", p.name)])
    if not tools:
        die("Android SDK build-tools 를 못 찾았습니다(ANDROID_HOME 또는 local.properties 의 sdk.dir)")
    return str(tools[-1] / (name + (".bat" if os.name == "nt" else "")))


def clean_main():
    if run("git", "status", "--porcelain", out=True).strip():
        die("커밋하지 않은 변경이 있습니다")
    if run("git", "rev-parse", "--abbrev-ref", "HEAD", out=True).strip() != BRANCH:
        die(f"{BRANCH} 에서만 릴리스합니다")


def signed_cert(signer, apk):
    """APK 의 지금(맨 끝) 서명 인증서 SHA-256. 안드로이드 9+ 기준으로 본다"""
    text = run(signer, "verify", "-v", "--print-certs", "--min-sdk-version", "28", str(apk), out=True)
    certs = re.findall(r"certificate SHA-256 digest: ([0-9a-f]{64})", text)
    if not certs:
        die("서명 인증서를 읽지 못했습니다\n" + text)
    return certs[-1]


def update_message():
    """말풍선 문구. 릴리스마다 바꿀 수 있고, 안 바꾸면 지난번 것이 그대로 나간다"""
    lines = [x.strip() for x in MESSAGE.read_text(encoding="utf-8").splitlines() if x.strip()] if MESSAGE.is_file() else []
    if len(lines) != 1 or len(lines[0]) > MESSAGE_MAX:
        die(f"{MESSAGE.relative_to(ROOT)} 에 업데이트 알림 문구를 한 줄({MESSAGE_MAX}자 이하)로 적어 주세요")
    return lines[0]


def build(notes):
    message = update_message()
    p = props(PROPS)
    cert = p.get("appReleaseCert", "").lower()
    if not re.fullmatch(r"[0-9a-f]{64}", cert):
        die("gradle.properties 의 appReleaseCert 에 새 키 인증서 SHA-256 지문(소문자, 콜론 없이)을 먼저 넣어 주세요")
    key = props(Path.home() / ".gradle" / "gradle.properties")
    missing = [k for k in NEED if not key.get(k)]
    if missing:
        die("~/.gradle/gradle.properties 에 없음: " + ", ".join(missing))
    for k in ("appReleaseStore", "appReleaseLineage"):
        f = Path(key[k]).resolve()
        if not f.is_file():
            die(f"{k} 파일이 없습니다")
        if ROOT in f.parents:
            die(f"{k} 가 저장소 안에 있습니다 — 저장소 밖으로 옮겨 주세요")
    if not OLD_KEY.is_file():
        die(f"옛 키가 없습니다: {OLD_KEY} — 지금 폰의 앱을 서명한 그 키여야 합니다")
    clean_main()

    # 1) 판 올리기 + 커밋(밀기는 publish 에서)
    text = PROPS.read_text(encoding="utf-8")
    code = int(re.search(r"^appVersionCode=(\d+)$", text, re.M).group(1)) + 1
    name = f"1.{code}"
    text = re.sub(r"^appVersionCode=\d+$", f"appVersionCode={code}", text, flags=re.M)
    text = re.sub(r"^appVersionName=.*$", f"appVersionName={name}", text, flags=re.M)
    PROPS.write_text(text, encoding="utf-8")
    run("git", "commit", "-q", "-m", f"릴리스 v{code}: {notes}", "--", "gradle.properties")

    # 2) 빌드(서명하지 않은 APK)
    # 저장소가 막힌 PC 에서는 RELEASE_GRADLE_ARGS="--init-script <미러 스크립트>" 처럼 Gradle 인자를 더 줄 수 있다
    extra = os.environ.get("RELEASE_GRADLE_ARGS", "").split()
    run(str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")), *extra, "--no-configuration-cache", "clean", "assembleRelease")
    unsigned = ROOT / "app/build/outputs/apk/release/app-release-unsigned.apk"
    if not unsigned.is_file():
        die("서명 전 APK 가 없습니다: " + str(unsigned))

    # 3) 키 회전 서명: 옛 키(debug) → 새 키, 안드로이드 9(API 28)부터 새 키
    OUT.mkdir(exist_ok=True)
    for f in OUT.glob("*"):
        f.unlink()
    apk = OUT / f"{ROOT.name}-{code}.apk"
    env = dict(os.environ, APP_KS_PASS=key["appReleaseStorePassword"], APP_KEY_PASS=key["appReleaseKeyPassword"])
    signer = sdk_tool("apksigner")
    log = run(signer, "sign",
              "--ks", str(OLD_KEY), "--ks-key-alias", "androiddebugkey", "--ks-pass", "pass:android", "--key-pass", "pass:android",
              "--next-signer",
              "--ks", key["appReleaseStore"], "--ks-key-alias", key["appReleaseKeyAlias"],
              "--ks-pass", "env:APP_KS_PASS", "--key-pass", "env:APP_KEY_PASS",
              "--lineage", key["appReleaseLineage"],
              "--rotation-min-sdk-version", "28",
              "--out", str(apk), str(unsigned), env=env, out=True)
    # apksigner.bat 은 예외로 멈춰도 0 을 돌려준다 — 결과를 직접 본다
    if not apk.is_file() or "Exception" in log:
        die("서명 실패(계보의 첫 키가 ~/.android/debug.keystore 와 같은지 확인)\n" + log)
    now = signed_cert(signer, apk)
    if now != cert:
        apk.unlink()
        die(f"서명한 인증서({now})가 appReleaseCert 와 다릅니다 — 앱이 이 APK 를 거부합니다")
    lineage = run(signer, "lineage", "--in", str(apk), "--print-certs", "-v", out=True)
    rollback = re.findall(r"Has rollback capability\s*: (true|false)", lineage)
    if len(rollback) < 2 or rollback[0] != "false":
        apk.unlink()
        die("계보에서 옛 키(debug)의 롤백 권한이 켜져 있습니다 — rotate 때 옛 키에 --set-rollback false 를 주고 다시 만들어 주세요\n" + lineage)

    # 4) 확인 값 + update.json
    sha = hashlib.sha256(apk.read_bytes()).hexdigest()
    (OUT / "update.json").write_text(json.dumps({"versionCode": code, "versionName": name, "apk": apk.name, "sha256": sha, "notes": notes,
                                                 "size": apk.stat().st_size, "message": message},
                                                ensure_ascii=False), encoding="utf-8")
    last = run("git", "log", "-1", "--format=%cs", "--", str(MESSAGE), out=True).strip()
    print(f"만듦: {apk}\n  sha256={sha}\n  업데이트 알림 문구: {message}  (마지막으로 바꾼 날 {last})\n다음: 이전 판이 깔린 폰에 adb install -r \"{apk}\" → 자료·설정·로그인 확인 → "
          f'python tools/release.py publish "확인 결과 한 줄"')


def publish(checked):
    info_file = OUT / "update.json"
    if not info_file.is_file():
        die("release/update.json 이 없습니다 — build 를 먼저")
    info = json.loads(info_file.read_text(encoding="utf-8"))
    code, apk = info["versionCode"], OUT / info["apk"]
    if not apk.is_file() or hashlib.sha256(apk.read_bytes()).hexdigest() != info["sha256"]:
        die("APK 가 없거나 update.json 과 다릅니다 — build 를 다시")
    if int(props(PROPS)["appVersionCode"]) != code:
        die("gradle.properties 의 판 번호가 release/ 의 것과 다릅니다")
    clean_main()
    repo = props(PROPS)["appReleaseRepo"]
    run("git", "tag", f"v{code}")
    run("git", "push", "origin", BRANCH, f"v{code}")
    run("gh", "release", "create", f"v{code}", str(apk), str(info_file), "--repo", repo,
        "--title", f"{ROOT.name} {info['versionName']}", "--notes", f"{info['notes']}\n\n업데이트 확인: {checked}", "--latest")
    print(f"올림: {repo} v{code}")


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] not in ("build", "publish") or not sys.argv[2].strip():
        die('python tools/release.py build "고친 것" | publish "업데이트 확인 결과"')
    (build if sys.argv[1] == "build" else publish)(sys.argv[2].strip())
