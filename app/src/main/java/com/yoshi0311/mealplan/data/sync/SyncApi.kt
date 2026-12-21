package com.yoshi0311.mealplan.data.sync

import android.os.Build
import com.yoshi0311.mealplan.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** 서버가 2xx가 아닌 답을 줌. 401 = 비밀번호 틀림, 429 = 너무 많이 틀려 잠깐 막힘 */
class HttpError(val code: Int, message: String) : IOException(message)

/**
 * docs/sync-api.md 의 요청들. ponytail: 요청이 몇 개뿐이라 Retrofit 없이 HttpURLConnection + org.json.
 * 부르는 쪽이 IO 스레드에서 불러야 한다(블로킹).
 */
@Singleton
class SyncApi @Inject constructor(private val settings: SyncSettings) {
    fun push(body: JSONObject): JSONObject = call("POST", "/api/meal/push", body)
    fun pull(since: Long): JSONObject = call("GET", "/api/meal/pull?since=$since", null)
    /** 버그 리포트·요청 하나. id 는 부르는 쪽이 지은 uuid(다시 보내도 서버에 한 줄) */
    fun feedback(id: String, isBug: Boolean, text: String): JSONObject = call("POST", "/api/meal/feedback",
        JSONObject().put("id", id).put("kind", if (isBug) "bug" else "request").put("text", text)
            .put("appVersion", BuildConfig.VERSION_NAME).put("device", "${Build.MODEL} · Android ${Build.VERSION.RELEASE}"))

    private fun call(method: String, path: String, body: JSONObject?): JSONObject {
        val pw = settings.password() ?: throw HttpError(401, "동기화 비밀번호가 없습니다")
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 60_000   // 무료 서버가 자고 있으면 깨어나는 데 한참 걸린다
            c.readTimeout = 90_000
            c.setRequestProperty("X-Meal-Password", pw)
            c.setRequestProperty("X-Meal-Nick", URLEncoder.encode(settings.nick, "UTF-8").replace("+", "%20"))
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw HttpError(code, runCatching { JSONObject(text).getString("error") }.getOrDefault("서버 오류 ($code)"))
            return JSONObject(text)
        } finally {
            c.disconnect()
        }
    }

    private companion object { const val BASE = "https://shared-ledger-api.onrender.com" }
}
