package com.yoshi0311.mealplan.data.sync

import com.yoshi0311.mealplan.data.Menu
import com.yoshi0311.mealplan.data.MenuDao
import com.yoshi0311.mealplan.data.Plan
import com.yoshi0311.mealplan.data.PlanDao
import com.yoshi0311.mealplan.data.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class SyncState(val running: Boolean = false, val lastSyncAt: Long = 0, val error: String? = null)

/**
 * PENDING 행을 올리고(push) 서버의 변경을 받는다(pull). 모양·규칙은 docs/sync-api.md.
 * 별명·비밀번호가 설정돼 있지 않으면 아무것도 하지 않는다(앱은 로컬만으로 그대로 쓸 수 있다).
 */
@Singleton
class SyncManager @Inject constructor(
    private val menuDao: MenuDao,
    private val planDao: PlanDao,
    private val settings: SyncSettings,
    private val api: SyncApi,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var waiting: Job? = null
    private val _state = MutableStateFlow(SyncState(lastSyncAt = settings.lastSyncAt))
    val state: StateFlow<SyncState> = _state

    /** 쓰기 뒤에 부른다. 연달아 고치면 마지막 것 3초 뒤에 한 번만 돈다 */
    fun requestSync(delayMs: Long = 3000) {
        if (!settings.ready) return
        waiting?.cancel()
        // 기다리는 것만 취소 대상. 이미 시작한 동기화는 끊지 않으려고 따로 띄운다
        waiting = scope.launch { delay(delayMs); scope.launch { syncNow() } }
    }

    suspend fun syncNow(): Unit = withContext(Dispatchers.IO) {
        if (!settings.ready) return@withContext
        mutex.withLock {
            _state.value = _state.value.copy(running = true, error = null)
            try {
                push()
                pull()
                // 받다가 메뉴가 합쳐져 다시 올릴 게 생겼으면 한 번 더
                if (menuDao.pending().isNotEmpty() || planDao.pending().isNotEmpty()) push()
                settings.lastSyncAt = System.currentTimeMillis()
                _state.value = SyncState(lastSyncAt = settings.lastSyncAt)
            } catch (e: HttpError) {
                _state.value = _state.value.copy(running = false, error = e.message)
            } catch (e: Exception) {
                _state.value = _state.value.copy(running = false, error = "서버에 연결하지 못했습니다")
            }
        }
    }

    // ── push ──

    private suspend fun push() {
        var plans = planDao.pending()
        // 카드가 가리키는 메뉴가 아직 서버에 없으면 같이 올린다
        val extra = plans.mapNotNull { p -> p.menuId?.let { menuDao.byId(it) } }.filter { it.serverId == null && it.syncStatus != SyncStatus.PENDING }
        var menus = (menuDao.pending() + extra).distinctBy { it.id }
        if (menus.isEmpty() && plans.isEmpty()) return

        // serverId를 여기서 미리 지어 저장해 둔다 → 응답을 못 받아 다시 보내도 서버에 두 번 생기지 않는다
        menus = menus.map { m -> if (m.serverId != null) m else m.copy(serverId = UUID.randomUUID().toString()).also { menuDao.update(it) } }
        plans = plans.map { p -> if (p.serverId != null) p else p.copy(serverId = UUID.randomUUID().toString()).also { planDao.update(it) } }

        val body = JSONObject()
            .put("menus", JSONArray(menus.map { m ->
                JSONObject().put("localId", m.id).put("serverId", m.serverId).put("name", m.name).put("isOut", m.isOut)
                    .put("localUpdatedAt", m.localUpdatedAt).put("isDeleted", m.isDeleted)
            }))
            .put("plans", JSONArray(plans.map { p ->
                JSONObject().put("localId", p.id).put("serverId", p.serverId)
                    .put("menuServerId", p.menuId?.let { menuDao.byId(it)?.serverId } ?: JSONObject.NULL).put("menuLocalId", p.menuId ?: JSONObject.NULL)
                    .put("date", p.date).put("slot", p.slot).put("ord", p.ord).put("memo", p.memo ?: JSONObject.NULL).put("isOut", p.isOut)
                    .put("localUpdatedAt", p.localUpdatedAt).put("isDeleted", p.isDeleted)
            }))
        val res = api.push(body)

        val sentMenus = menus.associateBy { it.id }
        res.getJSONArray("menus").forEach { r ->
            val sent = sentMenus[r.getInt("localId")] ?: return@forEach
            val local = menuDao.byId(sent.id) ?: return@forEach
            val sid = r.optStringOrNull("serverId") ?: return@forEach
            when (r.getString("status")) {
                "conflict_server_wins" -> {
                    val d = r.getJSONObject("serverData")
                    val other = menuDao.byServerId(sid)?.takeIf { it.id != local.id }
                    if (other != null) mergeMenu(keep = other, drop = local)
                    else menuDao.update(local.copy(serverId = sid, name = d.getString("name"), isOut = d.getBoolean("isOut"), isDeleted = d.getBoolean("isDeleted"),
                        syncStatus = SyncStatus.SYNCED, localUpdatedAt = d.getLong("updatedAt")))
                }
                // 보내는 사이에 또 고쳤으면 PENDING으로 남겨 다음에 다시 올린다
                "created", "updated" -> menuDao.update(local.copy(serverId = sid, syncStatus = if (local.localUpdatedAt == sent.localUpdatedAt) SyncStatus.SYNCED else SyncStatus.PENDING))
            }
        }

        val sentPlans = plans.associateBy { it.id }
        res.getJSONArray("plans").forEach { r ->
            val sent = sentPlans[r.getInt("localId")] ?: return@forEach
            val local = planDao.byId(sent.id) ?: return@forEach
            val sid = r.optStringOrNull("serverId") ?: return@forEach
            when (r.getString("status")) {
                "conflict_server_wins" -> planDao.update(local.fromServer(r.getJSONObject("serverData"), sid))
                "created", "updated" -> planDao.update(local.copy(serverId = sid, syncStatus = if (local.localUpdatedAt == sent.localUpdatedAt) SyncStatus.SYNCED else SyncStatus.PENDING))
            }
        }
    }

    // ── pull ──

    private suspend fun pull() {
        val res = api.pull(settings.lastPulledAt)

        res.getJSONArray("menus").forEach { m ->
            val sid = m.getString("serverId")
            val name = m.getString("name"); val isOut = m.getBoolean("isOut")
            val updatedAt = m.getLong("updatedAt"); val isDeleted = m.getBoolean("isDeleted")
            var local = menuDao.byServerId(sid)
            if (local == null) {
                // 이 폰에서 따로 만들어 둔 같은 이름 메뉴가 있으면 거기에 붙인다
                val same = if (isDeleted) null else menuDao.byName(name)?.takeIf { it.serverId == null }
                if (same == null) {
                    // 지워진 메뉴도 받아 둔다(그 메뉴를 가리키는 카드가 살아 있을 수 있다)
                    menuDao.insert(Menu(name = name, isOut = isOut, serverId = sid, syncStatus = SyncStatus.SYNCED, localUpdatedAt = updatedAt, isDeleted = isDeleted))
                    return@forEach
                }
                local = same
            }
            // 이 폰에서 더 나중에 고친 게 올라가기를 기다리는 중이면 건드리지 않는다
            if (local.syncStatus == SyncStatus.PENDING && local.localUpdatedAt > updatedAt) {
                if (local.serverId != sid) menuDao.update(local.copy(serverId = sid))
                return@forEach
            }
            menuDao.update(local.copy(serverId = sid, name = name, isOut = isOut, isDeleted = isDeleted, syncStatus = SyncStatus.SYNCED, localUpdatedAt = updatedAt))
        }

        res.getJSONArray("plans").forEach { p ->
            val sid = p.getString("serverId")
            val local = planDao.byServerId(sid)
            if (local == null) {
                if (p.getBoolean("isDeleted")) return@forEach
                // 메뉴가 있는 카드인데 그 메뉴를 아직 못 받았으면 다음 pull에서
                val menu = p.optStringOrNull("menuServerId")?.let { menuDao.byServerId(it) ?: return@forEach }
                planDao.insert(Plan(date = "", slot = "", menuId = menu?.id).fromServer(p, sid))
            } else if (!(local.syncStatus == SyncStatus.PENDING && local.localUpdatedAt > p.getLong("updatedAt"))) {
                planDao.update(local.fromServer(p, sid))
            }
        }
        settings.lastPulledAt = res.getLong("syncedAt")
    }

    /** 서버가 준 카드 값으로 덮은 사본. 메뉴는 serverId로 이 폰의 메뉴를 찾고, 못 찾으면 원래 메뉴를 둔다 */
    private suspend fun Plan.fromServer(d: JSONObject, serverId: String): Plan = copy(
        serverId = serverId,
        menuId = d.optStringOrNull("menuServerId")?.let { menuDao.byServerId(it)?.id ?: menuId },
        date = d.getString("date"), slot = d.getString("slot"), ord = d.getInt("ord"),
        memo = d.optStringOrNull("memo"), isOut = d.getBoolean("isOut"), isDeleted = d.getBoolean("isDeleted"),
        syncStatus = SyncStatus.SYNCED, localUpdatedAt = d.getLong("updatedAt"),
    )

    /** 같은 서버 메뉴에 이 폰 메뉴 둘이 붙게 된 경우: drop의 카드를 keep으로 옮기고 drop은 이 폰에서만 지운다 */
    private suspend fun mergeMenu(keep: Menu, drop: Menu) {
        val now = System.currentTimeMillis()
        planDao.updateAll(planDao.byMenu(drop.id).map { it.copy(menuId = keep.id, syncStatus = SyncStatus.PENDING, localUpdatedAt = now) })
        menuDao.update(drop.copy(isDeleted = true, serverId = null, syncStatus = SyncStatus.SYNCED))
    }
}

private inline fun JSONArray.forEach(f: (JSONObject) -> Unit) { for (i in 0 until length()) f(getJSONObject(i)) }
private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else getString(key)
