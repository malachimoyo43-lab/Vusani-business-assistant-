package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ApprovalStatus
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.ListingReview
import com.example.data.model.ListingType
import com.example.data.model.MarketplaceListing
import com.example.data.model.MarketplaceOrder
import com.example.data.model.OrderStatus
import com.example.data.model.SavedBusinessIdeas
import com.example.data.model.SavedBusinessPlan
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val ADMIN_EMAIL = "malachimoyo43@gmail.com"

class VusaniRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    val isCloudSignedIn: Boolean
        get() = auth.currentUser != null

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google in Settings to sync listings, orders, and chat to the cloud.")
    }

    suspend fun checkIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified) {
            return true
        }
        return try {
            val snap = db.collection("admins").document(user.uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    // --- USER / SELLER PROFILE ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (!isCloudSignedIn || userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getUserProfileOnce(userId: String): UserProfile? {
        if (userId.isBlank()) return null
        return try {
            val snap = db.collection("users").document(userId).get().await()
            if (snap.exists()) {
                snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            null
        }
    }

    suspend fun saveUserProfile(
        displayName: String,
        username: String,
        businessName: String?,
        businessDescription: String?,
        businessCategory: String?,
        location: String?,
        websiteOrSocial: String?
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val cleanDisplay = displayName.trim().take(80).ifBlank { "Vusani Entrepreneur" }
            val cleanUser = username.trim().replace(" ", "_").take(40)
            require(cleanUser.length >= 2) { "Username must be at least 2 characters." }

            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanDisplay,
                    "username" to cleanUser,
                    "businessName" to businessName?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                    "businessDescription" to businessDescription?.trim()?.take(600)?.takeIf { it.isNotEmpty() },
                    "businessCategory" to businessCategory?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                    "location" to location?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                    "websiteOrSocial" to websiteOrSocial?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanDisplay,
                    "username" to cleanUser,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                businessName?.trim()?.take(100)?.let { updates["businessName"] = it }
                businessDescription?.trim()?.take(600)?.let { updates["businessDescription"] = it }
                businessCategory?.trim()?.take(60)?.let { updates["businessCategory"] = it }
                location?.trim()?.take(100)?.let { updates["location"] = it }
                websiteOrSocial?.trim()?.take(200)?.let { updates["websiteOrSocial"] = it }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- MARKETPLACE LISTINGS ---

    fun observeApprovedListings(): Flow<List<MarketplaceListing>> = flow {
        if (!isCloudSignedIn) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("listings")
                .whereEqualTo("approvalStatus", ApprovalStatus.APPROVED.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MarketplaceListing::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "listings")
                    }
                    throw error
                }
        )
    }

    fun observeSellerListings(sellerId: String): Flow<List<MarketplaceListing>> = flow {
        if (!isCloudSignedIn || sellerId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("listings")
                .whereEqualTo("sellerId", sellerId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MarketplaceListing::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "listings")
                    }
                    throw error
                }
        )
    }

    fun observeAllListingsForAdmin(): Flow<List<MarketplaceListing>> = flow {
        if (!isCloudSignedIn) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("listings")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MarketplaceListing::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "listings")
                    }
                    throw error
                }
        )
    }

    fun observeListing(listingId: String): Flow<MarketplaceListing?> = flow {
        if (!isCloudSignedIn || listingId.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("listings").document(listingId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            MarketplaceListing::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.GET, "listings/$listingId")
                    }
                    throw error
                }
        )
    }

    suspend fun createListing(
        title: String,
        description: String,
        category: String,
        listingType: ListingType,
        price: Double,
        currency: String,
        imagePayloads: List<String>,
        sellerName: String,
        sellerBusinessName: String?
    ): Result<String> {
        var docPath = "listings"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanDesc = description.trim()
            require(cleanTitle.length in 2..120) { "Title must be 2 to 120 characters." }
            require(cleanDesc.length in 5..1500) { "Description must be 5 to 1500 characters." }
            require(price >= 0.0) { "Price cannot be negative." }
            require(imagePayloads.size <= 4) { "Maximum 4 images allowed per listing." }

            val isAdmin = checkIsAdmin()
            val initialStatus = if (isAdmin) ApprovalStatus.APPROVED.name else ApprovalStatus.PENDING.name
            val docRef = db.collection("listings").document()
            docPath = docRef.path

            val payload = mapOf(
                "sellerId" to uid,
                "sellerName" to sellerName.trim().take(100).ifBlank { "Seller" },
                "sellerBusinessName" to sellerBusinessName?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                "title" to cleanTitle,
                "description" to cleanDesc,
                "category" to category.trim().take(60).ifBlank { "Products" },
                "listingType" to listingType.name,
                "price" to price,
                "currency" to currency.uppercase().take(3).ifBlank { "USD" },
                "imagePayloads" to imagePayloads.take(4),
                "approvalStatus" to initialStatus,
                "averageRating" to 0.0,
                "reviewCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun moderateListing(
        listingId: String,
        newStatus: ApprovalStatus,
        moderationNote: String?
    ): Result<Unit> {
        val docPath = "listings/$listingId"
        return try {
            requireUserId()
            require(listingId.isNotBlank()) { "Listing ID is required." }
            val updates = mutableMapOf<String, Any>(
                "approvalStatus" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            moderationNote?.trim()?.take(300)?.takeIf { it.isNotEmpty() }?.let {
                updates["moderationNote"] = it
            }
            db.collection("listings").document(listingId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteListing(listingId: String): Result<Unit> {
        val docPath = "listings/$listingId"
        return try {
            requireUserId()
            db.collection("listings").document(listingId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- REVIEWS & RATINGS ---

    fun observeListingReviews(listingId: String): Flow<List<ListingReview>> = flow {
        if (!isCloudSignedIn || listingId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("listings").document(listingId)
                .collection("reviews")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ListingReview::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "listings/$listingId/reviews")
                    }
                    throw error
                }
        )
    }

    suspend fun submitReview(
        listingId: String,
        reviewerName: String,
        rating: Int,
        comment: String
    ): Result<Unit> {
        val path = "listings/$listingId/reviews"
        return try {
            val uid = requireUserId()
            val cleanComment = comment.trim()
            require(rating in 1..5) { "Rating must be between 1 and 5." }
            require(cleanComment.isNotEmpty() && cleanComment.length <= 500) {
                "Review comment must be 1 to 500 characters."
            }

            val reviewRef = db.collection("listings").document(listingId)
                .collection("reviews").document()
            val payload = mapOf(
                "listingId" to listingId,
                "reviewerId" to uid,
                "reviewerName" to reviewerName.trim().take(80).ifBlank { "Customer" },
                "rating" to rating,
                "comment" to cleanComment,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reviewRef.set(payload).await()

            // Recalculate aggregate rating
            val allReviews = db.collection("listings").document(listingId)
                .collection("reviews").get().await()
                .toObjects(ListingReview::class.java)
            val count = allReviews.size.toLong()
            val avg = if (count > 0) {
                allReviews.sumOf { it.rating }.toDouble() / count.toDouble()
            } else 0.0

            db.collection("listings").document(listingId).update(
                mapOf(
                    "averageRating" to avg,
                    "reviewCount" to count,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- ORDERS ---

    fun observeSellerOrders(sellerId: String): Flow<List<MarketplaceOrder>> = flow {
        if (!isCloudSignedIn || sellerId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("orders")
                .whereEqualTo("sellerId", sellerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        MarketplaceOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "orders")
                    }
                    throw error
                }
        )
    }

    fun observeBuyerOrders(buyerId: String): Flow<List<MarketplaceOrder>> = flow {
        if (!isCloudSignedIn || buyerId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("orders")
                .whereEqualTo("buyerId", buyerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        MarketplaceOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "orders")
                    }
                    throw error
                }
        )
    }

    suspend fun placeOrder(
        listing: MarketplaceListing,
        buyerName: String,
        quantity: Int,
        note: String?
    ): Result<String> {
        var path = "orders"
        return try {
            val uid = requireUserId()
            require(quantity in 1..1000) { "Quantity must be between 1 and 1000." }
            require(listing.id.isNotBlank()) { "Listing ID is required." }

            val docRef = db.collection("orders").document()
            path = docRef.path
            val total = listing.price * quantity.toDouble()
            val payload = mapOf(
                "listingId" to listing.id,
                "listingTitle" to listing.title.take(120),
                "sellerId" to listing.sellerId,
                "sellerName" to listing.sellerName.take(100),
                "buyerId" to uid,
                "buyerName" to buyerName.trim().take(100).ifBlank { "Customer" },
                "quantity" to quantity,
                "unitPrice" to listing.price,
                "totalAmount" to total,
                "currency" to listing.currency.take(3),
                "note" to note?.trim()?.take(400)?.takeIf { it.isNotEmpty() },
                "status" to OrderStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- VUSANI CONNECT MESSAGING ---

    fun observeConversations(userId: String): Flow<List<ChatConversation>> = flow {
        if (!isCloudSignedIn || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatConversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastMessageAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "conversations")
                    }
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String, currentUserId: String): Flow<List<ChatMessage>> = flow {
        if (!isCloudSignedIn || conversationId.isBlank() || currentUserId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId)
                .collection("messages")
                .whereArrayContains("participantIds", currentUserId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getOrCreateConversation(
        otherUserId: String,
        otherUserName: String,
        currentUserName: String,
        listingId: String? = null,
        listingTitle: String? = null
    ): Result<String> {
        var path = "conversations"
        return try {
            val uid = requireUserId()
            require(otherUserId.isNotBlank() && otherUserId != uid) {
                "Cannot start a conversation with yourself."
            }
            val sortedIds = listOf(uid, otherUserId).sorted()
            val deterministicId = "${sortedIds[0]}_${sortedIds[1]}"
            path = "conversations/$deterministicId"
            val docRef = db.collection("conversations").document(deterministicId)
            val snap = docRef.get().await()

            val namesMap = mapOf(
                uid to currentUserName.trim().take(80).ifBlank { "Me" },
                otherUserId to otherUserName.trim().take(80).ifBlank { "Entrepreneur" }
            )

            if (!snap.exists()) {
                val payload = mapOf(
                    "participantIds" to sortedIds,
                    "participantNames" to namesMap,
                    "listingId" to listingId?.takeIf { it.isNotBlank() },
                    "listingTitle" to listingTitle?.take(120)?.takeIf { it.isNotBlank() },
                    "lastMessage" to (listingTitle?.let { "Inquiry about $it" } ?: "Conversation started"),
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else if (!listingTitle.isNullOrBlank()) {
                docRef.update(
                    mapOf(
                        "listingId" to (listingId ?: ""),
                        "listingTitle" to listingTitle.take(120),
                        "participantNames" to namesMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(deterministicId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        participantIds: List<String>,
        senderName: String,
        text: String,
        imagePayload: String?
    ): Result<Unit> {
        val path = "conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(1000)
            require(cleanText.isNotEmpty() || !imagePayload.isNullOrBlank()) {
                "Enter a message or attach an image."
            }
            require(participantIds.size == 2 && uid in participantIds) {
                "Invalid conversation participants."
            }

            val msgRef = db.collection("conversations").document(conversationId)
                .collection("messages").document()
            val msgPayload = mapOf(
                "conversationId" to conversationId,
                "senderId" to uid,
                "senderName" to senderName.trim().take(100).ifBlank { "User" },
                "participantIds" to participantIds,
                "text" to cleanText,
                "imagePayload" to imagePayload?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(msgPayload).await()

            val preview = cleanText.ifBlank { "Image attachment" }.take(300)
            db.collection("conversations").document(conversationId).update(
                mapOf(
                    "lastMessage" to preview,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- SAVED AI BUSINESS IDEAS & PLANS ---

    fun observeSavedIdeas(userId: String): Flow<List<SavedBusinessIdeas>> = flow {
        if (!isCloudSignedIn || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(userId)
                .collection("businessIdeas")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SavedBusinessIdeas::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "users/$userId/businessIdeas")
                    }
                    throw error
                }
        )
    }

    suspend fun saveBusinessIdeas(
        interests: String,
        country: String,
        budget: String,
        ideasJson: String
    ): Result<Unit> {
        var path = "users/unknown/businessIdeas"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("businessIdeas").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "interests" to interests.trim().take(500),
                    "country" to country.trim().take(100),
                    "budget" to budget.trim().take(100),
                    "ideasJson" to ideasJson.take(100_000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeSavedPlans(userId: String): Flow<List<SavedBusinessPlan>> = flow {
        if (!isCloudSignedIn || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(userId)
                .collection("businessPlans")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SavedBusinessPlan::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        handleFirestoreError(error, OperationType.LIST, "users/$userId/businessPlans")
                    }
                    throw error
                }
        )
    }

    suspend fun saveBusinessPlan(
        businessName: String,
        description: String,
        industry: String,
        country: String,
        currency: String,
        budget: String,
        targetMarket: String,
        planJson: String
    ): Result<Unit> {
        var path = "users/unknown/businessPlans"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("businessPlans").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "businessName" to businessName.trim().take(120),
                    "description" to description.trim().take(1500),
                    "industry" to industry.trim().take(100),
                    "country" to country.trim().take(100),
                    "currency" to currency.trim().uppercase().take(3).ifBlank { "USD" },
                    "budget" to budget.trim().take(100),
                    "targetMarket" to targetMarket.trim().take(500),
                    "planJson" to planJson.take(250_000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
