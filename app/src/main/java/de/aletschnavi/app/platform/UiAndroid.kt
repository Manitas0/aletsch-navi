package de.aletschnavi.app.platform

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

/** The back button or gesture of the phone, while [enabled]. */
@Composable
fun BackHandlerCompat(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

/** A yes or no kept on the phone, in settings [file] under [key]; false until set. */
@Composable
fun rememberSavedFlag(file: String, key: String): MutableState<Boolean> {
    val context = LocalContext.current
    return remember(file, key) { SavedFlag(context.getSharedPreferences(file, Context.MODE_PRIVATE), key) }
}

private class SavedFlag(private val prefs: SharedPreferences, private val key: String) : MutableState<Boolean> {
    private val state = mutableStateOf(prefs.getBoolean(key, false))
    override var value: Boolean
        get() = state.value
        set(v) { prefs.edit { putBoolean(key, v) }; state.value = v }
    override fun component1() = value
    override fun component2(): (Boolean) -> Unit = { value = it }
}

/** The version of the app, as the store shows it. */
@Composable
fun appVersion(): String? {
    val context = LocalContext.current
    return remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }
}
