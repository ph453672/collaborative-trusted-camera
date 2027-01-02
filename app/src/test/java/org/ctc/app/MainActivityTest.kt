package org.ctc.app

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.SharedPreferences
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.navigation.findNavController
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import org.ctc.app.api.CoordinatorApi
import org.ctc.app.auth.AuthManager
import org.ctc.app.auth.ITokenStorage
import org.ctc.app.auth.SharedPreferencesTokenStorage
import org.ctc.app.auth.TokenRefresher
import org.ctc.app.camera.CameraManager
import org.ctc.app.crypto.CryptoManager
import org.ctc.app.crypto.DeviceNotTrustedException
import org.ctc.app.location.LocationManager
import org.ctc.app.locationproof.LocationProofStatus
import org.ctc.app.locationproof.LocationProofStatusStore
import org.ctc.app.scene.SceneManager
import org.ctc.app.ui.group.GroupManager
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.mockito.Mockito.mock
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    private val server = MockWebServer()
    private val prefs: SharedPreferences by lazy { context.getSharedPreferences("main", Context.MODE_PRIVATE) }
    private val storage by lazy { SharedPreferencesTokenStorage(prefs, Gson()) }
    private val proofs = LocationProofStatusStore()
    private val published = ConcurrentHashMap<UUID, String>()
    private val files = ConcurrentHashMap<String, String>()
    private val lookups = AtomicInteger()

    @Volatile
    private var offline = false
    private lateinit var scenes: SceneManager
    private lateinit var groups: GroupManager

    @Volatile
    private var registration: () -> Unit = {}

    @Volatile
    private var camerasOpened = 0
    private val requests = CopyOnWriteArrayList<String>()

    @Before
    fun start() {
        shadowOf(context as android.app.Application).grantPermissions(
            Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE
        )
        shadowOf(context.getSystemService(BluetoothManager::class.java).adapter).setEnabled(true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += "${request.method} ${request.path}"
                Thread.sleep(50)
                return if (request.method == "POST" && request.path!!.startsWith("/api/group")) {
                    json("""{"id":"${UUID.randomUUID()}","name":"Group","description":"D","createdBy":"${UUID.randomUUID()}","createdAt":0,"memberCount":1}""")
                } else {
                    MockResponse().setResponseCode(204)
                }
            }
        }
        val keycloak = server.keycloak()
        val location = mock(LocationManager::class.java) { call -> if (call.method.name == "getLocation") 52.1 to 7.5 else null }
        val crypto = mock(CryptoManager::class.java) { call ->
            when (call.method.name) {
                "ensureKeyRegistered" -> registration()
                "isKeyRegistered" -> false
                else -> null
            }
        }
        val camera = mock(CameraManager::class.java) { call ->
            if (call.method.name.startsWith("openCamera")) camerasOpened++
            null
        }
        startKoin {
            androidContext(context)
            modules(module {
                single { prefs }
                single<ITokenStorage> { storage }
                single { keycloak }
                single { TokenRefresher(get(), get()) }
                single { AuthManager(get(), get(), get()) }
                single { crypto }
                single { proofs }
                single { location }
                single { camera }
                single { GroupManager(server.api<CoordinatorApi>(), get()).also { groups = it } }
                single {
                    SceneManager(context, get(), { lookups.incrementAndGet(); if (offline) throw java.io.IOException("offline") else published[it].orEmpty() }) {
                        files[it]?.toByteArray() ?: throw java.io.IOException("offline")
                    }.also { scenes = it }
                }
            })
        }
        storage.storeAccessToken(validToken(jwt(claims = ""","given_name":"Tina","family_name":"Test","email":"t@example.org"""")))
    }

    @After
    fun stop() {
        stopKoin()
        server.shutdown()
    }

    private lateinit var controller: ActivityController<MainActivity>
    private val activity get() = controller.get()

    private fun open() {
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
    }

    private fun idle() = ShadowLooper.idleMainLooper()

    private fun show(page: Int) {
        activity.findNavController(R.id.nav_host_fragment_activity_main).navigate(page)
        idle()
    }

    private fun waitFor(condition: () -> Boolean) = waitUntil {
        idle()
        condition()
    }

    private fun <T : View> find(id: Int): T = activity.findViewById(id)

    @Test
    fun `without a login the login page opens and nothing starts`() {
        storage.removeAccessToken()
        controller = Robolectric.buildActivity(MainActivity::class.java).create()
        assertTrue(activity.isFinishing)
        assertEquals(LoginActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
        assertNull(shadowOf(context as android.app.Application).nextStartedService)
    }

    @Test
    fun `an expired access token is no reason to log in again`() {
        storage.storeAccessToken(expiredToken())
        open()
        assertFalse(activity.isFinishing)
        assertEquals(ForegroundService::class.java.name, shadowOf(context as android.app.Application).nextStartedService.component!!.className)
    }

    @Test
    fun `registering the key goes on until it works and reports the problem once`() {
        var attempts = 0
        registration = { if (++attempts < 4) throw java.io.IOException("offline") }
        open()
        repeat(6) { shadowOf(activity.mainLooper).idleFor(Duration.ofSeconds(16)) }
        assertEquals(4, attempts)
        assertEquals(1, ShadowToast.shownToastCount())
    }

    @Test
    fun `a phone that is not trusted learns the reason`() {
        registration = { throw DeviceNotTrustedException("Bootloader is unlocked") }
        open()
        assertNotNull(ShadowDialog.getLatestDialog())
        val text = ShadowDialog.getLatestDialog().findViewById<TextView>(android.R.id.message).text
        assertTrue(text.contains("Bootloader is unlocked"))
    }

    private fun pass(seconds: Long) = shadowOf(activity.mainLooper).idleFor(Duration.ofSeconds(seconds))

    private fun sceneTile(): View? = find<RecyclerView>(R.id.sceneRecyclerView).let { list ->
        list.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 1000, 2000)
        list.getChildAt(0)
    }

    private fun sceneButton() = sceneTile()?.findViewById<Button>(R.id.openSceneButton)?.takeIf { it.visibility == View.VISIBLE }

    private fun sceneText(id: Int) = sceneTile()?.findViewById<TextView>(id)?.text?.toString()

    private fun publish(scene: UUID) {
        files["QmScene"] = """{"id":"$scene","name":"N","description":"D","lat":52.1,"lon":7.5,"timestamp":"2027-01-01T12:00:00Z","images":["QmA"],"rootCertificate":"QmRoot"}"""
        published[scene] = "QmScene"
    }

    @Test
    fun `a new scene shows up at once and can be downloaded as soon as it is published`() {
        open()
        waitFor { sceneTile() == null }
        val scene = UUID.randomUUID()
        scenes.addSceneId(scene)
        waitFor { sceneText(R.id.groupNameText) == "Waiting for publication" }
        assertEquals("This takes about 90 seconds.", sceneText(R.id.groupDescriptionText))
        assertNull(sceneButton())

        publish(scene)
        waitFor { pass(1); sceneButton()?.text == "Download" }
        assertEquals("N", sceneText(R.id.groupNameText))
        assertNull(scenes.getScene(scene))

        sceneButton()!!.performClick()
        waitFor { ShadowToast.getLatestToast() != null && sceneButton()?.isEnabled == true }
        assertEquals("Download", sceneButton()!!.text)

        files["QmA"] = "photo"
        sceneButton()!!.performClick()
        waitFor { sceneButton()?.text == "Open" }
        assertNotNull(scenes.getScene(scene))

        val before = lookups.get()
        repeat(60) { pass(5); Thread.sleep(2) }
        assertEquals(before, lookups.get())
    }

    @Test
    fun `a scene that never came can be removed and is rarely looked up`() {
        context.getSharedPreferences("scene_manager", Context.MODE_PRIVATE).edit().putStringSet("scene_ids", setOf("${UUID.randomUUID()}")).commit()
        offline = true
        open()
        waitFor { sceneText(R.id.groupNameText) == "Scene not loaded yet" }
        assertNull(sceneButton())
        offline = false
        waitFor { pass(5); sceneButton()?.text == "Remove" }
        assertEquals("Scene not found", sceneText(R.id.groupNameText))
        val before = lookups.get()
        repeat(60) { pass(5); Thread.sleep(2) }
        assertTrue("${lookups.get() - before}", lookups.get() - before in 1..6)
        sceneButton()!!.performClick()
        waitFor { sceneTile() == null }
        assertTrue(scenes.getSceneIds().isEmpty())
    }

    @Test
    fun `nothing is looked up while the page is not visible`() {
        open()
        scenes.addSceneId(UUID.randomUUID())
        waitFor { lookups.get() >= 1 }
        controller.pause().stop()
        Thread.sleep(200)
        idle()
        val before = lookups.get()
        repeat(30) { pass(5); Thread.sleep(2) }
        assertEquals(before, lookups.get())
        controller.restart().start().resume()
        waitFor { lookups.get() > before }
    }

    @Test
    fun `leaving the page while downloading is harmless`() {
        open()
        val scene = UUID.randomUUID()
        scenes.addSceneId(scene)
        publish(scene)
        waitFor { pass(1); sceneButton()?.text == "Download" }
        sceneButton()!!.performClick()
        show(R.id.navigation_profile)
        Thread.sleep(200)
        idle()
        show(R.id.navigation_home)
        controller.recreate()
        waitFor { sceneButton()?.text == "Download" }
    }

    @Test
    fun `tapping join twice opens one camera`() {
        open()
        show(R.id.navigation_dashboard)
        val group = groups.joinGroup(UUID.randomUUID())
        requests.clear()
        waitFor {
            groups.updateVisibleGroups(setOf(group.id))
            find<RecyclerView>(R.id.groupRecyclerView).let { list ->
                list.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
                list.layout(0, 0, 1000, 2000)
                list.childCount == 2
            }
        }
        val join = find<View>(R.id.connectButton)
        join.performClick()
        join.performClick()
        waitFor { camerasOpened > 0 }
        Thread.sleep(200)
        idle()
        assertEquals(1, camerasOpened)
        assertEquals(1, requests.count { it.startsWith("POST") })
    }

    @Test
    fun `the camera waits until the user is back`() {
        open()
        show(R.id.navigation_dashboard)
        createGroup()
        controller.pause().stop()
        waitFor { requests.any { it.startsWith("POST /api/group") } }
        Thread.sleep(200)
        idle()
        assertEquals(0, camerasOpened)
        controller.restart().start().resume()
        waitFor { camerasOpened == 1 }
    }

    @Test
    fun `a group that was entered too late is left again`() {
        open()
        show(R.id.navigation_dashboard)
        createGroup()
        controller.pause().stop().destroy()
        waitUntil { idle(); requests.any { it.contains("leave") } }
        assertEquals(0, camerasOpened)
    }

    private fun createGroup() {
        find<RecyclerView>(R.id.groupRecyclerView).let { list ->
            list.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
            list.layout(0, 0, 1000, 2000)
            list.getChildAt(0).performClick()
        }
        idle()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        val create = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
        assertFalse(create.isEnabled)
        dialog.findViewById<EditText>(R.id.inputGroupName).setText("Group")
        assertFalse(create.isEnabled)
        dialog.findViewById<EditText>(R.id.inputGroupDescription).setText("  D ")
        assertTrue(create.isEnabled)
        create.performClick()
    }

    @Test
    fun `the profile notices when a proof runs out`() {
        open()
        show(R.id.navigation_profile)
        assertEquals("Tina Test", find<TextView>(R.id.textViewUsername).text)
        assertEquals("TT", find<TextView>(R.id.textViewInitials).text)
        val status = { find<TextView>(R.id.textViewDebug).text }
        assertTrue(status().contains("Not verified"))

        proofs.updateStatus(LocationProofStatus(org.ctc.camera.CaptureClock.now() + 10_000))
        shadowOf(activity.mainLooper).idleFor(Duration.ofSeconds(2))
        assertTrue(status().contains("Verified (until"))
        shadowOf(activity.mainLooper).idleFor(Duration.ofSeconds(12))
        assertTrue(status().contains("Not verified"))
    }

    @Test
    fun `scenes are only deleted after a confirmation`() {
        open()
        val scene = UUID.randomUUID()
        scenes.addSceneId(scene)
        show(R.id.navigation_profile)
        find<Button>(R.id.buttonDeleteScenes).performClick()
        idle()
        assertEquals(listOf(scene), scenes.getSceneIds())
        (ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog)
            .getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        waitFor { scenes.getSceneIds().isEmpty() }
    }

    @Test
    fun `a logout ends everything, also without a server`() {
        open()
        show(R.id.navigation_profile)
        server.shutdown()
        find<Button>(R.id.buttonLogout).performClick()
        find<Button>(R.id.buttonLogout).performClick()
        waitFor { activity.isFinishing }
        assertNull(storage.getStoredAccessToken())
        assertEquals(ForegroundService::class.java.name, shadowOf(context as android.app.Application).nextStoppedService.component!!.className)
        assertEquals(activity.getString(R.string.logged_out_locally), ShadowToast.getTextOfLatestToast())
    }
}
