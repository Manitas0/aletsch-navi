@file:OptIn(ExperimentalMaterial3Api::class)

package de.aletschnavi.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/** The app on Android: the location and notification permissions, then the [AppFrame]. */
@Composable
fun App(ui: Ui, act: UiActions, startTab: Int = 0, statusSection: Int = 0, map: MapAssets? = null) {
    val context = LocalContext.current
    // Denied for good (asked twice, or "don't ask again"): Android shows no dialog any more, so the app's settings open.
    // Choosing the approximate location at first is no such denial; asking for the precise one after it is.
    var upgrade by remember { mutableStateOf(false) }
    val askGps = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        act.onGpsPermission(r.values.any { it })
        val activity = context as? Activity
        fun forGood(p: String) = activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, p)
        val fine = r[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = r[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!fine && forGood(Manifest.permission.ACCESS_FINE_LOCATION) && (upgrade || (!coarse && forGood(Manifest.permission.ACCESS_COARSE_LOCATION)))) {
            Toast.makeText(context, "Erlaube den genauen Standort in den Einstellungen der App", Toast.LENGTH_LONG).show()
            openAppSettings(context)
        }
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) act.scheduleAlerts()
        else Toast.makeText(context, "Ohne Benachrichtigungen kann die App nicht warnen", Toast.LENGTH_LONG).show()
    }
    val alerts = {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        else act.scheduleAlerts()
    }
    val gps = {
        upgrade = ui.gpsAllowed
        askGps.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    AppFrame(ui, act, askGps = gps, askAlerts = alerts, startTab = startTab, statusSection = statusSection, map = map)
}

internal fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}
