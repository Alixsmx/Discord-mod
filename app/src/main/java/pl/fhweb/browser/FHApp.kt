package pl.fhweb.browser

import android.app.Application
import android.content.Context

class FHApp : Application() {
    // Lazy, bo Application działa też w procesach potomnych Gecko.
    private val lazyBrowser = lazy { Browser(this) }
    val browser by lazyBrowser

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (lazyBrowser.isInitialized()) browser.trimMemory(level)
    }
}

val Context.browser get() = (applicationContext as FHApp).browser
