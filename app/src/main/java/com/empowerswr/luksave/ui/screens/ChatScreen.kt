package com.empowerswr.luksave.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.empowerswr.luksave.ChatMessage
import com.empowerswr.luksave.ChatThread
import com.empowerswr.luksave.EmpowerViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HeaderTeal = Color(0xFF075E54)
private val OutgoingLight = Color(0xFFDCF8C6)
private val OutgoingDark = Color(0xFF005C4B)
private val IncomingLight = Color(0xFFFFFFFF)
private val IncomingDark = Color(0xFF1F2C34)
private val ChatBgLight = Color(0xFFECE5DD)
private val ChatBgDark = Color(0xFF0B141A)
private val SendGreen = Color(0xFF25D366)
private val ListBgDark = Color(0xFF111B21)
private val RowDividerLight = Color(0xFFE9EDEF)
private val RowDividerDark = Color(0xFF222D34)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: EmpowerViewModel,
    context: Context,
    navController: NavController
) {
    val messages by viewModel.chatMessages.collectAsState()
    val threads by viewModel.chatThreads.collectAsState()
    val listReady by viewModel.chatListReady.collectAsState()
    val openThreadId by viewModel.chatThreadId.collectAsState()
    val typing by viewModel.chatTyping.collectAsState()
    val error by viewModel.chatError.collectAsState()
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    val dark = isSystemInDarkTheme()
    val chatBg = if (dark) ChatBgDark else ChatBgLight
    val openThread = threads.firstOrNull { it.id == openThreadId }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty()) return
        viewModel.sendChatMessage(text)
        draft = ""
    }

    LaunchedEffect(Unit) { viewModel.loadChat(context) }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.markChatRead(context)
            viewModel.stopChatPolling()
        }
    }
    LaunchedEffect(messages.size, openThreadId) {
        if (openThreadId != null && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    BackHandler(enabled = openThreadId != null) {
        viewModel.closeChatThread(context)
        draft = ""
    }

    if (openThreadId == null) {
        ChatListScreen(
            threads = threads,
            listReady = listReady,
            error = error,
            dark = dark,
            onBack = { navController.popBackStack() },
            onOpen = { viewModel.openChatThread(context, it.id) }
        )
        return
    }

    val headerTitle = openThread?.let { chatDisplayTitle(it) } ?: "Chat"
    val isPersonal = (openThread?.thread_type ?: "personal") == "personal"

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        val subtitle = when {
                            typing -> "typing..."
                            isPersonal -> "online"
                            else -> openThread?.member_count?.let { "$it workers" }.orEmpty()
                        }
                        if (subtitle.isNotEmpty()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.closeChatThread(context)
                        draft = ""
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = HeaderTeal,
                    titleContentColor = Color.White
                )
            )
        },
        containerColor = chatBg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(chatBg)
        ) {
            error?.let { message ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                if (messages.isEmpty() && error == null) {
                    item {
                        DateChip("Today")
                        Text(
                            text = if (isPersonal) {
                                "Ask Empower a question. Bae mifala ansa long here."
                            } else {
                                "No messages yet."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp)
                        )
                    }
                }
                itemsIndexed(messages, key = { _, m -> m.id }) { index, message ->
                    val showDate = index == 0 ||
                            chatDay(messages[index - 1].created_at) != chatDay(message.created_at)
                    if (showDate) DateChip(formatChatDate(message.created_at))
                    ChatBubble(message, dark)
                    Spacer(Modifier.height(4.dp))
                }
                if (typing) {
                    item {
                        Text(
                            text = if (isPersonal) "Empower Assistant i stap type..." else "typing...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (dark) Color(0xFF1F2C34) else Color(0xFFF0F0F0))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    color = if (dark) Color(0xFF2A3942) else Color.White,
                    shadowElevation = 1.dp
                ) {
                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Raetem mesej blong yu") },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        )
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = { send() },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = SendGreen,
                        contentColor = Color.White,
                        disabledContainerColor = SendGreen.copy(alpha = 0.4f),
                        disabledContentColor = Color.White.copy(alpha = 0.7f)
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatListScreen(
    threads: List<ChatThread>,
    listReady: Boolean,
    error: String?,
    dark: Boolean,
    onBack: () -> Unit,
    onOpen: (ChatThread) -> Unit
) {
    val listBg = if (dark) ListBgDark else Color.White
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Chats",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = HeaderTeal,
                    titleContentColor = Color.White
                )
            )
        },
        containerColor = listBg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(listBg)
        ) {
            error?.let { message ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            when {
                !listReady && threads.isEmpty() && error == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HeaderTeal)
                    }
                }
                threads.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No chats yet",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(threads, key = { it.id }) { thread ->
                            ChatListRow(thread, dark, onClick = { onOpen(thread) })
                            HorizontalDivider(
                                color = if (dark) RowDividerDark else RowDividerLight,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 80.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatListRow(thread: ChatThread, dark: Boolean, onClick: () -> Unit) {
    val title = chatDisplayTitle(thread)
    val preview = thread.last?.trim().orEmpty().ifEmpty { "No messages yet" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(HeaderTeal, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = chatInitials(title),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (dark) Color(0xFFE9EDEF) else Color(0xFF111B21),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatListTime(thread.updated_at),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = preview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun DateChip(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0x99B0B0B0)
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage, dark: Boolean) {
    val mine = message.sender == "user"
    val bubbleColor = when {
        mine && dark -> OutgoingDark
        mine -> OutgoingLight
        dark -> IncomingDark
        else -> IncomingLight
    }
    val textColor = if (mine && dark) Color(0xFFE8F5E9) else if (dark) Color(0xFFECEFF1) else Color(0xFF111B21)
    val shape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (mine) 16.dp else 4.dp,
        bottomEnd = if (mine) 4.dp else 16.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start
    ) {
        if (!mine) {
            Text(
                text = message.sender_name,
                style = MaterialTheme.typography.labelSmall,
                color = HeaderTeal,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
            )
        }
        Surface(
            modifier = Modifier.widthIn(max = 300.dp),
            color = bubbleColor,
            shape = shape,
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)) {
                Text(text = message.body, color = textColor, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = formatChatTime(message.created_at),
                    fontSize = 11.sp,
                    color = textColor.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 2.dp)
                )
            }
        }
    }
}

private fun chatDisplayTitle(thread: ChatThread): String {
    val type = thread.thread_type?.ifBlank { "personal" } ?: "personal"
    val title = thread.title.trim()
    return when {
        type == "personal" && (title.isEmpty() || title.equals("Ask Empower", ignoreCase = true)) ->
            "Empower Assistant"
        title.isNotEmpty() -> title
        type == "staff_direct" -> "Empower"
        else -> "Team chat"
    }
}

private fun chatInitials(title: String): String {
    val parts = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> "C"
    }
}

private fun chatDay(epochSeconds: Long): LocalDate =
    Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()).toLocalDate()

private fun formatChatDate(epochSeconds: Long): String {
    val date = chatDay(epochSeconds)
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
    }
}

private fun formatChatTime(epochSeconds: Long): String =
    Instant.ofEpochSecond(epochSeconds)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a"))

private fun formatListTime(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val date = chatDay(epochSeconds)
    val today = LocalDate.now()
    return when (date) {
        today -> formatChatTime(epochSeconds)
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM"))
    }
}
