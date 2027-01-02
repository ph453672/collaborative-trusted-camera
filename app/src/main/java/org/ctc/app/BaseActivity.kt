package org.ctc.app

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import org.ctc.app.auth.AuthManager
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.crypto.DeviceNotTrustedException
import org.ctc.app.locationproof.LocationProofStatusStore
import org.ctc.app.ui.group.GroupManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

abstract class BaseActivity : AppCompatActivity() {
    protected val authManager by inject<AuthManager>()
    protected val cryptoManager by inject<CryptoManager>()
    private val proofStatusStore by inject<LocationProofStatusStore>()
    private val groupManager by inject<GroupManager>()
    private var loggingOut = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!authManager.isLoggedIn()) {
            redirectToLogin()
            return
        }
        registerKey()
    }

    override fun onResume() {
        super.onResume()
        if (!authManager.isLoggedIn()) redirectToLogin()
    }

    private fun registerKey() {
        lifecycleScope.launch {
            var reported = false
            while (true) {
                try {
                    cryptoManager.ensureKeyRegistered()
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: DeviceNotTrustedException) {
                    return@launch showDeviceNotTrusted(e.message)
                } catch (e: Exception) {
                    Log.w(TAG, "Key not registered", e)
                    if (!reported) showMessage(getString(R.string.key_not_registered, e.message))
                    reported = true
                }
                delay(KEY_RETRY_MS)
            }
        }
    }

    private fun showDeviceNotTrusted(reason: String?) {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle(R.string.device_not_trusted)
            .setMessage(getString(R.string.device_not_trusted_reason, reason))
            .setPositiveButton(R.string.retry) { _, _ -> registerKey() }
            .setNegativeButton(R.string.close_app) { _, _ -> finishAffinity() }
            .setCancelable(false)
            .show()
    }

    fun handleLogout() {
        if (loggingOut) return
        loggingOut = true
        lifecycleScope.launch {
            withContext(NonCancellable) {
                try {
                    authManager.logout()
                    showMessage(getString(R.string.logged_out))
                } catch (e: Exception) {
                    Log.w(TAG, "Server not informed about the logout", e)
                    showMessage(getString(R.string.logged_out_locally))
                }
                stopService(Intent(this@BaseActivity, ForegroundService::class.java))
                proofStatusStore.reset()
                groupManager.reset()
                withContext(Dispatchers.IO) { cryptoManager.deleteKeyPair() }
                redirectToLogin()
            }
        }
    }

    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun redirectToLogin() {
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }

    private companion object {
        const val TAG = "BaseActivity"
        const val KEY_RETRY_MS = 15_000L
    }
}
