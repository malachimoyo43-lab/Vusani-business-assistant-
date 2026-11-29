package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.RegionSettings
import com.example.data.model.ApprovalStatus
import com.example.data.model.MarketplaceListing
import com.example.data.model.UiState
import com.example.ui.components.ApprovalBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.LoadingStateView
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusRejected
import com.example.viewmodel.SellerDashboardViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminModerationScreen(
    viewModel: SellerDashboardViewModel,
    regionSettings: RegionSettings,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminListingsState by viewModel.adminListingsState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admin Moderation") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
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
            if (!isAdmin) {
                ErrorStateView("Restricted: Authorized administrators only.")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 780.dp)
                        .padding(horizontal = 16.dp)
                ) {
                    FeedbackBanner(banner = feedback, onDismiss = viewModel::clearFeedback)
                    Spacer(Modifier.height(8.dp))

                    when (val state = adminListingsState) {
                        is UiState.Loading -> LoadingStateView("Loading moderation queue...")
                        is UiState.Error -> ErrorStateView(state.message)
                        is UiState.Success -> {
                            if (state.data.isEmpty()) {
                                EmptyStateCard(
                                    icon = Icons.Filled.AdminPanelSettings,
                                    title = "No Listings to Moderate",
                                    subtitle = "Marketplace listings submitted by sellers will appear here."
                                )
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(state.data, key = { it.id }) { listing ->
                                        ModerationItemCard(
                                            listing = listing,
                                            regionSettings = regionSettings,
                                            isSaving = isSaving,
                                            onApprove = { note ->
                                                viewModel.moderateListing(listing.id, ApprovalStatus.APPROVED, note)
                                            },
                                            onReject = { note ->
                                                viewModel.moderateListing(listing.id, ApprovalStatus.REJECTED, note)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModerationItemCard(
    listing: MarketplaceListing,
    regionSettings: RegionSettings,
    isSaving: Boolean,
    onApprove: (String?) -> Unit,
    onReject: (String?) -> Unit
) {
    var note by remember(listing.id) { mutableStateOf(listing.moderationNote ?: "") }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = listing.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                ApprovalBadge(listing.parsedStatus)
            }
            Text(
                text = "Seller: ${listing.sellerBusinessName ?: listing.sellerName} · ${listing.category} · ${regionSettings.formatCurrency(listing.price, listing.currency)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = listing.description,
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Moderation note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onApprove(note.takeIf { it.isNotBlank() }) },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusApproved),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Approve")
                }
                OutlinedButton(
                    onClick = { onReject(note.takeIf { it.isNotBlank() }) },
                    enabled = !isSaving,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRejected),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reject")
                }
            }
        }
    }
}
