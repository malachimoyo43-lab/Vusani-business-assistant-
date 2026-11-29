package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.core.MeasurementUnit
import com.example.core.NotificationHelper
import com.example.core.RegionSettings
import com.example.core.SUPPORTED_COUNTRIES
import com.example.core.SUPPORTED_CURRENCIES
import com.example.core.SUPPORTED_LOCALES
import com.example.core.ThemePreference
import com.example.viewmodel.AuthManager
import com.example.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel,
    regionSettings: RegionSettings,
    accountLabel: String,
    isCloudSignedIn: Boolean,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var countryExpanded by remember { mutableStateOf(false) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var localeExpanded by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        settingsViewModel.setNotificationsEnabled(granted)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Global Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Appearance",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemePreference.entries.forEach { pref ->
                                    FilterChip(
                                        selected = regionSettings.themePreference == pref,
                                        onClick = { settingsViewModel.setThemePreference(pref) },
                                        label = {
                                            Text(pref.name.lowercase().replaceFirstChar { it.uppercase() })
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Region, Currency & Units",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            // Country
                            ExposedDropdownMenuBox(
                                expanded = countryExpanded,
                                onExpandedChange = { countryExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = regionSettings.country,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Country") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(countryExpanded) },
                                    modifier = Modifier.fillMaxWidth().menuAnchor()
                                )
                                ExposedDropdownMenu(
                                    expanded = countryExpanded,
                                    onDismissRequest = { countryExpanded = false }
                                ) {
                                    SUPPORTED_COUNTRIES.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text("${option.countryName} (${option.defaultCurrency})") },
                                            onClick = {
                                                settingsViewModel.setCountry(option.countryName)
                                                countryExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Currency (USD, ZWG, ZAR, BWP, GBP, EUR, NGN, KES, INR, CAD, AUD)
                            ExposedDropdownMenuBox(
                                expanded = currencyExpanded,
                                onExpandedChange = { currencyExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = SUPPORTED_CURRENCIES.firstOrNull { it.code == regionSettings.currency }?.displayName
                                        ?: regionSettings.currency,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Currency") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyExpanded) },
                                    modifier = Modifier.fillMaxWidth().menuAnchor()
                                )
                                ExposedDropdownMenu(
                                    expanded = currencyExpanded,
                                    onDismissRequest = { currencyExpanded = false }
                                ) {
                                    SUPPORTED_CURRENCIES.forEach { curr ->
                                        DropdownMenuItem(
                                            text = { Text(curr.displayName) },
                                            onClick = {
                                                settingsViewModel.setCurrency(curr.code)
                                                currencyExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Locale
                            ExposedDropdownMenuBox(
                                expanded = localeExpanded,
                                onExpandedChange = { localeExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = SUPPORTED_LOCALES.firstOrNull { it.first == regionSettings.localeTag }?.second
                                        ?: regionSettings.localeTag,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Locale Format") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(localeExpanded) },
                                    modifier = Modifier.fillMaxWidth().menuAnchor()
                                )
                                ExposedDropdownMenu(
                                    expanded = localeExpanded,
                                    onDismissRequest = { localeExpanded = false }
                                ) {
                                    SUPPORTED_LOCALES.forEach { (tag, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                settingsViewModel.setLocale(tag)
                                                localeExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Measurement Units",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MeasurementUnit.entries.forEach { unit ->
                                    FilterChip(
                                        selected = regionSettings.measurementUnit == unit,
                                        onClick = { settingsViewModel.setMeasurementUnit(unit) },
                                        label = { Text(unit.label) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Formatting Preview
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Regional Formatting Preview",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Currency: ${regionSettings.formatCurrency(1250.50)}")
                            Text("Number: ${regionSettings.formatNumber(1250400)}")
                            Text("Date: ${regionSettings.formatDate(System.currentTimeMillis())}")
                            Text("Units: ${regionSettings.formatWeight(10.0)} · ${regionSettings.formatDistance(25.0)}")
                        }
                    }
                }

                // Notifications Toggle
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Message & Order Alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Real-time notifications for Connect messages & order updates",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = regionSettings.notificationsEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        settingsViewModel.setNotificationsEnabled(enabled)
                                    }
                                }
                            )
                        }
                    }
                }

                // Account & Sign Out
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Account",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = accountLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    if (isCloudSignedIn) {
                                        AuthManager.signOut(credentialManager, scope) {
                                            onSignOut()
                                        }
                                    } else {
                                        onSignOut()
                                    }
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (isCloudSignedIn) "Sign Out" else "Switch / Exit Account")
                            }
                        }
                    }
                }
            }
        }
    }
}
