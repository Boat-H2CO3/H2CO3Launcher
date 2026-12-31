package org.koishi.launcher.h2co3.activity

import android.os.Bundle
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.ui.web.WebScreen
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3library.component.BaseActivity

/**
 * Compose implementation of the built-in WebView page.
 */
class WebActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.extras?.getString("url").orEmpty()
        setContentView(
            ComposePage.createView(this) {
                WebScreen(url = url)
            }
        )
        showMessageListView()
    }

    override fun onDestroy() {
        super.onDestroy()
        AndroidUtils.clearWebViewCache(this)
    }
}
