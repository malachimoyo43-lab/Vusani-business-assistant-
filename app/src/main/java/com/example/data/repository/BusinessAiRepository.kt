package com.example.data.repository

import android.util.Log
import com.example.data.model.BusinessIdeaItem
import com.example.data.model.BusinessPlanDocument
import com.example.data.model.BusinessPlanSection
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "BusinessAiRepo"
private const val MODEL_NAME = "gemini-3.8-flash"

class BusinessAiRepository {

    private val ideasSchema = Schema.obj(
        properties = mapOf(
            "ideas" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Business idea name"),
                        "summary" to Schema.string(description = "Practical overview tailored to country and budget"),
                        "targetCustomers" to Schema.string(description = "Who will buy and why"),
                        "startupRequirements" to Schema.array(
                            items = Schema.string(),
                            description = "Essential equipment, permits, or initial supplies"
                        ),
                        "revenueModel" to Schema.string(description = "How the business prices and earns revenue"),
                        "firstSteps" to Schema.array(
                            items = Schema.string(),
                            description = "Immediate concrete actions to launch within week 1"
                        )
                    )
                ),
                description = "Exactly 5 practical business ideas"
            )
        )
    )

    private val businessPlanSchema = Schema.obj(
        properties = mapOf(
            "businessName" to Schema.string(),
            "tagline" to Schema.string(),
            "sections" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sectionNumber" to Schema.integer(),
                        "title" to Schema.string(),
                        "content" to Schema.string()
                    )
                ),
                description = "Exactly 15 numbered sections of a professional business plan"
            ),
            "startupCostsEstimate" to Schema.string(),
            "monthlyOperatingCosts" to Schema.string(),
            "breakEvenAnalysis" to Schema.string(),
            "yearOneRevenueProjection" to Schema.string(),
            "financialAssumptions" to Schema.array(items = Schema.string()),
            "monthOnePlan" to Schema.array(items = Schema.string()),
            "monthTwoPlan" to Schema.array(items = Schema.string()),
            "monthThreePlan" to Schema.array(items = Schema.string())
        )
    )

    private val ideasModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = ideasSchema
            }
        )
    }

    private val planModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = businessPlanSchema
            }
        )
    }

    suspend fun generateBusinessIdeas(
        interests: String,
        country: String,
        budget: String
    ): Result<Pair<List<BusinessIdeaItem>, String>> {
        return try {
            val prompt = buildString {
                appendLine("You are Vusani Business Assistant, a pragmatic startup advisor.")
                appendLine("Generate EXACTLY 5 practical, actionable business ideas using the exact founder context below:")
                appendLine("- Founder Interests and Skills: ${interests.trim()}")
                appendLine("- Operating Country: ${country.trim()}")
                appendLine("- Starting Budget: ${budget.trim()}")
                appendLine()
                appendLine("Each idea must be realistic for the operating country and strictly fit within the starting budget.")
                appendLine("For each of the 5 ideas provide: title, summary, targetCustomers, startupRequirements (3-5 items), revenueModel, and firstSteps (3-5 concrete actions).")
            }

            val response = withTimeout(60_000L) {
                ideasModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("AI returned an empty response."))
            val parsed = parseIdeasJson(rawJson)
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("Could not parse business ideas from AI response."))
            } else {
                Result.success(parsed to rawJson)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Business ideas generation timed out", e)
            Result.failure(IllegalStateException("Generation timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Business ideas generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateBusinessPlan(
        businessName: String,
        description: String,
        industry: String,
        country: String,
        currency: String,
        budget: String,
        targetMarket: String
    ): Result<Pair<BusinessPlanDocument, String>> {
        return try {
            val prompt = buildString {
                appendLine("You are Vusani Business Assistant, a senior venture & operations strategist.")
                appendLine("Create a complete, investor- and bank-ready 15-section business plan using these exact parameters:")
                appendLine("- Business Name: ${businessName.trim()}")
                appendLine("- Business Description: ${description.trim()}")
                appendLine("- Industry: ${industry.trim()}")
                appendLine("- Country: ${country.trim()}")
                appendLine("- Reporting Currency: ${currency.trim()}")
                appendLine("- Starting Budget: ${budget.trim()}")
                appendLine("- Target Market: ${targetMarket.trim()}")
                appendLine()
                appendLine("Generate EXACTLY 15 numbered sections:")
                appendLine("1. Executive Summary")
                appendLine("2. Problem & Opportunity")
                appendLine("3. Products & Services")
                appendLine("4. Target Market & Customer Segments")
                appendLine("5. Market Size & Local Trends in ${country.trim()}")
                appendLine("6. Competitive Landscape & Differentiation")
                appendLine("7. Value Proposition & Brand Positioning")
                appendLine("8. Revenue Model & Pricing Strategy in ${currency.trim()}")
                appendLine("9. Go-To-Market & Sales Strategy")
                appendLine("10. Marketing & Customer Retention")
                appendLine("11. Operations & Supply Chain")
                appendLine("12. Legal, Licensing & Compliance in ${country.trim()}")
                appendLine("13. Team & Organizational Plan")
                appendLine("14. Risk Assessment & Mitigation")
                appendLine("15. Growth Roadmap & Scaling Milestones")
                appendLine()
                appendLine("Also provide detailed financial estimates & assumptions expressed in ${currency.trim()} anchored to the starting budget (${budget.trim()}), plus a concrete 90-day action plan divided into monthOnePlan, monthTwoPlan, and monthThreePlan.")
            }

            val response = withTimeout(60_000L) {
                planModel.generateContent(prompt)
            }
            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("AI returned an empty response."))
            val parsed = parsePlanJson(rawJson, businessName)
            Result.success(parsed to rawJson)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Business plan generation timed out", e)
            Result.failure(IllegalStateException("Business plan generation timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Business plan generation failed", e)
            Result.failure(e)
        }
    }

    fun parseIdeasJson(jsonString: String): List<BusinessIdeaItem> {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("ideas") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            BusinessIdeaItem(
                title = obj.optString("title", "Business Idea ${idx + 1}"),
                summary = obj.optString("summary", ""),
                targetCustomers = obj.optString("targetCustomers", ""),
                startupRequirements = obj.optJSONArray("startupRequirements").toStringList(),
                revenueModel = obj.optString("revenueModel", ""),
                firstSteps = obj.optJSONArray("firstSteps").toStringList()
            )
        }
    }

    fun parsePlanJson(jsonString: String, fallbackName: String): BusinessPlanDocument {
        val root = JSONObject(jsonString)
        val sectionsArr = root.optJSONArray("sections") ?: JSONArray()
        val sections = (0 until sectionsArr.length()).mapNotNull { idx ->
            val obj = sectionsArr.optJSONObject(idx) ?: return@mapNotNull null
            BusinessPlanSection(
                sectionNumber = obj.optInt("sectionNumber", idx + 1),
                title = obj.optString("title", "Section ${idx + 1}"),
                content = obj.optString("content", "")
            )
        }.sortedBy { it.sectionNumber }

        return BusinessPlanDocument(
            businessName = root.optString("businessName", fallbackName).ifBlank { fallbackName },
            tagline = root.optString("tagline", "RISE. WORK. BUILD."),
            sections = sections,
            startupCostsEstimate = root.optString("startupCostsEstimate", ""),
            monthlyOperatingCosts = root.optString("monthlyOperatingCosts", ""),
            breakEvenAnalysis = root.optString("breakEvenAnalysis", ""),
            yearOneRevenueProjection = root.optString("yearOneRevenueProjection", ""),
            financialAssumptions = root.optJSONArray("financialAssumptions").toStringList(),
            monthOnePlan = root.optJSONArray("monthOnePlan").toStringList(),
            monthTwoPlan = root.optJSONArray("monthTwoPlan").toStringList(),
            monthThreePlan = root.optJSONArray("monthThreePlan").toStringList()
        )
    }

    fun formatPlanForDownload(plan: BusinessPlanDocument): String {
        return buildString {
            appendLine("======================================================================")
            appendLine("VUSANI BUSINESS ASSISTANT — 15-SECTION BUSINESS PLAN")
            appendLine("======================================================================")
            appendLine("Business Name: ${plan.businessName}")
            appendLine("Tagline: ${plan.tagline}")
            appendLine()
            plan.sections.forEach { section ->
                appendLine("${section.sectionNumber}. ${section.title.uppercase()}")
                appendLine("-".repeat(40))
                appendLine(section.content)
                appendLine()
            }
            appendLine("FINANCIAL ESTIMATES & ASSUMPTIONS")
            appendLine("-".repeat(40))
            appendLine("Startup Costs: ${plan.startupCostsEstimate}")
            appendLine("Monthly Operating Costs: ${plan.monthlyOperatingCosts}")
            appendLine("Break-Even Analysis: ${plan.breakEvenAnalysis}")
            appendLine("Year 1 Revenue Projection: ${plan.yearOneRevenueProjection}")
            appendLine("Key Assumptions:")
            plan.financialAssumptions.forEach { appendLine("  * $it") }
            appendLine()
            appendLine("FIRST 90-DAY ACTION PLAN")
            appendLine("-".repeat(40))
            appendLine("Days 1-30 (Month 1):")
            plan.monthOnePlan.forEach { appendLine("  [ ] $it") }
            appendLine("Days 31-60 (Month 2):")
            plan.monthTwoPlan.forEach { appendLine("  [ ] $it") }
            appendLine("Days 61-90 (Month 3):")
            plan.monthThreePlan.forEach { appendLine("  [ ] $it") }
            appendLine()
            appendLine("Generated by Vusani Business Assistant — RISE. WORK. BUILD.")
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
    }
}
