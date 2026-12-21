package com.sagedial.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sagedial.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sagedial_prefs")

enum class WhatsAppPreference(val label: String) {
    ALWAYS_ASK("Always ask"),
    REGULAR("WhatsApp"),
    BUSINESS("WhatsApp Business")
}

data class UserSettings(
    val defaultCountryIso: String = "IN",
    val whatsAppPreference: WhatsAppPreference = WhatsAppPreference.ALWAYS_ASK,
    val directCallEnabled: Boolean = true,
    val defaultSimId: String? = null, // null = Always ask on dual SIM
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val templates: List<String> = DEFAULT_TEMPLATES,
    val favouriteNumbers: Set<String> = emptySet(),
    val speedDial: Map<Int, String> = emptyMap() // slot 2..9 -> phone number
) {
    val defaultCountry: CountryCode
        get() = CountryCodes.byIso(defaultCountryIso)

    companion object {
        val DEFAULT_TEMPLATES = listOf(
            "Hi",
            "I tried calling you",
            "Please share your location",
            "Call me when you're free"
        )
    }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_COUNTRY_ISO = stringPreferencesKey("default_country_iso")
        val WHATSAPP_PREF = stringPreferencesKey("whatsapp_pref")
        val DIRECT_CALL_ENABLED = booleanPreferencesKey("direct_call_enabled")
        val DEFAULT_SIM_ID = stringPreferencesKey("default_sim_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val TEMPLATES_SERIALIZED = stringPreferencesKey("templates_serialized")
        val FAVOURITES_SERIALIZED = stringPreferencesKey("favourites_serialized")
        val SPEED_DIAL_SERIALIZED = stringPreferencesKey("speed_dial_serialized")
    }

    private val delimiter = "\u001F"

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val templatesRaw = prefs[Keys.TEMPLATES_SERIALIZED]
        val templates = if (templatesRaw.isNullOrEmpty()) {
            UserSettings.DEFAULT_TEMPLATES
        } else {
            templatesRaw.split(delimiter).filter { it.isNotBlank() }
        }

        val favourites = prefs[Keys.FAVOURITES_SERIALIZED]
            ?.split(delimiter)
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()

        val speedDial = prefs[Keys.SPEED_DIAL_SERIALIZED]
            ?.split(delimiter)
            ?.mapNotNull { entry ->
                val parts = entry.split("=", limit = 2)
                val slot = parts.getOrNull(0)?.toIntOrNull()
                val num = parts.getOrNull(1)?.trim()
                if (slot != null && slot in 2..9 && !num.isNullOrBlank()) slot to num else null
            }
            ?.toMap()
            ?: emptyMap()

        UserSettings(
            defaultCountryIso = prefs[Keys.DEFAULT_COUNTRY_ISO] ?: "IN",
            whatsAppPreference = prefs[Keys.WHATSAPP_PREF]?.let { name ->
                WhatsAppPreference.entries.find { it.name == name }
            } ?: WhatsAppPreference.ALWAYS_ASK,
            directCallEnabled = prefs[Keys.DIRECT_CALL_ENABLED] ?: true,
            defaultSimId = prefs[Keys.DEFAULT_SIM_ID]?.takeIf { it.isNotBlank() },
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.find { it.name == name }
            } ?: ThemeMode.SYSTEM,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            templates = templates,
            favouriteNumbers = favourites,
            speedDial = speedDial
        )
    }

    suspend fun setDefaultCountry(iso: String) {
        context.dataStore.edit { it[Keys.DEFAULT_COUNTRY_ISO] = iso }
    }

    suspend fun setWhatsAppPreference(pref: WhatsAppPreference) {
        context.dataStore.edit { it[Keys.WHATSAPP_PREF] = pref.name }
    }

    suspend fun setDirectCallEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DIRECT_CALL_ENABLED] = enabled }
    }

    suspend fun setDefaultSimId(simId: String?) {
        context.dataStore.edit { prefs ->
            if (simId.isNullOrBlank()) {
                prefs.remove(Keys.DEFAULT_SIM_ID)
            } else {
                prefs[Keys.DEFAULT_SIM_ID] = simId
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun addTemplate(template: String) {
        val cleaned = template.trim()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TEMPLATES_SERIALIZED]
                ?.split(delimiter)
                ?.filter { it.isNotBlank() }
                ?.toMutableList()
                ?: UserSettings.DEFAULT_TEMPLATES.toMutableList()
            if (!current.contains(cleaned)) {
                current.add(cleaned)
                prefs[Keys.TEMPLATES_SERIALIZED] = current.joinToString(delimiter)
            }
        }
    }

    suspend fun removeTemplate(template: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TEMPLATES_SERIALIZED]
                ?.split(delimiter)
                ?.filter { it.isNotBlank() }
                ?.toMutableList()
                ?: UserSettings.DEFAULT_TEMPLATES.toMutableList()
            current.remove(template)
            prefs[Keys.TEMPLATES_SERIALIZED] = current.joinToString(delimiter)
        }
    }

    suspend fun toggleFavourite(normalizedDigits: String) {
        val key = normalizedDigits.filter { it.isDigit() }.takeLast(10)
        if (key.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FAVOURITES_SERIALIZED]
                ?.split(delimiter)
                ?.filter { it.isNotBlank() }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (!current.add(key)) {
                current.remove(key)
            }
            prefs[Keys.FAVOURITES_SERIALIZED] = current.joinToString(delimiter)
        }
    }

    suspend fun setSpeedDial(slot: Int, phoneNumber: String?) {
        if (slot !in 2..9) return
        context.dataStore.edit { prefs ->
            val map = prefs[Keys.SPEED_DIAL_SERIALIZED]
                ?.split(delimiter)
                ?.mapNotNull { entry ->
                    val parts = entry.split("=", limit = 2)
                    val s = parts.getOrNull(0)?.toIntOrNull()
                    val n = parts.getOrNull(1)?.trim()
                    if (s != null && s in 2..9 && !n.isNullOrBlank()) s to n else null
                }
                ?.toMap()
                ?.toMutableMap()
                ?: mutableMapOf()
            val cleaned = phoneNumber?.trim()
            if (cleaned.isNullOrEmpty()) {
                map.remove(slot)
            } else {
                map[slot] = cleaned
            }
            prefs[Keys.SPEED_DIAL_SERIALIZED] = map.entries
                .sortedBy { it.key }
                .joinToString(delimiter) { "${it.key}=${it.value}" }
        }
    }
}
