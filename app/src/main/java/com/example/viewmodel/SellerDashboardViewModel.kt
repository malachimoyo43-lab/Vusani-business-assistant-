package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CsvExporter
import com.example.core.NotificationHelper
import com.example.core.RegionSettings
import com.example.data.model.ApprovalStatus
import com.example.data.model.MarketplaceListing
import com.example.data.model.MarketplaceOrder
import com.example.data.model.OrderStatus
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.VusaniRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SellerDashboardVM"

class SellerDashboardViewModel(
    private val repository: VusaniRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _feedback = MutableStateFlow<ActionBanner?>(null)
    val feedback: StateFlow<ActionBanner?> = _feedback.asStateFlow()

    private val _csvPreview = MutableStateFlow<String?>(null)
    val csvPreview: StateFlow<String?> = _csvPreview.asStateFlow()

    var notificationsAllowed: Boolean = true
    private var sellerOrdersInitialized = false
    private val knownSellerOrderStatuses = mutableMapOf<String, String>()
    private var buyerOrdersInitialized = false
    private val knownBuyerOrderStatuses = mutableMapOf<String, String>()

    init {
        viewModelScope.launch {
            _isAdmin.value = repository.checkIsAdmin()
        }
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing profile", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load profile."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val sellerListingsState: StateFlow<UiState<List<MarketplaceListing>>> =
        repository.observeSellerListings(currentUserId)
            .map<List<MarketplaceListing>, UiState<List<MarketplaceListing>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing seller listings", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load your listings."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val sellerOrdersState: StateFlow<UiState<List<MarketplaceOrder>>> =
        repository.observeSellerOrders(currentUserId)
            .onEach { orders ->
                if (!sellerOrdersInitialized) {
                    orders.forEach { knownSellerOrderStatuses[it.id] = it.status }
                    sellerOrdersInitialized = true
                } else if (notificationsAllowed) {
                    orders.forEach { order ->
                        val prev = knownSellerOrderStatuses[order.id]
                        if (prev == null) {
                            NotificationHelper.notifyOrderUpdate(
                                appContext,
                                "New Order Request",
                                "${order.buyerName} requested ${order.quantity}x ${order.listingTitle}",
                                order.id
                            )
                        } else if (prev != order.status) {
                            NotificationHelper.notifyOrderUpdate(
                                appContext,
                                "Order ${order.parsedStatus.label}",
                                "${order.listingTitle} status updated to ${order.parsedStatus.label}",
                                order.id
                            )
                        }
                        knownSellerOrderStatuses[order.id] = order.status
                    }
                }
            }
            .map<List<MarketplaceOrder>, UiState<List<MarketplaceOrder>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing seller orders", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load incoming orders."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val buyerOrdersState: StateFlow<UiState<List<MarketplaceOrder>>> =
        repository.observeBuyerOrders(currentUserId)
            .onEach { orders ->
                if (!buyerOrdersInitialized) {
                    orders.forEach { knownBuyerOrderStatuses[it.id] = it.status }
                    buyerOrdersInitialized = true
                } else if (notificationsAllowed) {
                    orders.forEach { order ->
                        val prev = knownBuyerOrderStatuses[order.id]
                        if (prev != null && prev != order.status) {
                            NotificationHelper.notifyOrderUpdate(
                                appContext,
                                "Order ${order.parsedStatus.label}",
                                "Your order for ${order.listingTitle} is now ${order.parsedStatus.label}",
                                order.id
                            )
                        }
                        knownBuyerOrderStatuses[order.id] = order.status
                    }
                }
            }
            .map<List<MarketplaceOrder>, UiState<List<MarketplaceOrder>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.localizedMessage ?: "Failed to load your purchases."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminListingsState: StateFlow<UiState<List<MarketplaceListing>>> =
        _isAdmin.flatMapLatest { admin ->
            if (!admin) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeAllListingsForAdmin()
                    .map<List<MarketplaceListing>, UiState<List<MarketplaceListing>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        emit(UiState.Error(root.localizedMessage ?: "Failed to load moderation queue."))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun saveBusinessProfile(
        displayName: String,
        username: String,
        businessName: String,
        businessDescription: String,
        businessCategory: String,
        location: String,
        websiteOrSocial: String
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            _feedback.value = null
            val res = repository.saveUserProfile(
                displayName = displayName,
                username = username,
                businessName = businessName,
                businessDescription = businessDescription,
                businessCategory = businessCategory,
                location = location,
                websiteOrSocial = websiteOrSocial
            )
            _isSaving.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = ActionBanner(false, "Business profile saved successfully.")
                },
                onFailure = { e ->
                    _feedback.value = ActionBanner(true, e.localizedMessage ?: "Failed to save profile.")
                }
            )
        }
    }

    fun updateOrderStatus(orderId: String, nextStatus: OrderStatus) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updateOrderStatus(orderId, nextStatus)
            _isSaving.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = ActionBanner(false, "Order marked as ${nextStatus.label}.")
                },
                onFailure = { e ->
                    _feedback.value = ActionBanner(true, e.localizedMessage ?: "Failed to update order.")
                }
            )
        }
    }

    fun deleteOwnListing(listingId: String) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.deleteListing(listingId)
            _isSaving.value = false
            res.fold(
                onSuccess = { _feedback.value = ActionBanner(false, "Listing deleted.") },
                onFailure = { e -> _feedback.value = ActionBanner(true, e.localizedMessage ?: "Delete failed.") }
            )
        }
    }

    fun moderateListing(listingId: String, status: ApprovalStatus, note: String?) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.moderateListing(listingId, status, note)
            _isSaving.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = ActionBanner(false, "Listing marked ${status.label}.")
                },
                onFailure = { e ->
                    _feedback.value = ActionBanner(true, e.localizedMessage ?: "Moderation failed.")
                }
            )
        }
    }

    fun generateCsvReport(regionSettings: RegionSettings): String {
        val profile = (userProfileState.value as? UiState.Success)?.data
        val listings = (sellerListingsState.value as? UiState.Success)?.data ?: emptyList()
        val orders = (sellerOrdersState.value as? UiState.Success)?.data ?: emptyList()
        val csv = CsvExporter.buildSellerReportCsv(profile, listings, orders, regionSettings)
        _csvPreview.value = csv
        return csv
    }

    fun saveCsvToUri(uri: Uri, csvContent: String) {
        val result = CsvExporter.writeToUri(appContext, uri, csvContent)
        result.fold(
            onSuccess = { _feedback.value = ActionBanner(false, "CSV report saved successfully.") },
            onFailure = { e -> _feedback.value = ActionBanner(true, e.localizedMessage ?: "Failed to save CSV.") }
        )
    }

    fun shareCsvReport(csvContent: String) {
        val fileName = "vusani_seller_report_${System.currentTimeMillis() / 1000}.csv"
        val result = CsvExporter.shareTextFile(
            context = appContext,
            fileName = fileName,
            mimeType = "text/csv",
            content = csvContent,
            chooserTitle = "Export Vusani Seller CSV Report"
        )
        result.onFailure { e ->
            _feedback.value = ActionBanner(true, e.localizedMessage ?: "Unable to share CSV report.")
        }
    }

    fun dismissCsvPreview() {
        _csvPreview.value = null
    }

    fun clearFeedback() {
        _feedback.value = null
    }
}
