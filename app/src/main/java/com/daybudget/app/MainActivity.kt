package com.daybudget.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.daybudget.app.ui.DayBudgetApp
import com.daybudget.app.viewmodel.DayBudgetViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: DayBudgetViewModel by viewModels()

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            contentResolver.openOutputStream(it)?.use { out ->
                out.write(viewModel.exportBackupJson().toByteArray())
            }
            Toast.makeText(this, "تم حفظ النسخة الاحتياطية", Toast.LENGTH_SHORT).show()
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            val text = contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
            val ok = text != null && viewModel.importBackupJson(text)
            Toast.makeText(this, if (ok) "تمت الاستعادة بنجاح" else "ملف غير صالح", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val appData by viewModel.appData.collectAsState()
            val settings = appData.settings
            val bgColor = Color(settings.activeBgHex)

            SideEffect {
                window.statusBarColor = bgColor.toArgb()
                window.navigationBarColor = bgColor.toArgb()
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !settings.isDarkMode
                insetsController.isAppearanceLightNavigationBars = !settings.isDarkMode
            }

            val scheme = if (settings.isDarkMode) {
                darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    background = bgColor,
                    surface = Color(0xFF162032)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF0284C7),
                    background = bgColor,
                    surface = Color.White
                )
            }

            MaterialTheme(colorScheme = scheme) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    DayBudgetApp(
                        viewModel = viewModel,
                        onExportJson = { exportLauncher.launch("daybudget_v2_backup.json") },
                        onImportJson = { importLauncher.launch(arrayOf("application/json")) }
                    )
                }
            }
        }
    }
}
