package com.markscene.app.ui.screen

import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.markscene.app.R
import com.markscene.app.ai.provider.MockAdvancedAnalysisResult
import com.markscene.app.core.model.AdvancedAnalysis
import com.markscene.app.core.model.ChatMessage
import com.markscene.app.core.model.MemoryContext
import com.markscene.app.core.model.MemoryType
import com.markscene.app.core.model.PhotoRecord
import com.markscene.app.ui.util.GalleryHideHelper
import com.markscene.app.ui.util.SecureScreenEffect
import com.markscene.app.ui.util.SocialShareHelper
import com.markscene.app.ui.util.ImageCropper
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordDetailScreen(
    record: PhotoRecord,
    latestAnalysis: AdvancedAnalysis?,
    historyRecords: List<PhotoRecord> = emptyList(),
    chatMessages: List<ChatMessage> = emptyList(),
    isAdvancedAnalysisAvailable: Boolean = false,
    advancedAnalysisLabel: String? = null,
    advancedAnalysisConsent: String? = null,
    onRunAdvancedAnalysis: suspend (PhotoRecord) -> MockAdvancedAnalysisResult,
    onApplyAdvancedAnalysis: (MockAdvancedAnalysisResult) -> Unit,
    onSendQuestion: (String) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onOpenOtherRecord: (String) -> Unit,
    memoryContext: MemoryContext? = null,
    memoryTypes: List<String> = emptyList(),
    onBack: () -> Unit
) {
    SecureScreenEffect()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    
    var analysisResult by remember { mutableStateOf<MockAdvancedAnalysisResult?>(null) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    var questionInput by remember { mutableStateOf("") }
    var isSendingQuestion by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlayingAudio by remember { mutableStateOf(false) }
    val runAdvancedLabel = advancedAnalysisLabel ?: stringResource(R.string.detail_run_advanced)
    val consentMessage = advancedAnalysisConsent ?: stringResource(R.string.detail_ai_consent_desc)

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack, 
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.3f), CircleShape)
                            .semantics { contentDescription = context.getString(R.string.back) }
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null, tint = Color.White)
                    }
                },
                actions = {
                    // Crop & save as new record
                    IconButton(
                        onClick = {
                            scope.launch {
                                val croppedFile = ImageCropper.cropCenterSquare(context, Uri.parse(record.imageUri))
                                if (croppedFile != null) {
                                    statusMessage = "중앙 크롭 이미지가 저장되었습니다."
                                } else {
                                    statusMessage = "크롭 실패"
                                }
                            }
                        },
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.3f), CircleShape)
                            .semantics { contentDescription = "이미지 크롭" }
                    ) {
                        Icon(Icons.Default.Crop, contentDescription = null, tint = Color.White)
                    }
                    // Social share
                    IconButton(
                        onClick = {
                            scope.launch {
                                val shared = SocialShareHelper.shareWithTemplate(context, record)
                                if (!shared) statusMessage = context.getString(R.string.detail_share_failed)
                            }
                        },
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.3f), CircleShape)
                            .semantics { contentDescription = context.getString(R.string.detail_share) }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White)
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.3f), CircleShape)
                            .semantics { contentDescription = context.getString(R.string.delete) }
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            // Image Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(450.dp)
                    .semantics { contentDescription = "${record.title ?: context.getString(R.string.list_untitled)} 사진" }
            ) {
                AsyncImage(
                    model = record.imageUri,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                // Bottom Gradient Overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background),
                                startY = 800f
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .offset(y = (-40).dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Info Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = record.title ?: stringResource(R.string.list_untitled),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )

                        if (record.analysisStatus.name == "LocalComplete") {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "로컬 처리 완료",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        
                        record.space?.let { space ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = space,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        
                        if (!record.memo.isNullOrBlank()) {
                            Text(
                                text = record.memo,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 24.sp
                            )
                        }

                        if (!record.audioMemoUri.isNullOrBlank()) {
                    // Prompt templates for AI analysis
                    var selectedTemplate by remember { mutableStateOf<String?>(null) }
                    if (latestAnalysis == null && analysisResult == null) {
                        Text("분석 템플릿", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val templates = listOf(
                                "이 사진 속 물건 목록" to "이 이미지에 보이는 모든 물건을 나열해주세요.",
                                "영수증 분석" to "이 영수증의 총액, 날짜, 가게 이름을 정리해주세요.",
                                "레시피 추출" to "이 사진에서 요리 레시피를 추출해주세요.",
                                "상세 설명" to "이 장면을 최대한 자세히 설명해주세요.",
                                "분위기 분석" to "이 사진의 분위기와 느낌을 분석해주세요."
                            )
                            templates.forEach { (label, _) ->
                                FilterChip(
                                    selected = selectedTemplate == label,
                                    onClick = {
                                        selectedTemplate = if (selectedTemplate == label) null else label
                                        if (selectedTemplate != null) {
                                            questionInput = templates.find { it.first == label }?.second ?: ""
                                        }
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    shape = RoundedCornerShape(8.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    OutlinedButton(
                                onClick = {
                                    try {
                                        if (isPlayingAudio) {
                                            mediaPlayer?.pause()
                                            isPlayingAudio = false
                                        } else {
                                            if (mediaPlayer == null) {
                                                mediaPlayer = MediaPlayer().apply {
                                                    setDataSource(context, Uri.parse(record.audioMemoUri))
                                                    prepare()
                                                }
                                            }
                                            mediaPlayer?.start()
                                            isPlayingAudio = true
                                            mediaPlayer?.setOnCompletionListener {
                                                isPlayingAudio = false
                                            }
                                        }
                                    } catch (_: Exception) {
                                        statusMessage = "오디오 메모 재생에 실패했습니다."
                                    }
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingAudio) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlayingAudio) "오디오 일시정지" else "오디오 재생")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val hidden = GalleryHideHelper.ensureNoMediaForImageUri(record.imageUri)
                                statusMessage = if (hidden) "갤러리 숨김(.nomedia) 적용 완료" else "갤러리 숨김 적용 실패"
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.VisibilityOff, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("갤러리 숨김 적용")
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            record.tags.forEach { tag ->
                                SuggestionChip(
                                    onClick = {},
                                    label = { Text(tag.name) },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
                                        labelColor = MaterialTheme.colorScheme.primary
                                    ),
                                    border = null
                                )
                            }
                        }

                        if (memoryTypes.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "기억 유형",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                memoryTypes.forEach { typeName ->
                                    val type = MemoryType.fromString(typeName)
                                    SuggestionChip(
                                        onClick = {},
                                        label = { Text(type?.koreanName ?: typeName) },
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                            labelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ),
                                        border = null
                                    )
                                }
                            }
                        }
                    }
                }

                // Local AI Q&A Section
                Text(
                    text = "로컬 비주얼 비서와 대화하기",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                // Prompt Templates
                PromptTemplates { selectedPrompt ->
                    questionInput = selectedPrompt
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        chatMessages.forEach { msg ->
                            ChatBubble(role = msg.role, content = msg.content)
                        }
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = questionInput,
                                onValueChange = { questionInput = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text(if (isAdvancedAnalysisAvailable) "사진에 대해 물어보세요..." else "로컬 AI 모델을 먼저 다운로드해주세요") },
                                shape = RoundedCornerShape(16.dp),
                                maxLines = 3,
                                enabled = !isSendingQuestion && isAdvancedAnalysisAvailable
                            )
                            IconButton(
                                onClick = {
                                    if (questionInput.isNotBlank()) {
                                        isSendingQuestion = true
                                        onSendQuestion(questionInput)
                                        questionInput = ""
                                        isSendingQuestion = false
                                    }
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                enabled = questionInput.isNotBlank() && !isSendingQuestion && isAdvancedAnalysisAvailable
                            ) {
                                if (isSendingQuestion) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                } else {
                                    Icon(Icons.Default.Send, contentDescription = "Send", tint = Color.White)
                                }
                            }
                        }
                    }
                }

                // AI Insights Section
                Text(
                    text = stringResource(R.string.detail_ai_insights),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (latestAnalysis != null) {
                    AIInsightCard(summary = latestAnalysis.sceneSummary)
                } else if (analysisResult != null) {
                    AIInsightCard(
                        summary = analysisResult!!.sceneSummary,
                        suggestedTags = analysisResult!!.suggestedTags,
                        onApply = { onApplyAdvancedAnalysis(analysisResult!!) }
                    )
                } else {
                    OutlinedButton(
                        onClick = { showConsentDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(16.dp),
                        enabled = !isAnalyzing && isAdvancedAnalysisAvailable
                    ) {
                        if (isAnalyzing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(R.string.loading))
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(runAdvancedLabel)
                        }
                    }
                    if (!isAdvancedAnalysisAvailable) {
                        Text(
                            text = stringResource(R.string.detail_ai_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                
                // Location History Section
                if (historyRecords.size > 1) {
                    Text(
                        text = stringResource(R.string.detail_location_history),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        historyRecords.filter { it.id != record.id }.forEach { history ->
                            HistoryItem(
                                record = history,
                                onClick = { onOpenOtherRecord(history.id) }
                            )
                        }
                    }
                }
                
                statusMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                
                Spacer(modifier = Modifier.height(40.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.swipe_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.swipe_delete_message,
                        record.title ?: stringResource(R.string.list_untitled)
                    ) + "\n" + stringResource(R.string.delete_irreversible_notice)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteRecord(record.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text(stringResource(R.string.detail_ai_consent_title)) },
            text = { Text(consentMessage) },
            confirmButton = {
                Button(onClick = {
                    showConsentDialog = false
                    isAnalyzing = true
                    scope.launch {
                        try {
                            analysisResult = onRunAdvancedAnalysis(record)
                            statusMessage = context.getString(R.string.create_analysis_done)
                        } catch (e: Exception) {
                            statusMessage = "${context.getString(R.string.error)}: ${e.message}"
                        } finally {
                            isAnalyzing = false
                        }
                    }
                }) { Text(stringResource(R.string.detail_ai_start)) }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromptTemplates(onTemplateSelected: (String) -> Unit) {
    val templates = listOf(
        "이 사진에서 레시피 추출해줘" to Icons.Default.MenuBook,
        "이 영수증의 총액과 날짜 정리해줘" to Icons.Default.Receipt,
        "사진 속 물건들의 위치 설명해줘" to Icons.Default.Place,
        "이 물건의 용도나 특징 알려줘" to Icons.Default.Help,
        "사진 속 텍스트 요약해줘" to Icons.Default.Summarize,
        "이 장면의 분위기 설명해줘" to Icons.Default.Mood
    )

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        items(templates) { (prompt, icon) ->
            AssistChip(
                onClick = { onTemplateSelected(prompt) },
                label = { Text(prompt, maxLines = 1) },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    }
}

@Composable
private fun ChatBubble(role: String, content: String) {
    val isUser = role == "user"
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            tonalElevation = if (isUser) 0.dp else 1.dp
        ) {
            Text(
                text = content,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AIInsightCard(
    summary: String,
    suggestedTags: List<String>? = null,
    onApply: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        )
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.TipsAndUpdates, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.detail_scene_summary), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = 24.sp
            )

            if (suggestedTags != null) {
                HorizontalDivider(modifier = Modifier.graphicsLayer { alpha = 0.1f })
                Text(stringResource(R.string.detail_suggested_tags), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestedTags.forEach { tag ->
                        SuggestionChip(onClick = {}, label = { Text(tag) })
                    }
                }
                
                Button(
                    onClick = { onApply?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.detail_apply_tags))
                }
            }
        }
    }
}

@Composable
private fun HistoryItem(
    record: PhotoRecord,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val spaceName = record.space ?: stringResource(R.string.detail_unassigned_space)
    val date = java.text.SimpleDateFormat("yyyy.MM.dd", java.util.Locale.getDefault()).format(record.createdAt)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .semantics { contentDescription = "$spaceName, $date 기록 보기" },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AsyncImage(
                model = record.imageUri,
                contentDescription = null,
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spaceName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = date,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun Modifier.size(size: androidx.compose.ui.unit.Dp): Modifier = this.width(size).height(size)
