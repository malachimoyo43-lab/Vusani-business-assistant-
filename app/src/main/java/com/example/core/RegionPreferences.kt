package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Date
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vusani_region_settings")

enum class ThemePreference {
    SYSTEM, LIGHT, DARK
}

enum class MeasurementUnit(val label: String) {
    METRIC("Metric (kg, km)"),
    IMPERIAL("Imperial (lb, mi)")
}

data class RegionOption(
    val countryName: String,
    val countryCode: String,
    val defaultCurrency: String,
    val defaultLocaleTag: String
)

data class CurrencyOption(
    val code: String,
    val displayName: String,
    val symbolFallback: String
)

data class RegionSettings(
    val country: String = "Zimbabwe",
    val currency: String = "USD",
    val localeTag: String = Locale.getDefault().toLanguageTag(),
    val measurementUnit: MeasurementUnit = MeasurementUnit.METRIC,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val notificationsEnabled: Boolean = true
) {
    val locale: Locale
        get() = Locale.forLanguageTag(localeTag).takeIf { it.language.isNotBlank() } ?: Locale.getDefault()

    fun formatCurrency(amount: Double, overrideCurrencyCode: String? = null): String {
        val code = (overrideCurrencyCode ?: currency).uppercase(Locale.US)
        return try {
            if (code == "ZWG") {
                val nf = NumberFormat.getNumberInstance(locale).apply {
                    minimumFractionDigits = 2
                    maximumFractionDigits = 2
                }
                "ZiG ${nf.format(amount)}"
            } else {
                val nf = NumberFormat.getCurrencyInstance(locale)
                nf.currency = Currency.getInstance(code)
                nf.format(amount)
            }
        } catch (_: Exception) {
            val symbol = SUPPORTED_CURRENCIES.firstOrNull { it.code == code }?.symbolFallback ?: code
            "$symbol ${String.format(Locale.US, "%.2f", amount)}"
        }
    }

    fun formatNumber(value: Number): String {
        return try {
            NumberFormat.getNumberInstance(locale).format(value)
        } catch (_: Exception) {
            value.toString()
        }
    }

    fun formatDate(millis: Long): String {
        return try {
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(millis))
        } catch (_: Exception) {
            Date(millis).toString()
        }
    }

    fun formatDateTime(millis: Long): String {
        return try {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(millis))
        } catch (_: Exception) {
            Date(millis).toString()
        }
    }

    fun formatWeight(kg: Double): String {
        return if (measurementUnit == MeasurementUnit.METRIC) {
            "${formatNumber(String.format(Locale.US, "%.1f", kg).toDouble())} kg"
        } else {
            val lbs = kg * 2.20462
            "${formatNumber(String.format(Locale.US, "%.1f", lbs).toDouble())} lb"
        }
    }

    fun formatDistance(km: Double): String {
        return if (measurementUnit == MeasurementUnit.METRIC) {
            "${formatNumber(String.format(Locale.US, "%.1f", km).toDouble())} km"
        } else {
            val miles = km * 0.621371
            "${formatNumber(String.format(Locale.US, "%.1f", miles).toDouble())} mi"
        }
    }
}

val SUPPORTED_CURRENCIES = listOf(
    CurrencyOption("USD", "US Dollar (USD)", "$"),
    CurrencyOption("ZWG", "Zimbabwe Gold (ZWG)", "ZiG"),
    CurrencyOption("ZAR", "South African Rand (ZAR)", "R"),
    CurrencyOption("BWP", "Botswana Pula (BWP)", "P"),
    CurrencyOption("GBP", "British Pound (GBP)", "£"),
    CurrencyOption("EUR", "Euro (EUR)", "€"),
    CurrencyOption("NGN", "Nigerian Naira (NGN)", "₦"),
    CurrencyOption("KES", "Kenyan Shilling (KES)", "KSh"),
    CurrencyOption("INR", "Indian Rupee (INR)", "₹"),
    CurrencyOption("CAD", "Canadian Dollar (CAD)", "CA$"),
    CurrencyOption("AUD", "Australian Dollar (AUD)", "A$")
)

val SUPPORTED_COUNTRIES = listOf(
    RegionOption("Zimbabwe", "ZW", "USD", "en-ZW"),
    RegionOption("South Africa", "ZA", "ZAR", "en-ZA"),
    RegionOption("Botswana", "BW", "BWP", "en-BW"),
    RegionOption("Nigeria", "NG", "NGN", "en-NG"),
    RegionOption("Kenya", "KE", "KES", "en-KE"),
    RegionOption("United Kingdom", "GB", "GBP", "en-GB"),
    RegionOption("United States", "US", "USD", "en-US"),
    RegionOption("Germany / EU", "DE", "EUR", "de-DE"),
    RegionOption("India", "IN", "INR", "en-IN"),
    RegionOption("Canada", "CA", "CAD", "en-CA"),
    RegionOption("Australia", "AU", "AUD", "en-AU")
)

val SUPPORTED_LOCALES = listOf(
    "en-US" to "English (US)",
    "en-GB" to "English (UK)",
    "en-ZA" to "English (South Africa)",
    "en-ZW" to "English (Zimbabwe)",
    "en-NG" to "English (Nigeria)",
    "en-KE" to "English (Kenya)",
    "en-IN" to "English (India)",
    "en-CA" to "English (Canada)",
    "en-AU" to "English (Australia)",
    "fr-FR" to "French (France)",
    "pt-PT" to "Portuguese"
)

class RegionPreferencesRepository(private val context: Context) {

    private object Keys {
        val COUNTRY = stringPreferencesKey("country")
        val CURRENCY = stringPreferencesKey("currency")
        val LOCALE_TAG = stringPreferencesKey("locale_tag")
        val MEASUREMENT_UNIT = stringPreferencesKey("measurement_unit")
        val THEME_PREF = stringPreferencesKey("theme_preference")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    }

    private fun defaultFromDeviceLocale(): RegionSettings {
        val sysLocale = Locale.getDefault()
        val matchedCountry = SUPPORTED_COUNTRIES.firstOrNull {
            it.countryCode.equals(sysLocale.country, ignoreCase = true)
        }
        val defaultCountry = matchedCountry?.countryName ?: sysLocale.displayCountry.ifBlank { "Zimbabwe" }
        val defaultCurrency = matchedCountry?.defaultCurrency ?: "USD"
        val defaultUnit = if (sysLocale.country.equals("US", ignoreCase = true)) {
            MeasurementUnit.IMPERIAL
        } else {
            MeasurementUnit.METRIC
        }
        return RegionSettings(
            country = defaultCountry,
            currency = defaultCurrency,
            localeTag = sysLocale.toLanguageTag(),
            measurementUnit = defaultUnit,
            themePreference = ThemePreference.SYSTEM,
            notificationsEnabled = true
        )
    }

    val regionSettingsFlow: Flow<RegionSettings> = context.dataStore.data.map { prefs ->
        val fallback = defaultFromDeviceLocale()
        val unitName = prefs[Keys.MEASUREMENT_UNIT]
        val themeName = prefs[Keys.THEME_PREF]
        RegionSettings(
            country = prefs[Keys.COUNTRY] ?: fallback.country,
            currency = prefs[Keys.CURRENCY] ?: fallback.currency,
            localeTag = prefs[Keys.LOCALE_TAG] ?: fallback.localeTag,
            measurementUnit = enumValues<MeasurementUnit>().firstOrNull { it.name == unitName }
                ?: fallback.measurementUnit,
            themePreference = enumValues<ThemePreference>().firstOrNull { it.name == themeName }
                ?: fallback.themePreference,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true
        )
    }

    suspend fun updateCountry(country: String) {
        context.dataStore.edit { it[Keys.COUNTRY] = country }
    }

    suspend fun updateCurrency(currency: String) {
        context.dataStore.edit { it[Keys.CURRENCY] = currency }
    }

    suspend fun updateLocale(localeTag: String) {
        context.dataStore.edit { it[Keys.LOCALE_TAG] = localeTag }
    }

    suspend fun updateMeasurementUnit(unit: MeasurementUnit) {
        context.dataStore.edit { it[Keys.MEASUREMENT_UNIT] = unit.name }
    }

    suspend fun updateThemePreference(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME_PREF] = theme.name }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }
}
