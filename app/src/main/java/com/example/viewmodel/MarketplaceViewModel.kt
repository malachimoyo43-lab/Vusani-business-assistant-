package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ListingReview
import com.example.data.model.ListingType
import com.example.data.model.MarketplaceListing
import com.example.data.model.UiState
import com.example.data.repository.VusaniRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MarketplaceVM"

data class MarketplaceFilterState(
    val query: String = "",
    val selectedCategory: String = "All",
    val selectedType: ListingType? = null
)

data class ActionBanner(
    val isError: Boolean,
    val message: String
)

class MarketplaceViewModel(
    private val repository: VusaniRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _filterState = MutableStateFlow(MarketplaceFilterState())
    val filterState: StateFlow<MarketplaceFilterState> = _filterState.asStateFlow()

    private val _selectedListingId = MutableStateFlow<String?>(null)
    private val _actionInProgress = MutableStateFlow(false)
    val actionInProgress: StateFlow<Boolean> = _actionInProgress.asStateFlow()

    private val _actionBanner = MutableStateFlow<ActionBanner?>(null)
    val actionBanner: StateFlow<ActionBanner?> = _actionBanner.asStateFlow()

    val approvedListingsState: StateFlow<UiState<List<MarketplaceListing>>> =
        repository.observeApprovedListings()
            .combine(_filterState) { list, filter ->
                list.filter { item ->
                    val matchesCategory = filter.selectedCategory == "All" ||
                        item.category.equals(filter.selectedCategory, ignoreCase = true)
                    val matchesType = filter.selectedType == null || item.parsedType == filter.selectedType
                    val q = filter.query.trim()
                    val matchesQuery = q.isEmpty() ||
                        item.title.contains(q, ignoreCase = true) ||
                        item.description.contains(q, ignoreCase = true) ||
                        item.sellerName.contains(q, ignoreCase = true) ||
                        (item.sellerBusinessName?.contains(q, ignoreCase = true) == true)
                    matchesCategory && matchesType && matchesQuery
                }
            }
            .map<List<MarketplaceListing>, UiState<List<MarketplaceListing>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing listings", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load marketplace listings."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedListingState: StateFlow<UiState<MarketplaceListing?>> =
        _selectedListingId.flatMapLatest { id ->
            if (id.isNullOrBlank()) {
                flowOf(UiState.Success(null))
            } else {
                repository.observeListing(id)
                    .map<MarketplaceListing?, UiState<MarketplaceListing?>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        emit(UiState.Error(root.localizedMessage ?: "Failed to load listing."))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedListingReviews: StateFlow<UiState<List<ListingReview>>> =
        _selectedListingId.flatMapLatest { id ->
            if (id.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeListingReviews(id)
                    .map<List<ListingReview>, UiState<List<ListingReview>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        emit(UiState.Error(root.localizedMessage ?: "Failed to load reviews."))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun selectCategory(category: String) {
        _filterState.value = _filterState.value.copy(selectedCategory = category)
    }

    fun selectType(type: ListingType?) {
        _filterState.value = _filterState.value.copy(selectedType = type)
    }

    fun openListingDetail(listingId: String) {
        _selectedListingId.value = listingId
    }

    fun clearBanner() {
        _actionBanner.value = null
    }

    fun createListing(
        title: String,
        description: String,
        category: String,
        listingType: ListingType,
        priceText: String,
        currency: String,
        imagePayloads: List<String>,
        sellerName: String,
        sellerBusinessName: String?,
        onSuccess: () -> Unit
    ) {
        val parsedPrice = priceText.toDoubleOrNull()
        if (title.trim().length < 2) {
            _actionBanner.value = ActionBanner(true, "Title must be at least 2 characters.")
            return
        }
        if (description.trim().length < 5) {
            _actionBanner.value = ActionBanner(true, "Description must be at least 5 characters.")
            return
        }
        if (parsedPrice == null || parsedPrice < 0.0) {
            _actionBanner.value = ActionBanner(true, "Enter a valid non-negative price.")
            return
        }
        if (imagePayloads.size > 4) {
            _actionBanner.value = ActionBanner(true, "You can attach up to 4 images per listing.")
            return
        }

        viewModelScope.launch {
            _actionInProgress.value = true
            val result = repository.createListing(
                title = title,
                description = description,
                category = category,
                listingType = listingType,
                price = parsedPrice,
                currency = currency,
                imagePayloads = imagePayloads,
                sellerName = sellerName,
                sellerBusinessName = sellerBusinessName
            )
            _actionInProgress.value = false
            result.fold(
                onSuccess = {
                    _actionBanner.value = ActionBanner(
                        false,
                        "Listing submitted! Track approval status in Seller Dashboard."
                    )
                    onSuccess()
                },
                onFailure = { e ->
                    _actionBanner.value = ActionBanner(
                        true,
                        e.localizedMessage ?: "Could not publish listing."
                    )
                }
            )
        }
    }

    fun placeOrder(
        listing: MarketplaceListing,
        buyerName: String,
        quantity: Int,
        note: String?
    ) {
        if (listing.sellerId == currentUserId) {
            _actionBanner.value = ActionBanner(true, "You cannot place an order on your own listing.")
            return
        }
        viewModelScope.launch {
            _actionInProgress.value = true
            val result = repository.placeOrder(listing, buyerName, quantity, note)
            _actionInProgress.value = false
            result.fold(
                onSuccess = {
                    _actionBanner.value = ActionBanner(
                        false,
                        "Order request sent to ${listing.sellerBusinessName ?: listing.sellerName}!"
                    )
                },
                onFailure = { e ->
                    _actionBanner.value = ActionBanner(
                        true,
                        e.localizedMessage ?: "Failed to send order request."
                    )
                }
            )
        }
    }

    fun submitReview(
        listingId: String,
        reviewerName: String,
        rating: Int,
        comment: String
    ) {
        if (comment.trim().isEmpty()) {
            _actionBanner.value = ActionBanner(true, "Please enter a review comment.")
            return
        }
        viewModelScope.launch {
            _actionInProgress.value = true
            val result = repository.submitReview(listingId, reviewerName, rating, comment)
            _actionInProgress.value = false
            result.fold(
                onSuccess = {
                    _actionBanner.value = ActionBanner(false, "Thank you! Review published.")
                },
                onFailure = { e ->
                    _actionBanner.value = ActionBanner(
                        true,
                        e.localizedMessage ?: "Failed to post review."
                    )
                }
            )
        }
    }
}
