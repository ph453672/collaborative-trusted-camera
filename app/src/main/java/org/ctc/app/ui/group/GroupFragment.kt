package org.ctc.app.ui.group

import android.app.AlertDialog
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import androidx.recyclerview.widget.GridLayoutManager
import org.ctc.app.R
import org.ctc.app.camera.CameraManager
import org.ctc.app.databinding.FragmentDashboardBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

class GroupFragment : Fragment() {
    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private val groupManager: GroupManager by inject()
    private val cameraManager: CameraManager by inject()
    private var createDialog: AlertDialog? = null
    private var entering = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        entering = false

        val adapter = GroupAdapter(
            groups = emptyList(),
            onJoinClick = { group -> enter(getString(R.string.group_join_failed)) { groupManager.joinGroup(group.id) } },
            onCreateClick = { showCreateGroupDialog() }
        )
        binding.groupRecyclerView.layoutManager = GridLayoutManager(requireContext(), 1)
        binding.groupRecyclerView.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch { groupManager.visibleGroups.collect(adapter::updateData) }
    }

    private fun enter(failed: String, onFinished: (Boolean) -> Unit = {}, request: () -> GroupInfo) {
        if (entering) return
        entering = true
        val owner = viewLifecycleOwner
        owner.lifecycleScope.launch {
            var entered: GroupInfo? = null
            var opened = false
            try {
                val group = withContext(NonCancellable + Dispatchers.IO) { request().also { entered = it } }
                owner.withResumed {
                    openCamera(group)
                    opened = true
                }
                onFinished(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, failed, e)
                onFinished(false)
                Toast.makeText(requireContext(), "$failed ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                entering = false
                if (!opened) entered?.let(groupManager::leaveGroup)
            }
        }
    }

    private fun openCamera(group: GroupInfo) {
        Toast.makeText(requireContext(), getString(R.string.group_joined, group.name), Toast.LENGTH_SHORT).show()
        cameraManager.openCamera(onCameraClosed = { groupManager.leaveGroup(group) })
    }

    private fun showCreateGroupDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_create_group, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.inputGroupName)
        val descriptionInput = dialogView.findViewById<EditText>(R.id.inputGroupDescription)

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.group_create)
            .setView(dialogView)
            .setPositiveButton(R.string.group_create_confirm, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
        createDialog = dialog

        val createButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        fun name() = nameInput.text.toString().trim()
        fun description() = descriptionInput.text.toString().trim()
        fun isComplete() = name().isNotEmpty() && description().isNotEmpty()

        createButton.isEnabled = false
        nameInput.doAfterTextChanged { createButton.isEnabled = isComplete() }
        descriptionInput.doAfterTextChanged { createButton.isEnabled = isComplete() }
        createButton.setOnClickListener {
            val name = name()
            val description = description()
            createButton.isEnabled = false
            enter(
                getString(R.string.group_create_failed),
                onFinished = { created -> if (created) dialog.dismiss() else createButton.isEnabled = isComplete() }
            ) { groupManager.createGroup(name, description) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        createDialog?.dismiss()
        createDialog = null
        _binding = null
    }

    private companion object {
        const val TAG = "GroupFragment"
    }
}
