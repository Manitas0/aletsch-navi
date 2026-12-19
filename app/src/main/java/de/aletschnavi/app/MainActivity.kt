package de.aletschnavi.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.aletschnavi.app.ui.AletschTheme
import de.aletschnavi.app.ui.App
import de.aletschnavi.app.ui.AppViewModel

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AletschTheme {
                val ui by vm.ui.collectAsStateWithLifecycle()
                val map by vm.mapAssets.collectAsStateWithLifecycle()
                App(ui, vm, map = map)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }
}
