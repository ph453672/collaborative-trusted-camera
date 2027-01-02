package org.ctc.app.ui.group

import android.os.SystemClock
import android.util.Log
import androidx.annotation.WorkerThread
import org.ctc.app.api.CoordinatorApi
import org.ctc.app.conf.problem
import org.ctc.app.dto.CreateGroupDTO
import org.ctc.app.dto.CreateGroupDTOLocation
import org.ctc.app.dto.GroupInfoDTO
import org.ctc.app.location.LocationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Response
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.TimeUnit

class GroupManager(
    private val groupApi: CoordinatorApi,
    private val locationManager: LocationManager
) {
    private val lock = Any()
    private val groupCache = mutableMapOf<UUID, GroupInfo>()
    private val fetchQueue = mutableSetOf<UUID>()
    private val retryAt = mutableMapOf<UUID, Long>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var fetchJob: Job? = null

    private val membership = Any()

    private val _visibleGroups = MutableStateFlow<List<GroupInfo>>(emptyList())
    val visibleGroups: StateFlow<List<GroupInfo>> = _visibleGroups

    private val _currentGroup = MutableStateFlow<GroupInfo?>(null)
    val currentGroup: StateFlow<GroupInfo?> = _currentGroup

    private val groupChangeListeners = CopyOnWriteArraySet<(GroupInfo?) -> Unit>()

    fun addOnGroupChangedListener(listener: (GroupInfo?) -> Unit) {
        groupChangeListeners += listener
    }

    fun reset() = setCurrentGroup(null)

    private fun setCurrentGroup(group: GroupInfo?) {
        _currentGroup.value = group
        groupChangeListeners.forEach { it(group) }
    }

    fun updateVisibleGroups(currentGroupIds: Set<UUID>) {
        synchronized(lock) {
            val now = SystemClock.elapsedRealtime()
            fetchQueue += currentGroupIds.filter { it !in groupCache && now >= (retryAt[it] ?: 0) }
            _visibleGroups.value = currentGroupIds.mapNotNull { groupCache[it] }.sortedBy { it.name }
            if (fetchQueue.isNotEmpty() && fetchJob?.isActive != true) fetchJob = scope.launch { fetchQueued() }
        }
    }

    private fun fetchQueued() {
        while (true) {
            val id = synchronized(lock) {
                val next = fetchQueue.firstOrNull() ?: return
                fetchQueue.remove(next)
                retryAt[next] = SystemClock.elapsedRealtime() + FETCH_RETRY_MS
                next
            }
            try {
                val group = groupApi.getGroupById(id).execute().toGroup()
                synchronized(lock) {
                    groupCache[group.id] = group
                    retryAt.remove(id)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Loading group $id failed: ${e.message}")
            }
        }
    }

    @WorkerThread
    fun createGroup(name: String, description: String): GroupInfo {
        val (lat, lon) = locationManager.getLocation() ?: throw IOException("No location. Is GPS turned on?")
        return enter(groupApi.createGroup(CreateGroupDTO(name, description, CreateGroupDTOLocation(lat, lon))))
    }

    @WorkerThread
    fun joinGroup(groupId: UUID): GroupInfo = enter(groupApi.joinGroup(groupId))

    private fun enter(call: Call<GroupInfoDTO>): GroupInfo = synchronized(membership) {
        val group = call.within(ENTER_TIMEOUT_SECONDS).execute().toGroup()
        synchronized(lock) { groupCache[group.id] = group }
        setCurrentGroup(group)
        group
    }

    fun leaveGroup(group: GroupInfo) {
        scope.launch {
            synchronized(membership) {
                if (_currentGroup.value?.id != group.id) return@launch
                try {
                    groupApi.leaveGroup().within(LEAVE_TIMEOUT_SECONDS).execute()
                } catch (e: Exception) {
                    Log.w(TAG, "Leaving the group failed: ${e.message}")
                }
                setCurrentGroup(null)
            }
        }
    }

    private fun <T> Call<T>.within(seconds: Long): Call<T> = apply { timeout().timeout(seconds, TimeUnit.SECONDS) }

    private fun Response<GroupInfoDTO>.toGroup(): GroupInfo {
        if (!isSuccessful) throw IOException(problem())
        val group = body()
        return GroupInfo(
            group?.id ?: throw IOException("Invalid response from the server"),
            group.name.orEmpty(),
            group.description.orEmpty()
        )
    }

    private companion object {
        const val TAG = "GroupManager"
        const val FETCH_RETRY_MS = 10_000L
        const val ENTER_TIMEOUT_SECONDS = 15L
        const val LEAVE_TIMEOUT_SECONDS = 10L
    }
}
