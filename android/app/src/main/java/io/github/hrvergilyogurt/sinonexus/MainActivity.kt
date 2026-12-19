package io.github.hrvergilyogurt.sinonexus

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.hrvergilyogurt.sinonexus.ui.PortalScreen
import io.github.hrvergilyogurt.sinonexus.ui.theme.SinoNexusTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#070B14")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0D1526"))
        )
        setContent {
            SinoNexusTheme {
                PortalScreen(onExitApp = { finish() })
            }
        }
    }
}
