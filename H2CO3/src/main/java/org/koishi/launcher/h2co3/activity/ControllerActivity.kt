package org.koishi.launcher.h2co3.activity

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.koishi.launcher.h2co3.compose.H2ComposeTheme
import org.koishi.launcher.h2co3.control.GameMenu
import org.koishi.launcher.h2co3library.component.BaseActivity
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherImageView

class ControllerActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showMessageListView()

        val contentView: View = H2CO3LauncherImageView(this)
        val menu = GameMenu()
        menu.setup(this, null)
        val menuLayout = menu.layout

        setContent {
            H2ComposeTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(factory = { contentView }, modifier = Modifier.fillMaxSize())
                    AndroidView(
                        factory = {
                            (menuLayout.parent as? ViewGroup)?.removeView(menuLayout)
                            menuLayout.apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        super.onBackPressed()
        finish()
    }
}