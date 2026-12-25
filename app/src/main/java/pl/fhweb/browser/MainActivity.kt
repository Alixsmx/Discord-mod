package pl.fhweb.browser

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings.Global
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.core.content.ContextCompat
import pl.fhweb.browser.ui.App

class MainActivity : ComponentActivity(), Host {
    private var systemScale by mutableFloatStateOf(1f)

    private var onPermissions: ((Boolean) -> Unit)? = null
    private var onFiles: ((List<Uri>) -> Unit)? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            onPermissions.also { onPermissions = null }?.invoke(result.isNotEmpty() && result.values.any { it })
        }
    private val fileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onFiles.also { onFiles = null }?.invoke(listOfNotNull(uri))
    }
    private val filesLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        onFiles.also { onFiles = null }?.invoke(uris)
    }

    override val activity get() = this

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        readSystemScale()
        val browser = browser
        browser.host = this
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) handle(intent)

        // Jedno miejsce wyłączające wszystkie animacje: ustawienie aplikacji lub systemowe „Usuń animacje”.
        val motion = object : MotionDurationScale {
            override val scaleFactor get() = if (browser.settings.reduceMotion) 0f else systemScale
        }
        setContent(window.decorView.createLifecycleAwareWindowRecomposer(motion, lifecycle)) { App(browser) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        browser.visible = true
        readSystemScale()
        browser.current.session?.setActive(true)
    }

    override fun onStop() {
        browser.visible = false
        browser.current.session?.setActive(false)
        browser.persistTabs()
        super.onStop()
    }

    override fun onDestroy() {
        if (browser.host === this) browser.host = null
        super.onDestroy()
    }

    private fun readSystemScale() {
        systemScale = Global.getFloat(contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
                ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                ?.let { browser.newTab(false, it) }
            "pl.fhweb.browser.NEW_TAB" -> browser.newTab(false)
            "pl.fhweb.browser.NEW_INCOGNITO" -> browser.newTab(true)
            "pl.fhweb.browser.BOOKMARKS" -> {
                browser.editing = false
                browser.screen = Screen.Bookmarks
            }
        }
    }

    override fun requestPermissions(permissions: Array<String>, done: (Boolean) -> Unit) {
        val granted = permissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        if (granted) return done(true)
        onPermissions?.invoke(false)
        onPermissions = done
        permissionLauncher.launch(permissions)
    }

    override fun pickFiles(mimeTypes: Array<String>, multiple: Boolean, done: (List<Uri>) -> Unit) {
        onFiles?.invoke(emptyList())
        onFiles = done
        try {
            if (multiple) filesLauncher.launch(mimeTypes) else fileLauncher.launch(mimeTypes)
        } catch (e: ActivityNotFoundException) {
            onFiles = null
            done(emptyList())
        }
    }

    override fun open(intent: Intent) = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
