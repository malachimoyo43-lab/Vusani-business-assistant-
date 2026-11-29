package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.RegionSettings
import com.example.data.model.ListingReview
import com.example.data.model.MarketplaceListing
import com.example.data.model.UiState
import com.example.ui.components.ApprovalBadge
import com.example.ui.components.Base64Image
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusChip
import com.example.ui.theme.WarmGold
import com.example.viewmodel.MarketplaceViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingDetailScreen(
    listingId: String,
    currentUserId: String,
    currentUserName: String,
    viewModel: MarketplaceViewModel,
    regionSettings: RegionSettings,
    onBack: () -> Unit,
    onMessageSeller: (MarketplaceListing) -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(listingId) {
        viewModel.openListingDetail(listingId)
    }

    val listingState by viewModel.selectedListingState.collectAsStateWithLifecycle()
    val reviewsState by viewModel.selectedListingReviews.collectAsStateWithLifecycle()
    val banner by viewModel.actionBanner.collectAsStateWithLifecycle()
    val actionBusy by viewModel.actionInProgress.collectAsStateWithLifecycle()

    var showOrderDialog by remember { mutableStateOf(false) }
    var reviewRating by remember { mutableIntStateOf(5) }
    var reviewComment by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Listing Details") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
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
            when (val state = listingState) {
                is UiState.Loading -> LoadingStateView("Loading listing...")
                is UiState.Error -> ErrorStateView(message = state.message)
                is UiState.Success -> {
                    val listing = state.data
                    if (listing == null) {
                        ErrorStateView(message = "Listing not found.")
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item {
                                FeedbackBanner(banner = banner, onDismiss = viewModel::clearBanner)
                            }

                            item {
                                if (listing.imagePayloads.isEmpty()) {
                                    Base64Image(
                                        dataUri = null,
                                        contentDescription = listing.title,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(230.dp)
                                            .clip(MaterialTheme.shapes.large)
                                    )
                                } else {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(listing.imagePayloads) { payload ->
                                            Base64Image(
                                                dataUri = payload,
                                                contentDescription = listing.title,
                                                modifier = Modifier
                                                    .size(width = 280.dp, height = 220.dp)
                                                    .clip(MaterialTheme.shapes.large)
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusChip(
                                            label = "${listing.parsedType.label} · ${listing.category}",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        ApprovalBadge(listing.parsedStatus)
                                    }

                                    Text(
                                        text = listing.title,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = regionSettings.formatCurrency(listing.price, listing.currency),
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.Star,
                                                contentDescription = "Average Rating",
                                                tint = WarmGold,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = if (listing.reviewCount > 0) {
                                                    "${String.format(Locale.US, "%.1f", listing.averageRating)} (${listing.reviewCount} reviews)"
                                                } else "No reviews yet",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }

                                    Text(
                                        text = "Offered by ${listing.sellerBusinessName?.ifBlank { null } ?: listing.sellerName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                                    Text(
                                        text = "Description",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = listing.description,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }

                            if (listing.sellerId != currentUserId) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onMessageSeller(listing) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(50.dp)
                                                .testTag("message_seller_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Message Seller")
                                        }
                                        Button(
                                            onClick = { showOrderDialog = true },
                                            enabled = !actionBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(50.dp)
                                                .testTag("request_order_button")
                                        ) {
                                            Icon(Icons.Filled.ShoppingBag, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Request Order")
                                        }
                                    }
                                }
                            }

                            // Review Composer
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
                                            text = "Leave a Review & Rating",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            for (star in 1..5) {
                                                Icon(
                                                    imageVector = if (star <= reviewRating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                                    contentDescription = "Rate $star stars",
                                                    tint = WarmGold,
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clickable { reviewRating = star }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = reviewComment,
                                            onValueChange = { reviewComment = it },
                                            label = { Text("Share your experience") },
                                            minLines = 2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("review_comment_input")
                                        )
                                        Button(
                                            onClick = {
                                                viewModel.submitReview(
                                                    listingId = listing.id,
                                                    reviewerName = currentUserName,
                                                    rating = reviewRating,
                                                    comment = reviewComment
                                                )
                                                reviewComment = ""
                                            },
                                            enabled = !actionBusy && reviewComment.isNotBlank(),
                                            modifier = Modifier.testTag("submit_review_button")
                                        ) {
                                            Text("Post Review")
                                        }
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "Customer Reviews",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            when (val rState = reviewsState) {
                                is UiState.Success -> {
                                    if (rState.data.isEmpty()) {
                                        item {
                                            Text(
                                                text = "Be the first to review this listing.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    } else {
                                        items(rState.data, key = { it.id }) { review ->
                                            ReviewCard(review, regionSettings)
                                        }
                                    }
                                }
                                is UiState.Loading -> item {
                                    Text("Loading reviews...", style = MaterialTheme.typography.bodySmall)
                                }
                                is UiState.Error -> item {
                                    Text(rState.message, color = MaterialTheme.colorScheme.error)
                                }
                            }

                            item { Spacer(Modifier.height(16.dp)) }
                        }

                        if (showOrderDialog) {
                            OrderRequestDialog(
                                listing = listing,
                                regionSettings = regionSettings,
                                onDismiss = { showOrderDialog = false },
                                onConfirm = { qty, note ->
                                    viewModel.placeOrder(listing, currentUserName, qty, note)
                                    showOrderDialog = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(review: ListingReview, regionSettings: RegionSettings) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(review.reviewerName, style = MaterialTheme.typography.titleSmall)
                Row {
                    repeat(review.rating.toInt().coerceIn(1, 5)) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = WarmGold,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            Text(review.comment, style = MaterialTheme.typography.bodyMedium)
            review.createdAt?.toDate()?.time?.let { millis ->
                Text(
                    text = regionSettings.formatDate(millis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OrderRequestDialog(
    listing: MarketplaceListing,
    regionSettings: RegionSettings,
    onDismiss: () -> Unit,
    onConfirm: (Int, String) -> Unit
) {
    var quantityText by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }
    val qty = quantityText.toIntOrNull()?.coerceIn(1, 1000) ?: 1
    val total = listing.price * qty

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request Order") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = listing.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 4) {
                            quantityText = input
                        }
                    },
                    label = { Text("Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Delivery or inquiry note (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Estimated Total: ${regionSettings.formatCurrency(total, listing.currency)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(qty, note) },
                modifier = Modifier.testTag("confirm_order_button")
            ) {
                Text("Send Order Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
