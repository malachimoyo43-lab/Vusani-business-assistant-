package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.RegionSettings
import com.example.data.model.ApprovalStatus
import com.example.data.model.MarketplaceListing
import com.example.data.model.MarketplaceOrder
import com.example.data.model.OrderStatus
import com.example.data.model.UiState
import com.example.ui.components.ApprovalBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateView
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.KpiCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.OrderStatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusApproved
import com.example.ui.theme.StatusPending
import com.example.viewmodel.SellerDashboardViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerDashboardScreen(
    viewModel: SellerDashboardViewModel,
    defaultDisplayName: String,
    regionSettings: RegionSettings,
    onOpenAdminModeration: () -> Unit,
    onOpenCreateListing: () -> Unit
) {
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val listingsState by viewModel.sellerListingsState.collectAsStateWithLifecycle()
    val sellerOrdersState by viewModel.sellerOrdersState.collectAsStateWithLifecycle()
    val buyerOrdersState by viewModel.buyerOrdersState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val csvPreview by viewModel.csvPreview.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var pendingCsvToSave by remember { mutableStateOf<String?>(null) }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingCsvToSave
        if (uri != null && content != null) {
            viewModel.saveCsvToUri(uri, content)
        }
        pendingCsvToSave = null
    }

    val listings = (listingsState as? UiState.Success)?.data ?: emptyList()
    val sellerOrders = (sellerOrdersState as? UiState.Success)?.data ?: emptyList()
    val buyerOrders = (buyerOrdersState as? UiState.Success)?.data ?: emptyList()

    val totalListings = listings.size
    val approvedListings = listings.count { it.approvalStatus == ApprovalStatus.APPROVED.name }
    val pendingListings = listings.count { it.approvalStatus == ApprovalStatus.PENDING.name }
    val pendingOrdersCount = sellerOrders.count { it.parsedStatus == OrderStatus.PENDING }
    val recentSalesCount = sellerOrders.count {
        it.parsedStatus == OrderStatus.CONFIRMED ||
            it.parsedStatus == OrderStatus.SHIPPED ||
            it.parsedStatus == OrderStatus.COMPLETED
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Seller Dashboard",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Manage listings, customer orders & CSV reports",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isAdmin) {
                        OutlinedButton(
                            onClick = onOpenAdminModeration,
                            modifier = Modifier.testTag("open_admin_moderation_button")
                        ) {
                            Icon(
                                Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Admin")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FeedbackBanner(banner = feedback, onDismiss = viewModel::clearFeedback)
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Overview") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Orders (${sellerOrders.size})") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Profile") }
                )
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiCard(
                                    title = "Total Listings",
                                    value = regionSettings.formatNumber(totalListings),
                                    icon = Icons.Filled.Inventory2,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Approved",
                                    value = regionSettings.formatNumber(approvedListings),
                                    icon = Icons.Filled.CheckCircle,
                                    accentColor = StatusApproved,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Pending",
                                    value = regionSettings.formatNumber(pendingListings),
                                    icon = Icons.Filled.PendingActions,
                                    accentColor = StatusPending,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // CSV Report Export Card
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.TableChart,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Seller Performance CSV Report",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "Export total listings ($totalListings), pending orders ($pendingOrdersCount), and recent sales performance ($recentSalesCount orders) as a spreadsheet-ready CSV.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.generateCsvReport(regionSettings) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("generate_csv_report_button")
                                        ) {
                                            Icon(
                                                Icons.Filled.TableChart,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Generate CSV")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val csv = viewModel.generateCsvReport(regionSettings)
                                                pendingCsvToSave = csv
                                                saveCsvLauncher.launch("vusani_seller_report.csv")
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("save_csv_report_button")
                                        ) {
                                            Icon(
                                                Icons.Filled.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Save CSV")
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "My Listings",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = onOpenCreateListing) {
                                    Text("+ New Listing")
                                }
                            }
                        }

                        when (val lState = listingsState) {
                            is UiState.Loading -> item { LoadingStateView("Loading your listings...") }
                            is UiState.Error -> item { ErrorStateView(lState.message) }
                            is UiState.Success -> {
                                if (lState.data.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Filled.Inventory2,
                                            title = "No Listings Created",
                                            subtitle = "Publish your first product or service to start receiving orders.",
                                            actionLabel = "Create Listing",
                                            onAction = onOpenCreateListing
                                        )
                                    }
                                } else {
                                    items(lState.data, key = { it.id }) { listing ->
                                        SellerListingRow(
                                            listing = listing,
                                            regionSettings = regionSettings,
                                            onDelete = { viewModel.deleteOwnListing(listing.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(
                                text = "Incoming Customer Orders",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (sellerOrders.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.PendingActions,
                                    title = "No Incoming Orders",
                                    subtitle = "Customer order requests for your listings will appear here."
                                )
                            }
                        } else {
                            items(sellerOrders, key = { it.id }) { order ->
                                SellerOrderCard(
                                    order = order,
                                    regionSettings = regionSettings,
                                    isSaving = isSaving,
                                    onUpdateStatus = { next ->
                                        viewModel.updateOrderStatus(order.id, next)
                                    }
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "My Purchase Requests (${buyerOrders.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(buyerOrders, key = { "buy_${it.id}" }) { order ->
                            BuyerOrderCard(
                                order = order,
                                regionSettings = regionSettings,
                                isSaving = isSaving,
                                onCancel = {
                                    viewModel.updateOrderStatus(order.id, OrderStatus.CANCELLED)
                                }
                            )
                        }
                    }
                }

                2 -> {
                    val existingProfile = (profileState as? UiState.Success)?.data
                    BusinessProfileEditor(
                        defaultDisplayName = defaultDisplayName,
                        existingDisplayName = existingProfile?.displayName ?: defaultDisplayName,
                        existingUsername = existingProfile?.username ?: "",
                        existingBusinessName = existingProfile?.businessName ?: "",
                        existingDescription = existingProfile?.businessDescription ?: "",
                        existingCategory = existingProfile?.businessCategory ?: "",
                        existingLocation = existingProfile?.location ?: regionSettings.country,
                        existingWebsite = existingProfile?.websiteOrSocial ?: "",
                        isSaving = isSaving,
                        onSave = viewModel::saveBusinessProfile
                    )
                }
            }
        }
    }

    if (csvPreview != null) {
        val csv = csvPreview!!
        AlertDialog(
            onDismissRequest = viewModel::dismissCsvPreview,
            title = { Text("Seller CSV Report Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Includes total listings, pending orders, and recent sales performance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth().height(260.dp)
                    ) {
                        LazyColumn(contentPadding = PaddingValues(10.dp)) {
                            item {
                                Text(
                                    text = csv,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.shareCsvReport(csv)
                        viewModel.dismissCsvPreview()
                    },
                    modifier = Modifier.testTag("share_csv_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share CSV")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        pendingCsvToSave = csv
                        saveCsvLauncher.launch("vusani_seller_report.csv")
                    }) {
                        Text("Save File")
                    }
                    TextButton(onClick = viewModel::dismissCsvPreview) {
                        Text("Close")
                    }
                }
            }
        )
    }
}

@Composable
private fun SellerListingRow(
    listing: MarketplaceListing,
    regionSettings: RegionSettings,
    onDelete: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = listing.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    ApprovalBadge(listing.parsedStatus)
                }
                Text(
                    text = "${listing.category} · ${regionSettings.formatCurrency(listing.price, listing.currency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listing.moderationNote?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = "Note: $note",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete listing",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SellerOrderCard(
    order: MarketplaceOrder,
    regionSettings: RegionSettings,
    isSaving: Boolean,
    onUpdateStatus: (OrderStatus) -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = order.listingTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                OrderStatusBadge(order.parsedStatus)
            }
            Text(
                text = "Customer: ${order.buyerName} · Qty ${order.quantity} · ${regionSettings.formatCurrency(order.totalAmount, order.currency)}",
                style = MaterialTheme.typography.bodySmall
            )
            order.note?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = "Note: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (order.parsedStatus != OrderStatus.COMPLETED && order.parsedStatus != OrderStatus.CANCELLED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (order.parsedStatus == OrderStatus.PENDING) {
                        Button(
                            onClick = { onUpdateStatus(OrderStatus.CONFIRMED) },
                            enabled = !isSaving
                        ) { Text("Confirm") }
                    }
                    if (order.parsedStatus == OrderStatus.CONFIRMED) {
                        Button(
                            onClick = { onUpdateStatus(OrderStatus.SHIPPED) },
                            enabled = !isSaving
                        ) { Text("Mark Shipped") }
                    }
                    if (order.parsedStatus == OrderStatus.CONFIRMED || order.parsedStatus == OrderStatus.SHIPPED) {
                        Button(
                            onClick = { onUpdateStatus(OrderStatus.COMPLETED) },
                            enabled = !isSaving
                        ) { Text("Complete") }
                    }
                    OutlinedButton(
                        onClick = { onUpdateStatus(OrderStatus.CANCELLED) },
                        enabled = !isSaving
                    ) { Text("Cancel") }
                }
            }
        }
    }
}

@Composable
private fun BuyerOrderCard(
    order: MarketplaceOrder,
    regionSettings: RegionSettings,
    isSaving: Boolean,
    onCancel: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(order.listingTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Seller: ${order.sellerName} · Qty ${order.quantity} · ${regionSettings.formatCurrency(order.totalAmount, order.currency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OrderStatusBadge(order.parsedStatus)
                if (order.parsedStatus == OrderStatus.PENDING) {
                    TextButton(onClick = onCancel, enabled = !isSaving) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessProfileEditor(
    defaultDisplayName: String,
    existingDisplayName: String,
    existingUsername: String,
    existingBusinessName: String,
    existingDescription: String,
    existingCategory: String,
    existingLocation: String,
    existingWebsite: String,
    isSaving: Boolean,
    onSave: (String, String, String, String, String, String, String) -> Unit
) {
    var displayName by remember(existingDisplayName) { mutableStateOf(existingDisplayName.ifBlank { defaultDisplayName }) }
    var username by remember(existingUsername) { mutableStateOf(existingUsername) }
    var businessName by remember(existingBusinessName) { mutableStateOf(existingBusinessName) }
    var description by remember(existingDescription) { mutableStateOf(existingDescription) }
    var category by remember(existingCategory) { mutableStateOf(existingCategory) }
    var location by remember(existingLocation) { mutableStateOf(existingLocation) }
    var website by remember(existingWebsite) { mutableStateOf(existingWebsite) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = businessName,
                onValueChange = { businessName = it },
                label = { Text("Business Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_business_name_input")
            )
        }
        item {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Owner / Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_display_name_input")
            )
        }
        item {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Public Username (min 2 chars)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_username_input")
            )
        }
        item {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Business Description") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("profile_description_input")
            )
        }
        item {
            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text("Business Category") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_category_input")
            )
        }
        item {
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Location (City, Country)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_location_input")
            )
        }
        item {
            OutlinedTextField(
                value = website,
                onValueChange = { website = it },
                label = { Text("Website or Social Media Link") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_website_input")
            )
        }
        item {
            Button(
                onClick = {
                    onSave(displayName, username, businessName, description, category, location, website)
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_profile_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Text("Save Business Profile")
                }
            }
        }
    }
}
