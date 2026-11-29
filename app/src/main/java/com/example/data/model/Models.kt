package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ListingType(val label: String) {
    PRODUCT("Product"),
    SERVICE("Service");

    companion object {
        fun fromRaw(raw: String?): ListingType =
            entries.firstOrNull { it.name == raw } ?: PRODUCT
    }
}

enum class ApprovalStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): ApprovalStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class OrderStatus(val label: String) {
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    SHIPPED("Shipped"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val businessName: String? = null,
    val businessDescription: String? = null,
    val businessCategory: String? = null,
    val location: String? = null,
    val websiteOrSocial: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MarketplaceListing(
    @DocumentId val id: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val sellerBusinessName: String? = null,
    val title: String = "",
    val description: String = "",
    val category: String = "Products",
    val listingType: String = ListingType.PRODUCT.name,
    val price: Double = 0.0,
    val currency: String = "USD",
    val imagePayloads: List<String> = emptyList(),
    val approvalStatus: String = ApprovalStatus.PENDING.name,
    val moderationNote: String? = null,
    val averageRating: Double = 0.0,
    val reviewCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: ListingType get() = ListingType.fromRaw(listingType)
    val parsedStatus: ApprovalStatus get() = ApprovalStatus.fromRaw(approvalStatus)
}

@Keep
@IgnoreExtraProperties
data class ListingReview(
    @DocumentId val id: String = "",
    val listingId: String = "",
    val reviewerId: String = "",
    val reviewerName: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MarketplaceOrder(
    @DocumentId val id: String = "",
    val listingId: String = "",
    val listingTitle: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val buyerId: String = "",
    val buyerName: String = "",
    val quantity: Long = 1L,
    val unitPrice: Double = 0.0,
    val totalAmount: Double = 0.0,
    val currency: String = "USD",
    val note: String? = null,
    val status: String = OrderStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: OrderStatus get() = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ChatConversation(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val listingId: String? = null,
    val listingTitle: String? = null,
    val lastMessage: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantIds: List<String> = emptyList(),
    val text: String = "",
    val imagePayload: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

// AI Domain Models
data class BusinessIdeaItem(
    val title: String,
    val summary: String,
    val targetCustomers: String,
    val startupRequirements: List<String>,
    val revenueModel: String,
    val firstSteps: List<String>
)

@Keep
@IgnoreExtraProperties
data class SavedBusinessIdeas(
    @DocumentId val id: String = "",
    val userId: String = "",
    val interests: String = "",
    val country: String = "",
    val budget: String = "",
    val ideasJson: String = "[]",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class BusinessPlanSection(
    val sectionNumber: Int,
    val title: String,
    val content: String
)

data class BusinessPlanDocument(
    val businessName: String,
    val tagline: String,
    val sections: List<BusinessPlanSection>,
    val startupCostsEstimate: String,
    val monthlyOperatingCosts: String,
    val breakEvenAnalysis: String,
    val yearOneRevenueProjection: String,
    val financialAssumptions: List<String>,
    val monthOnePlan: List<String>,
    val monthTwoPlan: List<String>,
    val monthThreePlan: List<String>
)

@Keep
@IgnoreExtraProperties
data class SavedBusinessPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "",
    val description: String = "",
    val industry: String = "",
    val country: String = "",
    val currency: String = "USD",
    val budget: String = "",
    val targetMarket: String = "",
    val planJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null
)

val MARKETPLACE_CATEGORIES = listOf(
    "All",
    "Products",
    "Services",
    "Food & Agri",
    "Fashion",
    "Tech & Digital",
    "Crafts",
    "Beauty & Health"
)
