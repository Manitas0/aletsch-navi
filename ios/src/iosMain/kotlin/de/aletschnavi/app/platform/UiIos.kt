package de.aletschnavi.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import platform.Foundation.NSBundle
import platform.Foundation.NSUserDefaults

/** iPhones have no back button: the screens close with their own ✕. */
@Composable
@Suppress("UNUSED_PARAMETER")
fun BackHandlerCompat(enabled: Boolean, onBack: () -> Unit) {}

/** A yes or no kept on the phone, in settings [file] under [key]; false until set. */
@Composable
fun rememberSavedFlag(file: String, key: String): MutableState<Boolean> = remember(file, key) { SavedFlag("$file.$key") }

private class SavedFlag(private val key: String) : MutableState<Boolean> {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val state = mutableStateOf(defaults.boolForKey(key))
    override var value: Boolean
        get() = state.value
        set(v) { defaults.setBool(v, forKey = key); state.value = v }
    override fun component1() = value
    override fun component2(): (Boolean) -> Unit = { value = it }
}

/** The version of the app. */
@Composable
fun appVersion(): String? = remember { NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String }
