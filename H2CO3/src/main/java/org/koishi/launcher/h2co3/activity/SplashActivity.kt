package org.koishi.launcher.h2co3.activity

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import org.koishi.launcher.h2co3.ui.ComposePage
import org.koishi.launcher.h2co3.welcome.WelcomeFlow
import org.koishi.launcher.h2co3library.component.BaseActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val composeView = ComposePage.createView(this) {
            WelcomeFlow(
                activity = this@SplashActivity,
                onEnterMain = {
                    startActivity(Intent(this@SplashActivity, H2CO3MainActivity::class.java))
                    finish()
                }
            )
        }
        setContentView(composeView)
        showMessageListView()
        // Legacy SplashActivity consumed back presses during the whole welcome flow.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
            }
        })
    }
}
