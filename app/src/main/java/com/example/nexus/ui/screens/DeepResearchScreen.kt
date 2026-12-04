package com.example.nexus.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.R
import com.example.nexus.viewmodel.NexusViewModel
import com.example.research.DeepResearchJob
import com.example.research.ResearchConflict
import com.example.research.ResearchEvidenceType
import com.example.research.ResearchProject
import com.example.research.ResearchStage
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassCircularProgressRing
import com.example.ui.theme.GlassIconButton
import com.example.ui.theme.GlassInsetBox
import com.example.ui.theme.GlassProgressBar
import com.example.ui.theme.GlassTextField
import com.example.ui.theme.LocalLiquidGlassColors
import com.example.ui.theme.NexusGoogleBlue
import com.example.ui.theme.NexusGoogleGreen
import com.example.ui.theme.NexusGoogleRed
import com.example.ui.theme.NexusVibrantOrange
import com.example.ui.theme.NexusVibrantPurple
import com.example.ui.theme.Typography
import com.example.ui.theme.liquidGlassSurface
import com.example.ui.theme.nexus3dCardEntrance
import com.example.ui.theme.rememberNexusMultiColorBrush

@Composable
fun DeepResearchScreen(
    viewModel: NexusViewModel,
    modifier: Modifier = Modifier
) {
    BackHandler { viewModel.navigateBack() }

    val context = LocalContext.current
    val colors = LocalLiquidGlassColors.current

    val currentJob by viewModel.currentResearchJob.collectAsState()
    val pastJobs by viewModel.pastResearchJobs.collectAsState()

    val projects by viewModel.researchProjects.collectAsState()
    val activeProjectId by viewModel.activeResearchProjectId.collectAsState()
    val projectSynthesisBusy by viewModel.projectSynthesisBusy.collectAsState()
    val projectMessage by viewModel.projectMessage.collectAsState()

    val activeProject = remember(projects, activeProjectId) {
        projects.firstOrNull { it.id == activeProjectId } ?: projects.firstOrNull()
    }

    var showCreateProjectDialog by remember { mutableStateOf(false) }
    var newProjName by remember { mutableStateOf("") }
    var newProjWhy by remember { mutableStateOf("") }

    var showAddNoteDialog by remember { mutableStateOf(false) }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }

    var topicChatInput by remember(activeProject?.id) {
        mutableStateOf(activeProject?.topicOrWhy.orEmpty())
    }
    LaunchedEffect(activeProject?.topicOrWhy) {
        if (activeProject != null && topicChatInput.isBlank() && activeProject.topicOrWhy.isNotBlank()) {
            topicChatInput = activeProject.topicOrWhy
        }
    }

    var previewProject by remember { mutableStateOf<ResearchProject?>(null) }
    var previewBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var previewLoading by remember { mutableStateOf(false) }

    var inputQuery by remember { mutableStateOf("") }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(projectMessage) {
        val msg = projectMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearProjectMessage()
        }
    }

    fun openPdfPreview(proj: ResearchProject) {
        previewProject = proj
        previewLoading = true
        previewBitmaps = emptyList()
        viewModel.renderProjectPdfBitmaps(proj) { pages ->
            previewBitmaps = pages
            previewLoading = false
        }
    }

    fun shareProjectPdf(proj: ResearchProject) {
        val pdfFile = viewModel.getProjectPdfFile(proj)
        if (pdfFile == null) {
            Toast.makeText(context, "Generate the PDF report first.", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_SUBJECT, "${proj.name} — Deep Research Report")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Deep Research PDF"))
        }.onFailure { err ->
            Toast.makeText(context, "Unable to share PDF: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = statusTop + 68.dp,
            bottom = navBottom + 24.dp
        ),
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    tint = NexusVibrantPurple,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Deep Research Studio",
                        style = Typography.titleLarge.copy(color = colors.textPrimary)
                    )
                    Text(
                        text = "Collect Sites & Highlights • Dino AI .PDF Reports",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
                GlassButton(
                    onClick = { showCreateProjectDialog = true },
                    isPrimary = true,
                    testTag = "create_research_project_btn"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Project", style = Typography.labelMedium.copy(color = Color.White))
                    }
                }
            }
        }

        // === SECTION 1: PROJECT-BASED WEB RESEARCH + PDF BUILDER ===
        item {
            GlassCard(
                elevated = true,
                rimBrushOverride = rememberNexusMultiColorBrush(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .nexus3dCardEntrance(0)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = NexusGoogleBlue, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Research Projects (${projects.size})",
                            style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (projects.isEmpty()) {
                        GlassInsetBox(padding = 12.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Create a Deep Research Project first, then add full websites from the 3-dot WebView menu or highlight any text on any site and tap '+ Deep Research'.",
                                    style = Typography.bodySmall.copy(color = colors.textSecondary)
                                )
                                GlassButton(
                                    onClick = { showCreateProjectDialog = true },
                                    isPrimary = true
                                ) {
                                    Text("Create First Project", style = Typography.labelMedium.copy(color = Color.White))
                                }
                            }
                        }
                    } else {
                        // Project switcher pills
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            projects.forEach { proj ->
                                GlassChip(
                                    label = "${proj.name} (${proj.items.size})",
                                    selected = proj.id == activeProject?.id,
                                    accentColor = NexusVibrantPurple,
                                    onClick = { viewModel.selectResearchProject(proj.id) }
                                )
                            }
                        }

                        activeProject?.let { proj ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = proj.name,
                                        style = Typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${proj.items.count { it.type == ResearchEvidenceType.FULL_SITE }} full sites • " +
                                            "${proj.items.count { it.type == ResearchEvidenceType.SELECTED_TEXT }} quotes • " +
                                            "${proj.items.count { it.type == ResearchEvidenceType.NOTE }} notes",
                                        style = Typography.labelSmall.copy(color = colors.textSecondary)
                                    )
                                }
                                GlassButton(onClick = { showAddNoteDialog = true }) {
                                    Text("+ Note", style = Typography.labelSmall.copy(color = NexusGoogleBlue))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = { viewModel.deleteResearchProject(proj.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = NexusGoogleRed, modifier = Modifier.size(18.dp))
                                }
                            }

                            // Collected websites & highlighted text items
                            if (proj.items.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    proj.items.forEach { item ->
                                        val badgeColor = when (item.type) {
                                            ResearchEvidenceType.FULL_SITE -> NexusGoogleBlue
                                            ResearchEvidenceType.SELECTED_TEXT -> NexusVibrantOrange
                                            ResearchEvidenceType.NOTE -> NexusGoogleGreen
                                        }
                                        val badgeLabel = when (item.type) {
                                            ResearchEvidenceType.FULL_SITE -> "FULL SITE"
                                            ResearchEvidenceType.SELECTED_TEXT -> "SELECTED TEXT"
                                            ResearchEvidenceType.NOTE -> "NOTE"
                                        }
                                        GlassInsetBox(padding = 10.dp, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                            Row(verticalAlignment = Alignment.Top) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text(
                                                            text = badgeLabel,
                                                            style = Typography.labelSmall.copy(color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                                                        )
                                                        Text(
                                                            text = item.title,
                                                            style = Typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (item.url.isNotBlank()) {
                                                        Text(
                                                            text = item.url,
                                                            style = Typography.labelSmall.copy(color = NexusGoogleBlue, fontSize = 10.sp),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Text(
                                                        text = item.content.take(180),
                                                        style = Typography.bodySmall.copy(color = colors.textSecondary),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.removeEvidenceFromProject(proj.id, item.id) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "Remove source", tint = colors.textTertiary, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                GlassInsetBox(padding = 10.dp, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "No websites or highlights added yet. Open any webpage -> tap 3-dots 'Add Full Site to Deep Research' or highlight text -> '+ Deep Research'.",
                                        style = Typography.bodySmall.copy(color = colors.textTertiary)
                                    )
                                }
                            }

                            // Chat Question / Research Topic / Why input
                            GlassTextField(
                                value = topicChatInput,
                                onValueChange = {
                                    topicChatInput = it
                                    viewModel.updateResearchProjectTopicOrWhy(proj.id, it)
                                },
                                placeholder = "Tell Dino your topic, question, or why you're doing this research...",
                                singleLine = false,
                                testTag = "project_topic_why_input"
                            )

                            GlassButton(
                                onClick = { viewModel.generateProjectReportAndPdf(proj.id, topicChatInput) },
                                enabled = !projectSynthesisBusy && (proj.items.isNotEmpty() || topicChatInput.isNotBlank()),
                                isPrimary = true,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "create_deep_research_report_btn"
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (projectSynthesisBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Image(
                                            painter = painterResource(id = R.drawable.dino_logo),
                                            contentDescription = "Dino AI",
                                            modifier = Modifier.size(20.dp).clip(CircleShape)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (projectSynthesisBusy) "Dino AI Creating .PDF Report..." else "Create Deep Research Report (.PDF)",
                                        style = Typography.labelLarge.copy(color = Color.White)
                                    )
                                }
                            }

                            // Generated PDF Report Preview + Download + Share
                            if (proj.generatedReportMarkdown.isNotBlank()) {
                                GlassInsetBox(padding = 12.dp, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = NexusGoogleRed, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Dino AI Research Report Ready",
                                                style = Typography.titleSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
                                            )
                                        }
                                        Text(
                                            text = proj.generatedReportMarkdown,
                                            style = Typography.bodySmall.copy(color = colors.textPrimary)
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    GlassButton(
                                        onClick = { openPdfPreview(proj) },
                                        modifier = Modifier.weight(1f),
                                        testTag = "preview_pdf_btn"
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Visibility, contentDescription = "Preview PDF", tint = NexusVibrantPurple, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Preview PDF", style = Typography.labelMedium.copy(color = NexusVibrantPurple))
                                        }
                                    }

                                    GlassButton(
                                        onClick = {
                                            viewModel.downloadProjectPdf(proj) { res ->
                                                res.onSuccess { savedPath ->
                                                    Toast.makeText(context, "PDF Saved: $savedPath", Toast.LENGTH_LONG).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Download failed", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        isPrimary = true,
                                        modifier = Modifier.weight(1f),
                                        testTag = "download_pdf_btn"
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Download, contentDescription = "Download PDF", tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Download PDF", style = Typography.labelMedium.copy(color = Color.White))
                                        }
                                    }

                                    GlassIconButton(
                                        onClick = { shareProjectPdf(proj) },
                                        size = 42.dp,
                                        useContentLayer = false,
                                        testTag = "share_pdf_btn"
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = "Share PDF", tint = NexusGoogleBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // === SECTION 2: AUTONOMOUS WEB INQUIRY ENGINE ===
        item {
            GlassCard(
                elevated = true,
                rimBrushOverride = rememberNexusMultiColorBrush(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .nexus3dCardEntrance(1)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Autonomous Topic Inquiry",
                        style = Typography.titleMedium.copy(color = colors.textPrimary)
                    )
                    Text(
                        text = "Launches 5-stage exploration, primary citation parsing, Dino synthesis, and conflict detection from live web search.",
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )

                    GlassTextField(
                        value = inputQuery,
                        onValueChange = { inputQuery = it },
                        placeholder = "e.g. Global semiconductor roadmap 2030",
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Science,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        testTag = "deep_research_input"
                    )

                    GlassButton(
                        onClick = {
                            if (inputQuery.isNotBlank()) {
                                viewModel.startDeepResearch(inputQuery)
                                inputQuery = ""
                            }
                        },
                        enabled = inputQuery.isNotBlank(),
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "start_research_button"
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Start Deep Research",
                                style = Typography.labelLarge.copy(color = Color.White)
                            )
                        }
                    }
                }
            }
        }

        currentJob?.let { job ->
            item {
                ActiveJobCard(
                    job = job,
                    onExportMyLab = {
                        val json = job.myLabExportJson ?: job.finalReportMarkdown ?: ""
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("My Lab Research Export", json))
                        Toast.makeText(context, "Research dossier copied for My Lab!", Toast.LENGTH_LONG).show()
                    }
                )
            }
        }

        if (pastJobs.isNotEmpty()) {
            item {
                Text(
                    text = "Saved Research Dossiers (${pastJobs.size})",
                    style = Typography.titleMedium.copy(color = colors.textPrimary),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            items(pastJobs) { job ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = job.query,
                                style = Typography.titleMedium.copy(color = colors.textPrimary),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = job.status,
                                style = Typography.labelSmall.copy(
                                    color = if (job.status == "COMPLETED") colors.success else colors.warning
                                ),
                                modifier = Modifier
                                    .liquidGlassSurface(
                                        shape = CircleShape,
                                        fillColor = colors.surfaceElevated,
                                        shadowElevation = 2.dp
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "${job.sourcesCrawledCount} sources analyzed • ${job.conflictsDetected.size} conflicts flagged",
                            style = Typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    // Create New Research Project Dialog
    if (showCreateProjectDialog) {
        AlertDialog(
            onDismissRequest = { showCreateProjectDialog = false },
            containerColor = Color.White,
            title = { Text("Create Deep Research Project", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassTextField(
                        value = newProjName,
                        onValueChange = { newProjName = it },
                        placeholder = "Project Name (required)",
                        singleLine = true,
                        testTag = "dialog_new_project_name"
                    )
                    GlassTextField(
                        value = newProjWhy,
                        onValueChange = { newProjWhy = it },
                        placeholder = "Topic, Question, or Why this research?",
                        singleLine = false
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newProjName.isNotBlank()) {
                            viewModel.createResearchProject(newProjName, newProjWhy)
                            newProjName = ""
                            newProjWhy = ""
                            showCreateProjectDialog = false
                        }
                    }
                ) {
                    Text("Create", color = NexusVibrantPurple, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateProjectDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Add Quick Note Dialog
    if (showAddNoteDialog && activeProject != null) {
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            containerColor = Color.White,
            title = { Text("Add Research Note", style = Typography.titleMedium.copy(color = colors.textPrimary)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        placeholder = "Note Title",
                        singleLine = true
                    )
                    GlassTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        placeholder = "Write key observation or data point...",
                        singleLine = false
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (noteBody.isNotBlank()) {
                            viewModel.addEvidenceToProject(
                                projectId = activeProject.id,
                                type = ResearchEvidenceType.NOTE,
                                title = noteTitle.ifBlank { "Research Note" },
                                url = "",
                                content = noteBody
                            )
                            noteTitle = ""
                            noteBody = ""
                            showAddNoteDialog = false
                        }
                    }
                ) {
                    Text("Add Note", color = NexusGoogleBlue, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Full-Screen Multi-Page PDF Preview Dialog
    val pdfProj = previewProject
    if (pdfProj != null) {
        Dialog(
            onDismissRequest = { previewProject = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color(0xFF0F172A),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pdfProj.name}.pdf",
                                style = Typography.titleSmall.copy(color = Color.White, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${previewBitmaps.size} page(s) • Dino Deep Research",
                                style = Typography.labelSmall.copy(color = Color(0xFF94A3B8))
                            )
                        }
                        IconButton(onClick = {
                            viewModel.downloadProjectPdf(pdfProj) { res ->
                                res.onSuccess { p -> Toast.makeText(context, "Saved: $p", Toast.LENGTH_LONG).show() }
                            }
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Download PDF", tint = Color.White)
                        }
                        IconButton(onClick = { shareProjectPdf(pdfProj) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share PDF", tint = Color.White)
                        }
                        IconButton(onClick = { previewProject = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close Preview", tint = Color.White)
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (previewLoading) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Rendering PDF pages...", style = Typography.bodySmall.copy(color = Color.White))
                            }
                        } else if (previewBitmaps.isEmpty()) {
                            Text(
                                text = "No PDF preview pages available.",
                                style = Typography.bodyMedium.copy(color = Color(0xFFCBD5E1)),
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(previewBitmaps) { idx, bmp ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "PDF Page ${idx + 1}",
                                            contentScale = ContentScale.FillWidth,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White)
                                        )
                                        Text(
                                            text = "Page ${idx + 1} of ${previewBitmaps.size}",
                                            style = Typography.labelSmall.copy(color = Color(0xFF94A3B8))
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
private fun ActiveJobCard(
    job: DeepResearchJob,
    onExportMyLab: () -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val overallProgress = if (job.status == "COMPLETED") 1f else {
        val completedStages = job.stages.count { it.status == "COMPLETED" }
        (completedStages.toFloat() / job.stages.size.coerceAtLeast(1).toFloat()).coerceIn(0.1f, 0.95f)
    }

    GlassCard(
        elevated = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Active Investigation",
                        style = Typography.labelSmall.copy(color = colors.accent)
                    )
                    Text(
                        text = job.query,
                        style = Typography.titleLarge.copy(color = colors.textPrimary)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = job.hypothesis,
                        style = Typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                GlassCircularProgressRing(
                    progress = overallProgress,
                    modifier = Modifier.size(80.dp)
                ) {
                    if (job.status == "COMPLETED") {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Completed",
                            tint = colors.success,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Text(
                            text = "${(overallProgress * 100).toInt()}%",
                            style = Typography.labelLarge.copy(color = colors.accent)
                        )
                    }
                }
            }

            Text(
                text = "Autonomous Stages",
                style = Typography.titleMedium.copy(color = colors.textPrimary)
            )

            job.stages.forEach { stage ->
                StageItemView(stage = stage)
            }

            if (job.conflictsDetected.isNotEmpty()) {
                Text(
                    text = "Discrepancies & Conflicts Flagged (${job.conflictsDetected.size})",
                    style = Typography.titleMedium.copy(color = colors.error)
                )

                job.conflictsDetected.forEach { conflict ->
                    ConflictCard(conflict = conflict)
                }
            }

            if (job.status == "COMPLETED" && !job.finalReportMarkdown.isNullOrBlank()) {
                GlassInsetBox(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "NEXUS Research Report",
                            style = Typography.titleMedium.copy(color = colors.textPrimary)
                        )
                        Text(
                            text = job.finalReportMarkdown,
                            style = Typography.bodySmall.copy(color = colors.textPrimary)
                        )
                    }
                }

                GlassButton(
                    onClick = onExportMyLab,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "export_mylab_button"
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Export Dossier to My Lab",
                            style = Typography.labelLarge.copy(color = colors.accent)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StageItemView(
    stage: ResearchStage
) {
    val colors = LocalLiquidGlassColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when (stage.status) {
                                "COMPLETED" -> colors.success
                                "ACTIVE" -> colors.accent
                                else -> colors.textTertiary.copy(alpha = 0.4f)
                            }
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stage.name,
                    style = Typography.bodySmall.copy(color = colors.textPrimary)
                )
            }
            Text(
                text = "${(stage.progressPercent * 100).toInt()}%",
                style = Typography.labelSmall.copy(color = colors.textSecondary)
            )
        }

        GlassProgressBar(
            progress = stage.progressPercent,
            barHeight = 6.dp
        )

        stage.outputSummary?.let { summary ->
            Text(
                text = summary,
                style = Typography.bodySmall.copy(color = colors.textSecondary, fontSize = 11.sp),
                modifier = Modifier.padding(start = 18.dp)
            )
        }
    }
}

@Composable
private fun ConflictCard(
    conflict: ResearchConflict
) {
    val colors = LocalLiquidGlassColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.error.copy(alpha = 0.06f))
            .border(1.dp, colors.error.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = conflict.topic,
                    style = Typography.titleMedium.copy(color = colors.error)
                )
            }

            Text(
                text = "• ${conflict.sourceA}: \"${conflict.claimA}\"",
                style = Typography.bodySmall.copy(color = colors.textPrimary)
            )
            Text(
                text = "• ${conflict.sourceB}: \"${conflict.claimB}\"",
                style = Typography.bodySmall.copy(color = colors.textPrimary)
            )
            Text(
                text = "Reconciliation: ${conflict.analysis}",
                style = Typography.bodySmall.copy(color = colors.textSecondary)
            )
        }
    }
}
