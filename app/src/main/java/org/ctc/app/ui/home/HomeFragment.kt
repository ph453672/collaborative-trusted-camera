package org.ctc.app.ui.home

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import org.ctc.app.R
import org.ctc.app.databinding.FragmentHomeBinding
import org.ctc.app.scene.SceneEntry
import org.ctc.app.scene.SceneManager
import org.ctc.app.scene.SceneState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.android.inject
import java.util.UUID

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val sceneManager: SceneManager by inject()
    private val sceneAdapter = SceneListAdapter(::onSceneClick)
    private val showing = Mutex()
    private val downloading = mutableSetOf<UUID>()
    private var lookedUp = false

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.sceneRecyclerView.adapter = sceneAdapter
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { keepUpToDate() }
        }
    }

    private suspend fun keepUpToDate() {
        while (true) {
            val seen = sceneManager.changes.value
            showScenes()
            sceneManager.findPublished()
            lookedUp = true
            val entries = showScenes()
            val interval = if (entries.any { it.state == SceneState.PUBLISHING }) FREQUENT_MS else RARE_MS
            withTimeoutOrNull(interval) { sceneManager.changes.first { it != seen } }
        }
    }

    private suspend fun showScenes(): List<SceneEntry> = showing.withLock {
        val entries = withContext(Dispatchers.IO) { sceneManager.getEntries() }
            .filter { lookedUp || it.state != SceneState.UNREACHABLE }
        sceneAdapter.update(entries.map { SceneItem(it, it.id in downloading) })
        entries
    }

    private fun onSceneClick(entry: SceneEntry) {
        when (entry.state) {
            SceneState.LOADED -> openScene(entry.id.toString())
            SceneState.PUBLISHED -> download(entry.id)
            SceneState.NOT_FOUND -> viewLifecycleOwner.lifecycleScope.launch {
                withContext(Dispatchers.IO) { sceneManager.removeScene(entry.id) }
                showScenes()
            }
            SceneState.PUBLISHING, SceneState.DELAYED, SceneState.UNREACHABLE -> Unit
        }
    }

    private fun download(sceneId: UUID) {
        if (!downloading.add(sceneId)) return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                showScenes()
                sceneManager.download(sceneId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Scene $sceneId not downloaded", e)
                Toast.makeText(requireContext(), R.string.scene_download_failed, Toast.LENGTH_LONG).show()
            } finally {
                downloading -= sceneId
            }
            showScenes()
        }
    }

    private fun openScene(sceneId: String) {
        val navController = findNavController()
        if (navController.currentDestination?.id != R.id.navigation_home) return
        navController.navigate(
            R.id.action_navigation_home_to_galleryFragment,
            Bundle().apply { putString("sceneId", sceneId) }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val TAG = "HomeFragment"
        const val FREQUENT_MS = 5_000L
        const val RARE_MS = 60_000L
    }
}
