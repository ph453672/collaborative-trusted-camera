package org.ctc.app.ui.gallery

import android.content.Intent
import android.os.Bundle
import android.view.*
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import androidx.core.view.MenuProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.ctc.app.R
import org.ctc.shared.c2pa.C2paReport
import org.ctc.app.c2pa.C2paUtils
import org.ctc.app.c2pa.C2paUtils.serverCustomMetadata
import org.ctc.shared.constants.SystemConstants.BASE_URL
import org.ctc.shared.constants.SystemConstants.SCORER_SYNC_FULL_MS
import org.ctc.shared.constants.SystemConstants.SCORER_SYNC_PARTIAL_MS
import org.ctc.app.databinding.FragmentImageDetailBinding
import org.ctc.app.databinding.ItemNearbyPhonesBinding
import org.ctc.shared.score.ImageMetadata
import org.ctc.app.ui.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.ceil
import com.google.android.material.R as MaterialR

class ImageDetailFragment : Fragment() {

    private var _binding: FragmentImageDetailBinding? = null
    private val binding get() = _binding!!

    private var imageData: ImageData? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentImageDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        imageData = arguments?.let { BundleCompat.getParcelable(it, "imageData", ImageData::class.java) }
        binding.mapView.onCreate(null)

        imageData?.let { image ->
            Glide.with(requireContext())
                .asBitmap()
                .load(image.file)
                .fitCenter()
                .into(binding.imageView)

            viewLifecycleOwner.lifecycleScope.launch {
                val report = withContext(Dispatchers.IO) { C2paUtils.read(image.file) }
                val verified = report?.isVerified == true
                showSignature(verified)
                if (report != null && verified) showMetadata(report)
            }
        }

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

    private fun showSignature(verified: Boolean) {
        val title = if (verified) R.string.signature_verified else R.string.signature_not_verified
        val info = if (verified) R.string.signature_verified_info else R.string.signature_not_verified_info
        val icon = if (verified) R.drawable.ic_verified else R.drawable.ic_not_verified
        val color = if (verified) R.color.signature_verified else R.color.signature_not_verified

        binding.signatureBadge.apply {
            setImageResource(icon)
            contentDescription = getString(title)
            backgroundTintList = ContextCompat.getColorStateList(context, color)
            setOnClickListener {
                MaterialAlertDialogBuilder(context)
                    .setTitle(title)
                    .setMessage(info)
                    .setPositiveButton(R.string.close, null)
                    .show()
            }
            visibility = View.VISIBLE
        }
    }

    private fun parseTime(time: String) = runCatching { Instant.parse(time) }.getOrNull()

    private fun showMetadata(report: C2paReport) {
        val serverCustomMetadata = report.serverCustomMetadata()

        val captureTime = serverCustomMetadata?.capture_time
        val image = ImageMetadata(
            captureTime?.scene_image_delta_ms,
            serverCustomMetadata?.witness_count,
            serverCustomMetadata?.synchronisation?.delay_ms
        )

        addSectionHeader("General")
        addMetadataRow(null, "Device ID", report.clientMetadata?.path("device_id")?.asText() ?: "Unknown")
        addMetadataRow(
            null,
            "System",
            if (serverCustomMetadata?.device_attestation?.verified_boot == true) "Verified" else "Not verified"
        )
        captureTime?.image_server_time?.let(::parseTime)?.let { addMetadataRow(null, "Captured", TimeFormat.exact(it)) }

        addSectionHeader("Synchronization")
        addSynchronization(image)

        addSectionHeader("Location")
        addNearbyPhones(image.witnessCount ?: 0)

        binding.metadataCard.visibility = View.VISIBLE
        val lat = report.latitude
        val lon = report.longitude
        if (lat != null && lon != null) {
            val pos = LatLng(lat, lon)
            binding.mapView.getMapAsync { map ->
                map.clear()
                map.uiSettings.isScrollGesturesEnabled = false
                map.uiSettings.isZoomGesturesEnabled = false
                map.uiSettings.isRotateGesturesEnabled = false
                map.uiSettings.isTiltGesturesEnabled = false
                map.uiSettings.isMapToolbarEnabled = false
                map.addMarker(MarkerOptions().position(pos).title("C2PA position"))
                map.moveCamera(CameraUpdateFactory.newLatLngZoom(pos, 15f))
            }
        }
    }

    private fun addSectionHeader(title: String) {
        val view = layoutInflater.inflate(R.layout.item_section_header, binding.metadataContainer, false)
        val tvHeader = view.findViewById<TextView>(R.id.tvSectionHeader)
        tvHeader.text = title
        binding.metadataContainer.addView(view)
    }

    private fun addSynchronization(image: ImageMetadata) {
        val maxDeviation = image.maxDeviationMs
        if (maxDeviation == null) {
            addMetadataRow(null, "Deviation", getString(R.string.sync_unknown), Credit.NONE)
            return
        }
        val (label, credit) = when {
            maxDeviation <= SCORER_SYNC_FULL_MS -> R.string.sync_full to Credit.FULL
            maxDeviation <= SCORER_SYNC_PARTIAL_MS -> R.string.sync_partial to Credit.PARTIAL
            else -> R.string.sync_none to Credit.NONE
        }
        val distance = if (credit == Credit.FULL) R.string.sync_within else R.string.sync_beyond
        addMetadataRow(null, getString(label), getString(distance, ceil(maxDeviation).toLong()), credit)

        val margin = (8 * resources.displayMetrics.density).toInt()
        binding.metadataContainer.addView(
            SyncLine(requireContext(), image.imageDeltaTime!!, image.offsetErrorMs!!, credit),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = margin }
        )
    }

    private fun addNearbyPhones(count: Int) {
        val row = ItemNearbyPhonesBinding.inflate(layoutInflater, binding.metadataContainer, true)
        val (label, credit) = when (count) {
            0 -> R.string.nearby_none to Credit.NONE
            1 -> R.string.nearby_partial to Credit.PARTIAL
            else -> R.string.nearby_full to Credit.FULL
        }
        row.label.setText(label)
        row.value.text = if (count == 0) getString(R.string.nearby_no_phone)
        else resources.getQuantityString(R.plurals.nearby_phones, count, count)
        row.value.emphasize(credit)
        val icons = if (count > MAX_PHONE_ICONS) MAX_PHONE_ICONS - 1 else count
        repeat(icons) { layoutInflater.inflate(R.layout.icon_phone, row.phones, true) }
        row.noPhone.isVisible = count == 0
        row.more.isVisible = count > icons
        row.more.text = getString(R.string.nearby_more, count - icons)
    }

    private fun TextView.emphasize(credit: Credit) {
        val color = when (credit) {
            Credit.FULL -> return
            Credit.PARTIAL -> MaterialR.attr.colorPrimary
            Credit.NONE -> MaterialR.attr.colorOnSurface
        }
        setTextColor(MaterialColors.getColor(this, color))
    }

    private fun addMetadataRow(iconRes: Int?, key: String, value: String, credit: Credit = Credit.FULL) {
        val view = layoutInflater.inflate(R.layout.item_metadata, binding.metadataContainer, false)
        val ivIcon = view.findViewById<ImageView>(R.id.ivIcon)
        val tvKey = view.findViewById<TextView>(R.id.tvKey)
        val tvValue = view.findViewById<TextView>(R.id.tvValue)

        if (iconRes != null) {
            ivIcon.setImageResource(iconRes)
            ivIcon.visibility = View.VISIBLE
        } else {
            ivIcon.visibility = View.GONE
        }

        tvKey.text = key
        tvValue.text = value
        tvValue.emphasize(credit)

        binding.metadataContainer.addView(view)
    }

    private fun shareCurrentScene() {
        val sceneIdStr = arguments?.getString("sceneId")
        if (sceneIdStr.isNullOrBlank()) {
            Toast.makeText(requireContext(), "No scene ID", Toast.LENGTH_SHORT).show()
            return
        }

        val ipfsHash = imageData?.ipfsHash ?: arguments?.getString("ipfsHash")
        if (ipfsHash.isNullOrBlank()) {
            Toast.makeText(requireContext(), "No IPFS hash", Toast.LENGTH_SHORT).show()
            return
        }

        val url = "$BASE_URL/viewer/scene/$sceneIdStr/picture/$ipfsHash"
        val shareText = "Have a look at this photo:\n$url"

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(sendIntent, "Share photo")
        startActivity(chooser)
    }

    override fun onStart() {
        super.onStart()
        binding.mapView.onStart()
    }

    override fun onStop() {
        super.onStop()
        binding.mapView.onStop()
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.mapView.onDestroy()
        _binding = null
    }

    override fun onLowMemory() {
        super.onLowMemory()
        _binding?.mapView?.onLowMemory()
    }

    private companion object {
        const val MAX_PHONE_ICONS = 4
    }
}
