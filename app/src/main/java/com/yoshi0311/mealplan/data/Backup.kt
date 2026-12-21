package com.yoshi0311.mealplan.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Process
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 자료 내보내기·들여오기(zip). 식단 DB 와 화면 설정(settings.xml)만 싣는다.
 * 동기화 설정(sync.xml)은 싣지 않는다 — 비밀번호는 이 폰의 Keystore 열쇠로만 풀리므로 새 폰에서는 다시 넣는다.
 */
@Singleton
class Backup @Inject constructor(@ApplicationContext private val ctx: Context, private val db: AppDatabase) {
    private val dbFile get() = ctx.getDatabasePath(DB)
    val beforeUpdate get() = File(ctx.filesDir, "before-update.zip")

    /** zip 안 이름 → 폰 안 파일. 이 목록 밖의 이름은 들여올 때 버린다(경로 넘나들기 막기) */
    private fun files(): Map<String, File> = mapOf(
        DB to dbFile,
        "settings.xml" to File(ctx.filesDir.parentFile, "shared_prefs/settings.xml"),
    )

    fun export(out: OutputStream) {
        // WAL 에 남은 것을 본 파일로 모은 뒤 본 파일만 싣는다
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        ZipOutputStream(out).use { z ->
            for ((name, f) in files()) if (f.isFile) {
                z.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
    }

    /** 사용자가 고른 자리(문서 고르기 창의 uri)에 내보낸다 */
    fun exportTo(uri: Uri) = ctx.contentResolver.openOutputStream(uri)!!.use { export(it) }

    /** 고른 zip(uri 가 없으면 업데이트 직전 사본)을 들여온다. 돌려주는 값은 [import] 와 같다 */
    fun importFrom(uri: Uri?): String? =
        (if (uri == null) beforeUpdate.inputStream() else ctx.contentResolver.openInputStream(uri)!!).use { import(it) }

    /** 들여온 뒤 앱을 다시 켠다(열려 있던 DB·설정을 버리려고) */
    fun restartApp() {
        ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Process.killProcess(Process.myPid())
    }

    /** 업데이트 설치 직전에 폰 안(앱 전용 칸)에 남겨 두는 사본. 설정의 「업데이트 전으로 되돌리기」가 읽는다 */
    fun exportBeforeUpdate(): File = beforeUpdate.also { f -> f.outputStream().use { export(it) } }

    /**
     * zip 을 펼쳐 지금 자료를 갈아 끼운다. 성공하면 앱을 다시 켜야 한다(열린 DB·prefs 를 버리려고).
     * 지금 앱보다 새 판의 DB 는 받지 않는다(열 수 없어 앱이 멈춘다). 옛 판 DB 는 Room 이 Migration 으로 올린다.
     */
    fun import(input: InputStream): String? {
        val tmp = File(ctx.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        try {
            val allowed = files()
            ZipInputStream(input).use { z ->
                generateSequence { z.nextEntry }.forEach { e ->
                    if (!e.isDirectory && e.name in allowed) File(tmp, e.name).outputStream().use { z.copyTo(it) }
                }
            }
            val newDb = File(tmp, DB)
            if (!newDb.isFile) return "뭐먹에서 내보낸 zip이 아닙니다(식단 DB가 없음)"
            val ver = runCatching {
                SQLiteDatabase.openDatabase(newDb.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
            }.getOrNull() ?: return "식단 DB를 열 수 없습니다"
            if (ver > db.openHelper.readableDatabase.version) return "더 새 판의 앱에서 내보낸 자료입니다. 앱을 먼저 업데이트해 주세요"

            db.close()
            listOf("-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
            for ((name, f) in allowed) File(tmp, name).takeIf { it.isFile }?.let { src ->
                f.parentFile?.mkdirs(); src.copyTo(f, overwrite = true)
            }
            // 받아 온 DB 는 지금보다 옛것일 수 있다 — 다음 동기화에서 서버 것을 처음부터 다시 받게 한다
            ctx.getSharedPreferences("sync", Context.MODE_PRIVATE).edit().putLong("last_pulled_at", 0).commit()
            return null
        } finally {
            tmp.deleteRecursively()
        }
    }

    companion object {
        const val DB = "meal_plan.db"
    }
}
