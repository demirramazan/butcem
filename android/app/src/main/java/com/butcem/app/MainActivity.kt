package com.butcem.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.butcem.app.notify.ReminderScheduler
import com.butcem.app.ui.ButcemApp
import com.butcem.app.ui.ButcemTheme

class MainActivity : ComponentActivity() {
    private val vm: BudgetViewModel by viewModels()

    /** Bildirimden açılınca gidilecek sekme ("hatirlat") */
    private val openTab = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openTab.value = intent?.getStringExtra(EXTRA_TAB)
        ReminderScheduler.schedule(applicationContext)
        setContent {
            val data by vm.data.collectAsState()
            val dark = when (data.theme) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            // Durum çubuğu simgelerinin rengini seçilen temaya uydur
            DisposableEffect(dark) {
                this@MainActivity.enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                onDispose {}
            }
            ButcemTheme(dark) { ButcemApp(vm, openTab.value) { openTab.value = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_TAB)?.let { openTab.value = it }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshDay()
    }

    override fun onStop() {
        super.onStop()
        vm.flush() // telefon uygulamayı kapatsa bile son değişiklik kaybolmasın
        vm.autoBackup() // veri değiştiyse yedek klasörüne de yaz
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}
