package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AiModelOption
import com.example.data.BaseDeConhecimento
import com.example.data.SolidconApp
import com.example.data.SupportMessage
import com.example.ui.ChatStatus
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnlineGreen

@Composable
fun SupportChatScreen(
    selectedApp: SolidconApp,
    selectedModel: AiModelOption,
    autoSwitchNotice: String? = null,
    messages: List<SupportMessage>,
    status: ChatStatus,
    onSelectModel: (AiModelOption) -> Unit,
    onDismissAutoSwitchNotice: () -> Unit = {},
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onDismissError: () -> Unit,
    onResetConversation: () -> Unit,
    onBackToApps: () -> Unit,
    onSignOut: (() -> Unit)? = null
) {
    BackHandler(onBack = onBackToApps)

    val colorScheme = MaterialTheme.colorScheme
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val isBusy = status is ChatStatus.Thinking
    val hasConversation = messages.size > 1
    val activeQuickOptions = if (!isBusy) {
        messages.lastOrNull()?.takeIf { !it.fromUser }?.quickOptions.orEmpty()
    } else {
        emptyList()
    }

    LaunchedEffect(messages.size, status, activeQuickOptions.size) {
        val extraItems = (if (isBusy) 1 else 0) + (if (activeQuickOptions.isNotEmpty()) 1 else 0)
        val count = messages.size + extraItems
        if (count > 0) {
            listState.animateScrollToItem((count - 1).coerceAtLeast(0))
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
            ) {
                // Ultra-minimal Red & White Top Header with Back to 5-App Selector
                Surface(
                    color = colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = onBackToApps,
                                    modifier = Modifier.testTag("back_to_apps_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back_to_apps),
                                        tint = colorScheme.onSurface
                                    )
                                }
                                Image(
                                    painter = painterResource(id = R.drawable.avatar_ti_redeeconomia),
                                    contentDescription = stringResource(R.string.cd_robot_avatar),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, colorScheme.primary, CircleShape)
                                )
                                Column {
                                    Text(
                                        text = selectedApp.nomeAmigavel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(OnlineGreen)
                                        )
                                        Text(
                                            text = BaseDeConhecimento.SUBTITULO_STATUS,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                // Clean live AI model switcher pill
                                var showModelMenu by remember { mutableStateOf(false) }
                                Box {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(50))
                                            .border(
                                                1.dp,
                                                colorScheme.primary.copy(alpha = 0.35f),
                                                RoundedCornerShape(50)
                                            )
                                            .clickable(enabled = !isBusy) { showModelMenu = true }
                                            .testTag("model_switcher_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.AutoAwesome,
                                                contentDescription = stringResource(R.string.cd_switch_ai_model),
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = selectedModel.shortLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onPrimaryContainer
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = showModelMenu,
                                        onDismissRequest = { showModelMenu = false },
                                        containerColor = colorScheme.surface
                                    ) {
                                        AiModelOption.entries.forEach { option ->
                                            val isSelected = option == selectedModel
                                            DropdownMenuItem(
                                                modifier = Modifier.testTag("model_option_${option.name.lowercase()}"),
                                                text = {
                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = option.fullLabel,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                            color = if (isSelected) colorScheme.primary else colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = option.description,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                },
                                                trailingIcon = if (isSelected) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = null,
                                                            tint = colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    showModelMenu = false
                                                    onSelectModel(option)
                                                }
                                            )
                                        }
                                    }
                                }

                                if (hasConversation) {
                                    IconButton(
                                        onClick = onResetConversation,
                                        modifier = Modifier.testTag("reset_chat_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = stringResource(R.string.cd_new_chat),
                                            tint = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (onSignOut != null) {
                                    IconButton(
                                        onClick = onSignOut,
                                        modifier = Modifier.testTag("sign_out_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = stringResource(R.string.cd_sign_out),
                                            tint = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = colorScheme.outlineVariant, thickness = 1.dp)
                        AnimatedVisibility(visible = !autoSwitchNotice.isNullOrBlank()) {
                            Surface(
                                color = colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onDismissAutoSwitchNotice() }
                                    .testTag("auto_switch_notice")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = autoSwitchNotice.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Clean Minimal Messages List + Clickable Dynamic Options
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(colorScheme.surfaceContainerLow),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        MinimalMessageBubble(message = msg)
                    }

                    // Clickable Red & White Suggestion Buttons under the latest bot reply
                    if (activeQuickOptions.isNotEmpty()) {
                        item(key = "active_quick_options_${messages.lastOrNull()?.id}") {
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn() + slideInVertically { it / 4 }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 36.dp, top = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    activeQuickOptions.forEachIndexed { idx, option ->
                                        ClickableOptionButton(
                                            label = option,
                                            onClick = { onSendMessage(option) },
                                            modifier = Modifier.testTag("quick_option_$idx")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Minimal Typing Indicator + High-Contrast Fluid Progress Bar
                    if (status is ChatStatus.Thinking) {
                        item(key = "thinking_bubble") {
                            TypingProgressBubble(
                                label = status.label,
                                isCompleting = status.isCompleting,
                                expectedDurationMs = status.expectedDurationMs
                            )
                        }
                    }
                }

                // Friendly Error Strip (only if something fails)
                AnimatedVisibility(visible = status is ChatStatus.Error) {
                    val errMsg = (status as? ChatStatus.Error)?.message.orEmpty()
                    Surface(
                        color = colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissError) {
                                Text("Fechar", color = colorScheme.primary)
                            }
                        }
                    }
                }

                // Clean Minimal Bottom Input Bar
                Surface(
                    color = colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        HorizontalDivider(color = colorScheme.outlineVariant, thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.chat_placeholder),
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                enabled = !isBusy,
                                maxLines = 4,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colorScheme.primary,
                                    unfocusedBorderColor = colorScheme.outlineVariant,
                                    focusedContainerColor = colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = colorScheme.surfaceContainerLow
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (inputText.isNotBlank() && !isBusy) {
                                            val q = inputText
                                            inputText = ""
                                            onSendMessage(q)
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_input_field")
                            )

                            if (isBusy) {
                                Surface(
                                    shape = CircleShape,
                                    color = colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .clickable { onStopGeneration() }
                                        .testTag("stop_generation_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Stop,
                                            contentDescription = stringResource(R.string.cd_stop_generation),
                                            tint = colorScheme.primary
                                        )
                                    }
                                }
                            } else {
                                val canSend = inputText.isNotBlank()
                                Surface(
                                    shape = CircleShape,
                                    color = if (canSend) colorScheme.primary else colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = canSend) {
                                            val q = inputText
                                            inputText = ""
                                            onSendMessage(q)
                                        }
                                        .testTag("send_message_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = stringResource(R.string.cd_send_message),
                                            tint = if (canSend) colorScheme.onPrimary else colorScheme.onSurfaceVariant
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
private fun ClickableOptionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)

    Surface(
        shape = shape,
        color = colorScheme.surface,
        modifier = modifier
            .widthIn(max = 310.dp)
            .heightIn(min = 48.dp)
            .clip(shape)
            .border(1.2.dp, colorScheme.primary.copy(alpha = 0.42f), shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.primary,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MinimalMessageBubble(message: SupportMessage) {
    val colorScheme = MaterialTheme.colorScheme
    if (message.fromUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 6.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp
                ),
                color = colorScheme.primary,
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
                )
            }
        }
    } else {
        RobotBubbleContainer {
            Text(
                text = formatFriendlyMarkdown(message.text, colorScheme.primary),
                style = MaterialTheme.typography.bodyLarge,
                color = colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RobotBubbleContainer(content: @Composable () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Image(
            painter = painterResource(id = R.drawable.avatar_ti_redeeconomia),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(28.dp)
                .clip(CircleShape)
                .border(1.dp, colorScheme.primary.copy(alpha = 0.5f), CircleShape)
        )
        Surface(
            shape = RoundedCornerShape(
                topStart = 6.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp
            ),
            color = colorScheme.surface,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .border(
                    width = 1.dp,
                    color = colorScheme.outlineVariant,
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 20.dp,
                        bottomStart = 20.dp,
                        bottomEnd = 20.dp
                    )
                )
        ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                content()
            }
        }
    }
}

private val PROGRESS_DECEL_EASING = CubicBezierEasing(0.18f, 0.72f, 0.32f, 1.0f)

@Composable
private fun TypingProgressBubble(
    label: String,
    isCompleting: Boolean,
    expectedDurationMs: Int
) {
    val colorScheme = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }

    LaunchedEffect(isCompleting) {
        if (isCompleting) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 350,
                    easing = FastOutSlowInEasing
                )
            )
        } else {
            progress.animateTo(
                targetValue = 0.92f,
                animationSpec = tween(
                    durationMillis = expectedDurationMs,
                    easing = PROGRESS_DECEL_EASING
                )
            )
        }
    }

    RobotBubbleContainer {
        Column(
            modifier = Modifier.widthIn(min = 196.dp, max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.primary
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colorScheme.onSurface.copy(alpha = 0.16f))
                    .border(
                        width = 0.5.dp,
                        color = colorScheme.outline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(50)
                    )
                    .testTag("typing_progress_bar")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction = progress.value.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(50))
                        .background(colorScheme.primary)
                )
            }
        }
    }
}

private fun formatFriendlyMarkdown(raw: String, accentColor: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < raw.length) {
            if (i + 1 < raw.length && raw[i] == '*' && raw[i + 1] == '*') {
                val close = raw.indexOf("**", i + 2)
                if (close != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(raw.substring(i + 2, close))
                    }
                    i = close + 2
                    continue
                }
            }
            if (raw[i] == '`') {
                val close = raw.indexOf('`', i + 1)
                if (close != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = MonoFontFamily,
                            color = accentColor,
                            fontWeight = FontWeight.Medium
                        )
                    ) {
                        append(raw.substring(i + 1, close))
                    }
                    i = close + 1
                    continue
                }
            }
            append(raw[i])
            i++
        }
    }
}
