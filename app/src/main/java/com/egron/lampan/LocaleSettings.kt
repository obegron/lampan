package com.egron.lampan

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.core.os.LocaleListCompat
import java.util.Locale
import org.xmlpull.v1.XmlPullParser

private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

/**
 * Read the same locale config on older devices as Android 13+ uses for app
 * language settings. The empty language tag means follow the device language.
 */
internal fun supportedAppLanguageTags(context: Context): List<String> =
    context.resources.getXml(R.xml.locales_config).use { parser ->
        buildList {
            add("")
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "locale") {
                    parser.getAttributeValue(ANDROID_NAMESPACE, "name")?.let(::add)
                }
                parser.next()
            }
        }
    }

private fun displayLanguage(tag: String): String {
    val locale = Locale.forLanguageTag(tag)
    // Keep names in their own language: users can find their way back even
    // when the app is presently set to a language they cannot read.
    return locale.getDisplayName(locale).ifBlank { tag }
}

internal fun selectedAppLanguageTag(): String =
    AppCompatDelegate.getApplicationLocales()[0]?.toLanguageTag().orEmpty()

internal fun selectAppLanguage(tag: String) {
    // AppCompat persists the locale on Android 10–12 and delegates to native
    // LocaleManager on newer versions. It recreates the Activity as needed;
    // AudioCaptureService owns the stream independently of that Activity.
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
}

@Composable
internal fun LanguageSettings() {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val supportedTags = remember(context) { supportedAppLanguageTags(context) }
    var selectedTag by remember { mutableStateOf(selectedAppLanguageTag()) }
    var expanded by remember { mutableStateOf(false) }
    // A user may also change Lampan's language from Android's system settings.
    LaunchedEffect(configuration) {
        selectedTag = selectedAppLanguageTag()
    }
    val defaultLabel = stringResource(R.string.language_system_default)
    fun label(tag: String) = if (tag.isEmpty()) defaultLabel else displayLanguage(tag)
    Text(
        stringResource(R.string.language_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().testTag("app_language_picker"),
        ) {
            Text(label(selectedTag))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            supportedTags.forEach { tag ->
                DropdownMenuItem(
                    text = { Text(label(tag)) },
                    onClick = {
                        expanded = false
                        if (selectedTag != tag) {
                            selectedTag = tag
                            selectAppLanguage(tag)
                        }
                    },
                    modifier = Modifier
                        .testTag("app_language_" + tag.ifEmpty { "system" })
                        .semantics { selected = selectedTag == tag },
                )
            }
        }
    }
}
