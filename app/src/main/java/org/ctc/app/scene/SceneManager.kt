package org.ctc.app.scene

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.fasterxml.jackson.module.kotlin.readValue
import org.ctc.app.auth.AuthManager
import org.ctc.app.conf.JsonMapper
import org.ctc.shared.utils.BlockchainUtils
import org.ctc.shared.utils.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SceneManager(
    private val context: Context,
    private val authManager: AuthManager,
    private val findScene: (UUID) -> String = { BlockchainUtils.getScene(it.toString()).first },
    private val now: () -> Instant = Instant::now,
    private val downloadFile: (String) -> ByteArray = FileUtils::downloadFile
) {
    private val prefs = context.getSharedPreferences("scene_manager", Context.MODE_PRIVATE)
    private val lookingUp = Mutex()
    private val downloading = Mutex()
    private val _changes = MutableStateFlow(0)

    private val unknownToContract = ConcurrentHashMap.newKeySet<UUID>()

    val changes: StateFlow<Int> = _changes

    private val idsKey: String?
        get() {
            val userId = authManager.getCurrentUser()?.userId ?: return null
            val key = "scene_ids_$userId"
            prefs.getStringSet(LEGACY_KEY, null)?.let { legacy ->
                prefs.edit {
                    putStringSet(key, legacy + prefs.getStringSet(key, emptySet()).orEmpty())
                    remove(LEGACY_KEY)
                }
            }
            return key
        }
    private val sceneCacheDir: File
        get() = context.filesDir.resolve("scenes")

    @Synchronized
    fun addSceneId(sceneId: UUID) {
        val key = idsKey ?: return
        val set = prefs.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        if (set.add(sceneId.toString())) {
            prefs.edit {
                putStringSet(key, set)
                putLong(ADDED_PREFIX + sceneId, now().toEpochMilli())
            }
            _changes.update { it + 1 }
        }
    }

    fun getSceneIds(): List<UUID> {
        val key = idsKey ?: return emptyList()
        return prefs.getStringSet(key, emptySet())
            ?.mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: emptyList()
    }

    suspend fun findPublished() = withContext(Dispatchers.IO) {
        lookingUp.withLock {
            getSceneIds().filter { readScene(it) == null }.forEach { sceneId ->
                ensureActive()
                try {
                    lookUp(sceneId)
                } catch (e: Exception) {
                    Log.w(TAG, "Scene $sceneId not found", e)
                }
            }
        }
    }

    private fun lookUp(sceneId: UUID) {
        val ipfsHash = findScene(sceneId)
        if (ipfsHash.isBlank()) {
            unknownToContract += sceneId
            return
        }
        unknownToContract -= sceneId
        val sceneJson = downloadFile(ipfsHash)
        val scene = JsonMapper.mapper.readValue<SceneData>(sceneJson)
        require(scene.images.all(IPFS_HASH::matches)) { "Invalid hash" }
        directory(sceneId).mkdirs()
        directory(sceneId).resolve(SCENE_FILE).writeCompletely(sceneJson)
    }

    suspend fun download(sceneId: UUID) = withContext(Dispatchers.IO) {
        downloading.withLock {
            for (hash in readScene(sceneId)?.images.orEmpty()) {
                ensureActive()
                val file = getImageFile(sceneId, hash)
                if (!file.exists()) file.writeCompletely(downloadFile(hash))
            }
        }
    }

    private fun File.writeCompletely(content: ByteArray) {
        if (content.isEmpty()) throw IOException("$name is empty")
        val part = resolveSibling("$name.part")
        part.writeBytes(content)
        if (!part.renameTo(this)) throw IOException("Could not save $name")
    }

    private fun readScene(sceneId: UUID): SceneData? = try {
        directory(sceneId).resolve(SCENE_FILE).takeIf { it.exists() }?.let { JsonMapper.mapper.readValue<SceneData>(it) }
    } catch (e: Exception) {
        Log.w(TAG, "Scene $sceneId not readable", e)
        null
    }

    private fun isLoaded(sceneId: UUID, scene: SceneData) = scene.images.all { getImageFile(sceneId, it).exists() }

    fun getScene(sceneId: UUID): SceneData? = readScene(sceneId)?.takeIf { isLoaded(sceneId, it) }

    fun getEntries(): List<SceneEntry> = getSceneIds().map(::entry).sortedByDescending { it.time ?: Instant.EPOCH }

    private fun entry(sceneId: UUID): SceneEntry {
        readScene(sceneId)?.let { scene ->
            return SceneEntry(sceneId, if (isLoaded(sceneId, scene)) SceneState.LOADED else SceneState.PUBLISHED, scene.timestamp, scene)
        }
        val added = prefs.getLong(ADDED_PREFIX + sceneId, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        val age = added?.let { Duration.between(it, now()) }
        val state = when {
            age != null && age <= DELAYED_AFTER -> SceneState.PUBLISHING
            age != null && age <= GIVEN_UP_AFTER -> SceneState.DELAYED
            sceneId in unknownToContract -> SceneState.NOT_FOUND
            else -> SceneState.UNREACHABLE
        }
        return SceneEntry(sceneId, state, added, null)
    }

    fun getImageFile(sceneId: UUID, hash: String): File = directory(sceneId).resolve("$hash.jpg")

    private fun directory(sceneId: UUID): File = sceneCacheDir.resolve(sceneId.toString())

    @Synchronized
    fun deleteAllScenes() {
        val key = idsKey ?: return
        val sceneIds = getSceneIds()
        prefs.edit {
            remove(key)
            sceneIds.forEach { remove(ADDED_PREFIX + it) }
        }
        sceneIds.forEach { directory(it).deleteRecursively() }
    }

    @Synchronized
    fun removeScene(sceneId: UUID) {
        val key = idsKey ?: return
        prefs.edit {
            putStringSet(key, prefs.getStringSet(key, emptySet()).orEmpty() - sceneId.toString())
            remove(ADDED_PREFIX + sceneId)
        }
        directory(sceneId).deleteRecursively()
    }

    private companion object {
        const val TAG = "SceneManager"
        const val LEGACY_KEY = "scene_ids"
        const val SCENE_FILE = "scene.json"
        const val ADDED_PREFIX = "added_"
        val DELAYED_AFTER: Duration = Duration.ofMinutes(5)

        val GIVEN_UP_AFTER: Duration = Duration.ofHours(2)
        val IPFS_HASH = Regex("[A-Za-z0-9]+")
    }
}