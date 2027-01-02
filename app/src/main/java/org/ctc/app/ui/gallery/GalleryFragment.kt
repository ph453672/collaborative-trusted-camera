package org.ctc.app.ui.gallery

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import org.ctc.app.R
import org.ctc.app.c2pa.C2paUtils.toSceneScoreData
import org.ctc.shared.constants.SystemConstants.BASE_URL
import org.ctc.app.databinding.FragmentGalleryBinding
import org.ctc.app.scene.SceneManager
import org.ctc.shared.utils.SceneScoreUtils.calculateDetails
import org.ctc.shared.utils.SceneScoreUtils.calculateScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import java.util.UUID
import kotlin.math.roundToInt

class GalleryFragment : Fragment() {
    private var _binding: FragmentGalleryBinding? = null
    private val binding get() = _binding!!
    private val sceneManager: SceneManager by inject()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentGalleryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.imageRecyclerView.layoutManager = GridLayoutManager(requireContext(), 2)
        loadImagesFromCache()

        requireActivity().addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.share_menu, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                return when (menuItem.itemId) {
                    R.id.action_share -> {
                        shareCurrentScene()
                        true
                    }
                    else -> false
                }
            }
        }, viewLifecycleOwner)
    }

    private fun shareCurrentScene() {
        val sceneIdStr = arguments?.getString("sceneId")
        if (sceneIdStr.isNullOrBlank()) {
            Toast.makeText(requireContext(), "No scene ID", Toast.LENGTH_SHORT).show()
            return
        }

        val url = "$BASE_URL/viewer/scene/$sceneIdStr"
        val shareText = "Have a look at this scene:\n$url"

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(sendIntent, "Share scene")

        startActivity(chooser)
    }

    private fun loadImagesFromCache() {
        val sceneId = arguments?.getString("sceneId")?.let { runCatching { UUID.fromString(it) }.getOrNull() }

        viewLifecycleOwner.lifecycleScope.launch {
            val scene = sceneId?.let { withContext(Dispatchers.IO) { sceneManager.getScene(it) } }
            if (scene == null) {
                Toast.makeText(requireContext(), R.string.scene_unreadable, Toast.LENGTH_LONG).show()
                return@launch
            }
            val images = scene.images.sorted().map { hash -> ImageData(sceneManager.getImageFile(scene.id, hash), hash) }
            binding.imageRecyclerView.adapter = ImageAdapter(images) { image -> openImage(image, scene.id) }

            val scoreData = withContext(Dispatchers.IO) { toSceneScoreData(scene, sceneManager) }
            val sceneScore = calculateScore(scoreData)
            binding.sceneScoreBar.progress = sceneScore.roundToInt()
            binding.sceneScorePercent.text = getString(R.string.score_percent, sceneScore.roundToInt())
            binding.scoreContainer.setOnClickListener {
                ScoreDetailsDialog.show(requireContext(), sceneScore, calculateDetails(scoreData))
            }
        }
    }

    private fun openImage(image: ImageData, sceneId: UUID) {
        val navController = findNavController()
        if (navController.currentDestination?.id != R.id.galleryFragment) return
        navController.navigate(
            R.id.imageDetailFragment,
            Bundle().apply {
                putParcelable("imageData", image)
                putString("sceneId", sceneId.toString())
            }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}