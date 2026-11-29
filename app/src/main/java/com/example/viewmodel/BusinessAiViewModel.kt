package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CsvExporter
import com.example.data.model.BusinessIdeaItem
import com.example.data.model.BusinessPlanDocument
import com.example.data.model.SavedBusinessIdeas
import com.example.data.model.SavedBusinessPlan
import com.example.data.model.UiState
import com.example.data.repository.BusinessAiRepository
import com.example.data.repository.VusaniRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "BusinessAiVM"

sealed interface AiTaskState<out T> {
    data object Idle : AiTaskState<Nothing>
    data object Loading : AiTaskState<Nothing>
    data class Success<T>(val data: T) : AiTaskState<T>
    data class Error(val message: String) : AiTaskState<Nothing>
}

class BusinessAiViewModel(
    private val aiRepository: BusinessAiRepository,
    private val firestoreRepository: VusaniRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _ideasState = MutableStateFlow<AiTaskState<List<BusinessIdeaItem>>>(AiTaskState.Idle)
    val ideasState: StateFlow<AiTaskState<List<BusinessIdeaItem>>> = _ideasState.asStateFlow()

    private val _planState = MutableStateFlow<AiTaskState<BusinessPlanDocument>>(AiTaskState.Idle)
    val planState: StateFlow<AiTaskState<BusinessPlanDocument>> = _planState.asStateFlow()

    private val _exportBanner = MutableStateFlow<ActionBanner?>(null)
    val exportBanner: StateFlow<ActionBanner?> = _exportBanner.asStateFlow()

    val savedIdeasHistory: StateFlow<UiState<List<SavedBusinessIdeas>>> =
        firestoreRepository.observeSavedIdeas(currentUserId)
            .map<List<SavedBusinessIdeas>, UiState<List<SavedBusinessIdeas>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.localizedMessage ?: "Failed to load saved ideas."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val savedPlansHistory: StateFlow<UiState<List<SavedBusinessPlan>>> =
        firestoreRepository.observeSavedPlans(currentUserId)
            .map<List<SavedBusinessPlan>, UiState<List<SavedBusinessPlan>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.localizedMessage ?: "Failed to load saved plans."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun generateBusinessIdeas(
        interests: String,
        country: String,
        budget: String
    ) {
        if (interests.isBlank() || country.isBlank() || budget.isBlank()) {
            _ideasState.value = AiTaskState.Error(
                "Please fill in your interests/skills, country, and starting budget."
            )
            return
        }
        viewModelScope.launch {
            _ideasState.value = AiTaskState.Loading
            val res = aiRepository.generateBusinessIdeas(
                interests = interests,
                country = country,
                budget = budget
            )
            res.fold(
                onSuccess = { (ideas, rawJson) ->
                    _ideasState.value = AiTaskState.Success(ideas)
                    if (firestoreRepository.isCloudSignedIn) {
                        firestoreRepository.saveBusinessIdeas(interests, country, budget, rawJson)
                    }
                },
                onFailure = { e ->
                    Log.e(TAG, "Ideas error", e)
                    _ideasState.value = AiTaskState.Error(
                        e.localizedMessage ?: "Failed to generate business ideas."
                    )
                }
            )
        }
    }

    fun generateBusinessPlan(
        businessName: String,
        description: String,
        industry: String,
        country: String,
        currency: String,
        budget: String,
        targetMarket: String
    ) {
        if (businessName.isBlank() || description.isBlank() || industry.isBlank() ||
            country.isBlank() || currency.isBlank() || budget.isBlank() || targetMarket.isBlank()
        ) {
            _planState.value = AiTaskState.Error(
                "Complete all 7 fields (name, description, industry, country, currency, budget, target market)."
            )
            return
        }
        viewModelScope.launch {
            _planState.value = AiTaskState.Loading
            val res = aiRepository.generateBusinessPlan(
                businessName = businessName,
                description = description,
                industry = industry,
                country = country,
                currency = currency,
                budget = budget,
                targetMarket = targetMarket
            )
            res.fold(
                onSuccess = { (plan, rawJson) ->
                    _planState.value = AiTaskState.Success(plan)
                    if (firestoreRepository.isCloudSignedIn) {
                        firestoreRepository.saveBusinessPlan(
                            businessName = businessName,
                            description = description,
                            industry = industry,
                            country = country,
                            currency = currency,
                            budget = budget,
                            targetMarket = targetMarket,
                            planJson = rawJson
                        )
                    }
                },
                onFailure = { e ->
                    Log.e(TAG, "Plan error", e)
                    _planState.value = AiTaskState.Error(
                        e.localizedMessage ?: "Failed to generate business plan."
                    )
                }
            )
        }
    }

    fun loadSavedIdeas(saved: SavedBusinessIdeas) {
        try {
            val parsed = aiRepository.parseIdeasJson(saved.ideasJson)
            if (parsed.isNotEmpty()) {
                _ideasState.value = AiTaskState.Success(parsed)
            }
        } catch (e: Exception) {
            _ideasState.value = AiTaskState.Error("Could not open saved idea set.")
        }
    }

    fun loadSavedPlan(saved: SavedBusinessPlan) {
        try {
            val parsed = aiRepository.parsePlanJson(saved.planJson, saved.businessName)
            _planState.value = AiTaskState.Success(parsed)
        } catch (e: Exception) {
            _planState.value = AiTaskState.Error("Could not open saved business plan.")
        }
    }

    fun buildDownloadablePlanText(plan: BusinessPlanDocument): String {
        return aiRepository.formatPlanForDownload(plan)
    }

    fun savePlanToUri(uri: Uri, plan: BusinessPlanDocument) {
        val text = buildDownloadablePlanText(plan)
        CsvExporter.writeToUri(appContext, uri, text).fold(
            onSuccess = { _exportBanner.value = ActionBanner(false, "Business plan saved!") },
            onFailure = { e -> _exportBanner.value = ActionBanner(true, e.localizedMessage ?: "Save failed.") }
        )
    }

    fun sharePlan(plan: BusinessPlanDocument) {
        val safeName = plan.businessName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "business_plan" }
        val text = buildDownloadablePlanText(plan)
        CsvExporter.shareTextFile(
            context = appContext,
            fileName = "${safeName}_business_plan.txt",
            mimeType = "text/plain",
            content = text,
            chooserTitle = "Export ${plan.businessName} Business Plan"
        ).onFailure { e ->
            _exportBanner.value = ActionBanner(true, e.localizedMessage ?: "Unable to share plan.")
        }
    }

    fun clearBanner() {
        _exportBanner.value = null
    }
}
