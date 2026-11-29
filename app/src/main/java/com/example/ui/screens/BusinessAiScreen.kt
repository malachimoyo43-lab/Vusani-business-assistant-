package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.RegionSettings
import com.example.core.SUPPORTED_CURRENCIES
import com.example.data.model.BusinessIdeaItem
import com.example.data.model.BusinessPlanDocument
import com.example.data.model.UiState
import com.example.ui.components.FeedbackBanner
import com.example.viewmodel.ActionBanner
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.BusinessAiViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessAiScreen(
    viewModel: BusinessAiViewModel,
    regionSettings: RegionSettings,
    initialTab: Int = 0
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val exportBanner by viewModel.exportBanner.collectAsStateWithLifecycle()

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
                Text(
                    text = "Business AI Assistant",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Generate startup ideas and 15-section business plans",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FeedbackBanner(banner = exportBanner, onDismiss = viewModel::clearBanner)
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Business Ideas") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("15-Section Plan") }
                )
            }

            if (selectedTab == 0) {
                BusinessIdeasTab(viewModel = viewModel, regionSettings = regionSettings)
            } else {
                BusinessPlanBuilderTab(viewModel = viewModel, regionSettings = regionSettings)
            }
        }
    }
}

@Composable
private fun BusinessIdeasTab(
    viewModel: BusinessAiViewModel,
    regionSettings: RegionSettings
) {
    val ideasState by viewModel.ideasState.collectAsStateWithLifecycle()
    val savedHistory by viewModel.savedIdeasHistory.collectAsStateWithLifecycle()

    var interests by remember { mutableStateOf("") }
    var country by remember(regionSettings.country) { mutableStateOf(regionSettings.country) }
    var budget by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Image(
                painter = painterResource(id = R.drawable.img_ai_strategist),
                contentDescription = "Business AI Strategist",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(MaterialTheme.shapes.large)
            )
        }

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
                        text = "Discover 5 Practical Business Ideas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = interests,
                        onValueChange = { interests = it },
                        label = { Text("Interests & Skills (e.g. Tailoring, Farming, Coding)") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ideas_interests_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = country,
                            onValueChange = { country = it },
                            label = { Text("Country") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ideas_country_input")
                        )
                        OutlinedTextField(
                            value = budget,
                            onValueChange = { budget = it },
                            label = { Text("Starting Budget (${regionSettings.currency})") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ideas_budget_input")
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.generateBusinessIdeas(
                                interests = interests,
                                country = country,
                                budget = budget
                            )
                        },
                        enabled = ideasState !is AiTaskState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_ideas_button")
                    ) {
                        if (ideasState is AiTaskState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Generating 5 Ideas...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate 5 Business Ideas")
                        }
                    }
                }
            }
        }

        when (val state = ideasState) {
            is AiTaskState.Error -> {
                item {
                    FeedbackBanner(
                        banner = ActionBanner(true, state.message),
                        onDismiss = {}
                    )
                }
            }
            is AiTaskState.Success -> {
                item {
                    Text(
                        text = "Your 5 Tailored Ideas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(state.data) { idea ->
                    BusinessIdeaCard(idea)
                }
            }
            else -> Unit
        }

        val history = (savedHistory as? UiState.Success)?.data ?: emptyList()
        if (history.isNotEmpty()) {
            item {
                Text(
                    text = "Saved Idea Sessions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(history.take(5), key = { it.id }) { item ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.loadSavedIdeas(item) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(item.interests, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${item.country} · Budget: ${item.budget}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessIdeaCard(idea: BusinessIdeaItem) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = idea.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(idea.summary, style = MaterialTheme.typography.bodyMedium)
            Text("Target Customers: ${idea.targetCustomers}", style = MaterialTheme.typography.bodySmall)
            Text("Revenue Model: ${idea.revenueModel}", style = MaterialTheme.typography.bodySmall)
            if (idea.startupRequirements.isNotEmpty()) {
                Text("Startup Requirements:", style = MaterialTheme.typography.labelLarge)
                idea.startupRequirements.forEach { req ->
                    Text("• $req", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (idea.firstSteps.isNotEmpty()) {
                Text("First Steps:", style = MaterialTheme.typography.labelLarge)
                idea.firstSteps.forEachIndexed { idx, step ->
                    Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BusinessPlanBuilderTab(
    viewModel: BusinessAiViewModel,
    regionSettings: RegionSettings
) {
    val planState by viewModel.planState.collectAsStateWithLifecycle()
    val savedHistory by viewModel.savedPlansHistory.collectAsStateWithLifecycle()

    var businessName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var industry by remember { mutableStateOf("") }
    var country by remember(regionSettings.country) { mutableStateOf(regionSettings.country) }
    var currency by remember(regionSettings.currency) { mutableStateOf(regionSettings.currency) }
    var budget by remember { mutableStateOf("") }
    var targetMarket by remember { mutableStateOf("") }
    var currencyExpanded by remember { mutableStateOf(false) }

    var pendingDownloadPlan by remember { mutableStateOf<BusinessPlanDocument?>(null) }
    val savePlanLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val plan = pendingDownloadPlan
        if (uri != null && plan != null) {
            viewModel.savePlanToUri(uri, plan)
        }
        pendingDownloadPlan = null
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        text = "15-Section Business Plan Builder",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = businessName,
                        onValueChange = { businessName = it },
                        label = { Text("Business Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("plan_business_name_input")
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Business Description") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("plan_description_input")
                    )
                    OutlinedTextField(
                        value = industry,
                        onValueChange = { industry = it },
                        label = { Text("Industry (e.g. Agribusiness, Retail, SaaS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("plan_industry_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = country,
                            onValueChange = { country = it },
                            label = { Text("Country") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("plan_country_input")
                        )
                        ExposedDropdownMenuBox(
                            expanded = currencyExpanded,
                            onExpandedChange = { currencyExpanded = it },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = currency,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Currency") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = currencyExpanded,
                                onDismissRequest = { currencyExpanded = false }
                            ) {
                                SUPPORTED_CURRENCIES.forEach { curr ->
                                    DropdownMenuItem(
                                        text = { Text(curr.code) },
                                        onClick = {
                                            currency = curr.code
                                            currencyExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = budget,
                            onValueChange = { budget = it },
                            label = { Text("Starting Budget") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("plan_budget_input")
                        )
                        OutlinedTextField(
                            value = targetMarket,
                            onValueChange = { targetMarket = it },
                            label = { Text("Target Market") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f).testTag("plan_target_market_input")
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.generateBusinessPlan(
                                businessName = businessName,
                                description = description,
                                industry = industry,
                                country = country,
                                currency = currency,
                                budget = budget,
                                targetMarket = targetMarket
                            )
                        },
                        enabled = planState !is AiTaskState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_plan_button")
                    ) {
                        if (planState is AiTaskState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Building 15-Section Plan...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Build 15-Section Business Plan")
                        }
                    }
                }
            }
        }

        when (val state = planState) {
            is AiTaskState.Error -> {
                item {
                    FeedbackBanner(banner = ActionBanner(true, state.message), onDismiss = {})
                }
            }
            is AiTaskState.Success -> {
                val plan = state.data
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = plan.businessName,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(plan.tagline, style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        pendingDownloadPlan = plan
                                        val safeName = plan.businessName.lowercase()
                                            .replace(Regex("[^a-z0-9]+"), "_").ifBlank { "vusani" }
                                        savePlanLauncher.launch("${safeName}_business_plan.txt")
                                    },
                                    modifier = Modifier.weight(1f).testTag("download_plan_button")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.sharePlan(plan) },
                                    modifier = Modifier.weight(1f).testTag("share_plan_button")
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }
                }

                items(plan.sections) { sec ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${sec.sectionNumber}. ${sec.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(sec.content, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Financial Estimates & Assumptions",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Startup Costs: ${plan.startupCostsEstimate}", style = MaterialTheme.typography.bodySmall)
                            Text("Monthly Operating Costs: ${plan.monthlyOperatingCosts}", style = MaterialTheme.typography.bodySmall)
                            Text("Break-Even: ${plan.breakEvenAnalysis}", style = MaterialTheme.typography.bodySmall)
                            Text("Year 1 Revenue: ${plan.yearOneRevenueProjection}", style = MaterialTheme.typography.bodySmall)
                            plan.financialAssumptions.forEach {
                                Text("• $it", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "First 90-Day Action Plan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text("Days 1–30 (Month 1)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            plan.monthOnePlan.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            Spacer(Modifier.height(4.dp))
                            Text("Days 31–60 (Month 2)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            plan.monthTwoPlan.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            Spacer(Modifier.height(4.dp))
                            Text("Days 61–90 (Month 3)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            plan.monthThreePlan.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            else -> Unit
        }

        val history = (savedHistory as? UiState.Success)?.data ?: emptyList()
        if (history.isNotEmpty()) {
            item {
                Text(
                    text = "Saved Business Plans",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(history.take(5), key = { it.id }) { item ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.loadSavedPlan(item) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(item.businessName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${item.industry} · ${item.country} (${item.currency})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
