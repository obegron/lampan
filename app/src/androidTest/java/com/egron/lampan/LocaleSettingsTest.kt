package com.egron.lampan

import android.app.LocaleManager
import android.os.Build
import android.os.SystemClock
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocaleSettingsTest {
    @Test
    fun pickerOffersSystemDefaultAndEnglishFromNativeConfig() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tags = supportedAppLanguageTags(context)
        assertEquals("", tags.first())
        assertTrue("English must always be selectable", "en" in tags)
        assertEquals("Duplicate language tags", tags.distinct(), tags)
    }

    @Test
    fun languageOverrideSurvivesRecreationAndCanReturnToSystemDefault() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var originalTags = ""
            scenario.onActivity {
                originalTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            }
            try {
                scenario.onActivity { selectAppLanguage("en") }
                awaitLanguage(scenario, "en")
                var englishLabel = ""
                scenario.onActivity { englishLabel = it.getString(R.string.language_title) }
                scenario.onActivity { selectAppLanguage("fr") }
                awaitLanguage(scenario, "fr")
                scenario.recreate()
                awaitLanguage(scenario, "fr")
                scenario.onActivity {
                    assertEquals("Langue", it.getString(R.string.language_title))
                    assertTrue(it.getString(R.string.language_title) != englishLabel)
                }
                scenario.onActivity { selectAppLanguage("") }
                awaitLanguage(scenario, "")
            } finally {
                scenario.onActivity {
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(originalTags),
                    )
                }
            }
        }
    }

    private fun awaitLanguage(scenario: ActivityScenario<MainActivity>, tag: String) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        var matches = false
        do {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val selected = selectedAppLanguageTag()
                val resourceLanguage = activity.resources.configuration.locales[0].language
                val platformTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activity.getSystemService(LocaleManager::class.java)
                        .applicationLocales.toLanguageTags()
                } else selected
                matches = selected == tag && platformTag == tag &&
                    (tag.isEmpty() || resourceLanguage == tag)
            }
            if (!matches) SystemClock.sleep(100)
        } while (!matches && SystemClock.elapsedRealtime() < deadline)
        assertTrue("App, native settings, and resources did not agree on locale '$tag'", matches)
    }
}
