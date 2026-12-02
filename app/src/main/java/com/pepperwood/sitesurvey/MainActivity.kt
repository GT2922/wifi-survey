package com.pepperwood.sitesurvey

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.pepperwood.sitesurvey.ui.nav.SurveyApp
import com.pepperwood.sitesurvey.ui.theme.PepperwoodTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SurveyApplication).container
        setContent {
            val mode by container.themeStore.mode.collectAsState()
            val dynamic by container.themeStore.dynamicColor.collectAsState()
            PepperwoodTheme(mode, dynamic) {
                SurveyApp(container)
            }
        }
    }
}
