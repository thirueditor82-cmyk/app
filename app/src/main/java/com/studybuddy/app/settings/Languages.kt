package com.studybuddy.app.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** Languages with a translated UI. Buddy itself replies in any language the learner writes in. */
data class AppLanguage(val tag: String, val nativeName: String, val englishName: String)

object Languages {
    val all = listOf(
        AppLanguage("en", "English", "English"),
        AppLanguage("ta", "தமிழ்", "Tamil"),
        AppLanguage("hi", "हिन्दी", "Hindi"),
        AppLanguage("es", "Español", "Spanish"),
    )

    fun find(tag: String) = all.firstOrNull { it.tag == tag } ?: all.first()
    fun englishName(tag: String) = find(tag).englishName

    /** "English · தமிழ்" style label used in Settings. */
    fun label(tag: String): String {
        val lang = find(tag)
        return if (lang.tag == "en") "English" else "${lang.nativeName} · ${lang.englishName}"
    }

    /** Switches the app's UI language (stored by AppCompat; the activity is recreated). */
    fun apply(tag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }
}
