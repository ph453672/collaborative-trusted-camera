package org.ctc.app.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.ctc.app.BaseActivity
import org.ctc.app.R
import org.ctc.app.auth.AuthManager
import org.ctc.app.databinding.FragmentProfileBinding
import org.ctc.app.locationproof.LocationProofStatusStore
import org.ctc.app.scene.SceneManager
import org.ctc.app.ui.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import java.time.Instant

class ProfileFragment : Fragment() {
    private val authManager: AuthManager by inject()
    private val proofStatusStore: LocationProofStatusStore by inject()
    private val sceneManager: SceneManager by inject()

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = authManager.getCurrentUser()
        val names = listOfNotNull(user?.name, user?.surname)

        binding.textViewInitials.text = names.mapNotNull { it.firstOrNull()?.uppercase() }.joinToString("")
        binding.textViewUsername.text = names.joinToString(" ")
        binding.textViewEmail.text = user?.email ?: "—"
        binding.buttonLogout.setOnClickListener { (requireActivity() as? BaseActivity)?.handleLogout() }
        binding.buttonDeleteScenes.setOnClickListener { confirmDeletion() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    showProofStatus()
                    delay(STATUS_REFRESH_MS)
                }
            }
        }
    }

    private fun showProofStatus() {
        val status = proofStatusStore.status.value
        val until = status?.verifiedUntil?.takeIf { status.isVerified }
        binding.textViewDebug.text =
            if (until == null) getString(R.string.proof_missing)
            else getString(R.string.proof_valid, TimeFormat.time(Instant.ofEpochMilli(until)))
    }

    private fun confirmDeletion() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.scenes_delete)
            .setMessage(R.string.scenes_delete_info)
            .setPositiveButton(R.string.scenes_delete_confirm) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch { withContext(Dispatchers.IO) { sceneManager.deleteAllScenes() } }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        const val STATUS_REFRESH_MS = 1_000L
    }
}
