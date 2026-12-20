package com.yoshi0311.mealplan.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.RequiresApi
import com.yoshi0311.mealplan.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** GitHub Releases 의 최신 판 */
data class Release(
    val code: Int, val name: String, val apk: String, val sha256: String, val notes: String,
    /** APK 바이트 수. update.json 에 없으면 0 */
    val size: Long = 0,
    /** 달력 업데이트 단추 옆 말풍선에 띄우는 말(tools/update-message.txt). 없으면 빈 문자열 */
    val message: String = "",
) {
    /** "12.3MB". 모르면 null */
    val sizeText: String? get() = if (size > 0) "%.1fMB".format(size / 1048576.0) else null
    /** 확인 창 본문 */
    val dialogText: String get() = notes.ifBlank { "고친 것 설명이 없습니다." } + (sizeText?.let { "\n\n용량 $it" } ?: "")
}

/**
 * 앱 안 업데이트. 달력을 열 때 새 판이 있는지만 조용히 묻고(CalendarViewModel), 받아서 까는 것은 누를 때만 한다.
 * 받은 APK 는 네 가지를 다 맞아야 설치 화면을 띄운다 — GitHub 가 털려도 로컬 서명 키 없이는 설치되지 않게:
 *  1. update.json 의 sha256 과 같다  2. 패키지 이름이 이 앱과 같고 판 번호가 더 크다
 *  3. 지금 깔린 앱의 서명이 받은 APK 의 서명 계보 안에 있다(SigningInfo.signingCertificateHistory)
 *  4. 받은 APK 의 지금 서명이 박아 둔 릴리스 인증서 지문(RELEASE_CERT)과 같다
 * 업데이트는 PackageInstaller 로 덮어 깐다. 지우고 깔지 않으므로 식단 DB·설정·동기화 비밀번호가 그대로 남는다.
 */
@Singleton
class Updater @Inject constructor(@ApplicationContext private val ctx: Context, private val backup: Backup) {
    private val dir get() = File(ctx.cacheDir, "update")
    private val base = "https://github.com/${BuildConfig.RELEASE_REPO}/releases"

    /** 최신 판을 묻는다. 지금보다 새것이 없으면 null. 블로킹 — IO 스레드에서 */
    fun check(): Release? {
        dir.mkdirs()
        val f = File(dir, "update.json")
        download("$base/latest/download/update.json", f, 64 * 1024)
        val j = JSONObject(f.readText()).also { f.delete() }
        val r = Release(j.getInt("versionCode"), j.getString("versionName"), j.getString("apk"), j.getString("sha256").lowercase(), j.optString("notes"),
            j.optLong("size").coerceIn(0, MAX_BYTES), j.optString("message").trim().take(MESSAGE_MAX))
        require(APK_NAME.matches(r.apk) && SHA.matches(r.sha256)) { "update.json 모양이 이상합니다" }
        return r.takeIf { it.code > BuildConfig.VERSION_CODE }
    }

    /** 받아서 확인하고 설치 화면을 띄운다. 막히면 까닭(한국어)을, 설치로 넘어가면 null */
    fun install(r: Release): String? {
        if (Build.VERSION.SDK_INT < 28) return "앱 안 업데이트는 안드로이드 9 이상에서만 됩니다"
        if (RELEASE_CERT.isBlank()) return "이 앱에 릴리스 인증서 지문이 없어 업데이트를 확인할 수 없습니다"
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "「이 출처 허용」을 켠 뒤 다시 눌러 주세요"
        }
        dir.deleteRecursively(); dir.mkdirs()
        val apk = File(dir, r.apk)
        download("$base/download/v${r.code}/${r.apk}", apk, MAX_BYTES)
        verify(apk, r)?.let { apk.delete(); return it }

        // 혹시 업데이트가 DB 를 망가뜨려도 되돌릴 수 있게 앱 안에 사본을 남긴다
        runCatching { backup.exportBeforeUpdate() }.onFailure { apk.delete(); return "설치 전 자료 사본을 만들지 못했습니다: ${it.message}" }

        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(ctx.packageName) }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            apk.inputStream().use { input -> s.openWrite("app.apk", 0, apk.length()).use { input.copyTo(it); s.fsync(it) } }
            val done = PendingIntent.getBroadcast(ctx, id, Intent(ctx, InstallResult::class.java).setPackage(ctx.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(done.intentSender)
        }
        apk.delete()
        return null
    }

    /** 위 1~4. 맞으면 null */
    @RequiresApi(28)
    internal fun verify(apk: File, r: Release): String? {
        if (sha256(apk) != r.sha256) return "받은 파일이 update.json 과 다릅니다(내려받기 오류이거나 바꿔치기)"
        val pm = ctx.packageManager
        val got = pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return "APK 를 읽을 수 없습니다"
        if (got.packageName != ctx.packageName) return "다른 앱의 APK 입니다"
        if (got.longVersionCode != r.code.toLong() || got.longVersionCode <= BuildConfig.VERSION_CODE) return "판 번호가 맞지 않습니다"
        val gotInfo = got.signingInfo ?: return "APK 서명이 없습니다"
        if (gotInfo.hasMultipleSigners()) return "서명이 여럿인 APK 는 받지 않습니다"
        val history = gotInfo.signingCertificateHistory.map { certHash(it) }   // 맨 앞이 처음 키, 맨 뒤가 지금 키
        val mine = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        if (certHash(mine.signingCertificateHistory.last()) !in history) return "경고: 지금 앱과 서명이 이어지지 않는 APK 입니다. 설치하지 않았습니다"
        if (history.last() != RELEASE_CERT.lowercase()) return "경고: 릴리스 키로 서명되지 않은 APK 입니다. 설치하지 않았습니다"
        return null
    }

    /** GitHub 는 objects.githubusercontent.com 으로 넘긴다(https→https 라 HttpURLConnection 이 저절로 따라간다) */
    private fun download(url: String, to: File, max: Long) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 30_000; c.readTimeout = 60_000
            when (val code = c.responseCode) {
                in 200..299 -> {}
                404 -> throw IOException("올라온 판을 찾지 못했습니다(404)")
                else -> throw IOException("내려받기 실패 ($code)")
            }
            if (c.contentLengthLong > max) throw IOException("파일이 너무 큽니다")
            c.inputStream.use { input ->
                to.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > max) throw IOException("파일이 너무 큽니다")
                        out.write(buf, 0, n)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    /** 설치 결과를 받는다. 사용자 확인이 필요하면 설치 화면을 띄운다 */
    class InstallResult : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION ->
                    @Suppress("DEPRECATION") (i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                PackageInstaller.STATUS_SUCCESS -> Toast.makeText(c, "업데이트했습니다", Toast.LENGTH_LONG).show()
                PackageInstaller.STATUS_FAILURE_ABORTED -> Toast.makeText(c, "업데이트를 취소했습니다", Toast.LENGTH_LONG).show()
                else -> Toast.makeText(c, "업데이트하지 못했습니다(${statusText(st)}). 앱을 지우지 마세요 — 지우면 자료가 사라집니다", Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        /** 릴리스 인증서(새 키)의 SHA-256 지문. 공개해도 되는 값 — gradle.properties 의 appReleaseCert */
        private val RELEASE_CERT = BuildConfig.RELEASE_CERT
        private val APK_NAME = Regex("[a-z-]{1,30}-\\d{1,6}\\.apk")
        private val SHA = Regex("[0-9a-f]{64}")
        private const val MAX_BYTES = 200L * 1024 * 1024
        private const val MESSAGE_MAX = 40

        private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        fun sha256(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { input -> val buf = ByteArray(64 * 1024); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
            return hex(md.digest())
        }
        private fun certHash(s: Signature) = hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray()))

        private fun statusText(st: Int) = when (st) {
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "깔린 앱과 충돌 — 서명이 다를 수 있습니다"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "이 폰과 맞지 않습니다"
            PackageInstaller.STATUS_FAILURE_INVALID -> "APK 가 올바르지 않습니다"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "저장 공간이 모자랍니다"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "폰이 설치를 막았습니다"
            else -> "오류 $st"
        }
    }
}
