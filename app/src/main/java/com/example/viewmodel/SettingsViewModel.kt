package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.MeasurementUnit
import com.example.core.RegionPreferencesRepository
import com.example.core.RegionSettings
import com.example.core.ThemePreference
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: RegionPreferencesRepository
) : ViewModel() {

    val regionSettings: StateFlow<RegionSettings> = preferencesRepository.regionSettingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = RegionSettings()
        )

    fun toggleDarkTheme(currentlyDark: Boolean) {
        viewModelScope.launch {
            val next = if (currentlyDark) ThemePreference.LIGHT else ThemePreference.DARK
            preferencesRepository.updateThemePreference(next)
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.updateThemePreference(pref)
        }
    }

    fun setCountry(country: String) {
        viewModelScope.launch {
            preferencesRepository.updateCountry(country)
        }
    }

    fun setCurrency(currency: String) {
        viewModelScope.launch {
            preferencesRepository.updateCurrency(currency)
        }
    }

    fun setLocale(localeTag: String) {
        viewModelScope.launch {
            preferencesRepository.updateLocale(localeTag)
        }
    }

    fun setMeasurementUnit(unit: MeasurementUnit) {
        viewModelScope.launch {
            preferencesRepository.updateMeasurementUnit(unit)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateNotificationsEnabled(enabled)
        }
    }
}
