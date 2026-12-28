package io.github.danix29.irontier

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.danix29.irontier.data.device.AppVisibility
import io.github.danix29.irontier.presentation.IronTierApp
import io.github.danix29.irontier.presentation.theme.IronTierTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var visibility: AppVisibility

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparentDark = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparentDark, navigationBarStyle = transparentDark)
        setContent {
            IronTierTheme { IronTierApp() }
        }
    }

    override fun onStart() {
        super.onStart()
        visibility.isVisible = true
        NotificationManagerCompat.from(this).cancelAll() // The screen already shows what they announced.
    }

    override fun onStop() {
        visibility.isVisible = false
        super.onStop()
    }
}
