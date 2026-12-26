// baresip+ M3: one conversation, opened from the Chats tab, a contact or a notification.
// Takes the place of upstream's ChatScreen under the same route.
package com.tutpro.baresip.plus.custom

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.Api
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.BaresipService.Companion.circleGreen
import com.tutpro.baresip.plus.BaresipService.Companion.colorblind
import com.tutpro.baresip.plus.BlockRule
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.MESSAGE_DOWN
import com.tutpro.baresip.plus.MESSAGE_UP
import com.tutpro.baresip.plus.MESSAGE_UP_FAIL
import com.tutpro.baresip.plus.MESSAGE_UP_WAIT
import com.tutpro.baresip.plus.MainActivity
import com.tutpro.baresip.plus.Message
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.chatScreenRoute
import com.tutpro.baresip.plus.handleIntent
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Same route and arguments as upstream's chatScreenRoute, which still serves PHONE_UI = false. */
fun NavGraphBuilder.customChatScreenRoute(navController: NavController, viewModel: ViewModel) {
    if (!PHONE_UI) {
        chatScreenRoute(navController, viewModel)
        return
    }
    composable(
        route = "chat/{aor}/{peer}",
        arguments = listOf(
            navArgument("aor") { type = NavType.StringType },
            navArgument("peer") { type = NavType.StringType }
        )
    ) { entry ->
        val aor = entry.arguments?.getString("aor")!!
        val peerUri = entry.arguments?.getString("peer")!!
        val account = Account.ofAor(aor)
        if (account == null)
            LaunchedEffect(Unit) { navController.navigateUp() }
        else
            // A message from someone else replaces the open chat in place (singleTop):
            // the key keeps drafts, attachments and scroll position from leaking into it.
            key(aor, peerUri) { PhoneChat(navController, viewModel, account, peerUri) }
    }
}

@Composable
private fun PhoneChat(navController: NavController, viewModel: ViewModel, account: Account, peerUri: String) {
    val ctx = LocalContext.current
    val all = BaresipService.messages
    val messages = remember(all) { all.asReversed().filter { it.aor == account.aor && it.peerUri == peerUri } }
    var error by remember { mutableStateOf<String?>(null) }

    LifecycleResumeEffect(messages) {
        markRead(ctx, account, peerUri)
        onPauseOrDispose {}
    }

    fun trySend(text: String, images: List<Uri>): Boolean {
        error = sendMessage(ctx, account, peerUri, text, images)
        return error == null
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { ChatTopBar(ctx, navController, viewModel, account, peerUri, canDelete = messages.isNotEmpty()) },
        bottomBar = { Composer(viewModel, account, peerUri, onSend = ::trySend) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Which account the chat belongs to only matters when there are several.
            if (BaresipService.uas.value.size > 1) AccountLine(account)
            Conversation(
                ctx, messages,
                modifier = Modifier.weight(1f),
                onResend = { failed ->
                    if (trySend(failed.message, failed.images.map { Uri.fromFile(File(it)) })) failed.delete()
                }
            )
        }
    }

    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text(stringResource(R.string.notice)) },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text(stringResource(R.string.ok)) } }
        )
    }
}

/** Marks the chat read; the service also takes down the message notification. */
private fun markRead(ctx: Context, account: Account, peerUri: String) {
    Message.updateMessagesFromPearRead(account.aor, peerUri)
    account.unreadMessages = Message.unreadMessages(account.aor)
    try {
        ctx.startService(Intent(ctx, BaresipService::class.java).setAction("Clear Unread")
            .putExtra("uap", account.accp).putExtra("peer", peerUri))
    } catch (e: Exception) {
        Log.e(TAG, "Failed to start service to clear unread: $e")
    }
}

/** Upstream's send steps (NewMessage in ChatScreen.kt). Returns why nothing was sent, or null.
 *  Unlike upstream, a missing telephony provider is reported before the message is stored,
 *  so it doesn't stay in the chat as "sending" for ever. */
private fun sendMessage(ctx: Context, account: Account, peerUri: String, text: String, images: List<Uri>): String? {
    val aor = account.aor
    val ua = UserAgent.ofAor(aor) ?: return ctx.getString(R.string.sending_failed)
    var sipUri = peerUri
    if (account.isMobile) {
        if (ua.status != circleGreen.getValue(colorblind)) return Utils.mobileStatusMessage(ctx, ua.status)
        if (!Utils.isDefaultSmsApp(ctx)) return ctx.getString(R.string.enable_default_messaging)
    } else if (Utils.isTelUri(peerUri)) {
        if (account.telProvider == "")
            return String.format(ctx.getString(R.string.no_telephony_provider), Utils.plainAor(aor))
        sipUri = Utils.telToSip(peerUri, account)
    }

    val time = System.currentTimeMillis()
    // Keep our own copy of the images: access to the picked ones ends with the app.
    val copies = images.mapIndexedNotNull { i, uri ->
        Utils.copyUriToInternalStorage(ctx, uri, File(ctx.filesDir, "mms_images"), "mms_outgoing_${time}_$i.jpg")
    }
    if (text.isEmpty() && copies.isEmpty()) return ctx.getString(R.string.sending_failed)
    Message(aor, peerUri, text, time, MESSAGE_UP_WAIT, 0, "", false, copies).add()

    fun failed() {
        val reason = ctx.getString(R.string.message_failed)
        Toast.makeText(ctx, "$reason!", Toast.LENGTH_SHORT).show()
        Message.updateMessageStatus(aor, time, MESSAGE_UP_FAIL, reason)
    }
    if (account.isMobile) {
        val destination = Utils.uriUserPart(peerUri).removeSuffix("/")
        if (copies.isNotEmpty())
            // Not the screen's scope: leaving the chat must not lose the result.
            CoroutineScope(Dispatchers.Main).launch {
                if (!Utils.sendMms(ctx.applicationContext, aor, destination, text, copies, time)) failed()
            }
        else if (!Utils.sendSms(ctx, aor, destination, text, time)) failed()
    }
    else if (Api.message_send(ua.uap, sipUri, text, time.toString()) != 0) failed()
    else Message.updateMessageStatus(aor, time, MESSAGE_UP)
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    account: Account,
    peerUri: String,
    canDelete: Boolean
) {
    val contact = Contact.findContact(peerUri)
    val name = peerName(ctx, peerUri, account)
    val address = peerAddress(ctx, peerUri, account, name)
    // Nobody to add, block or call behind an anonymous message.
    val known = !peerUri.contains("anonymous") && peerUri != stringResource(R.string.unknown)
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun call(action: String) {
        val ua = UserAgent.ofAor(account.aor) ?: return
        val intent = Intent(ctx, MainActivity::class.java).putExtra("uap", ua.uap).putExtra("peer", peerUri)
        handleIntent(ctx, viewModel, intent, action)
        navController.navigate("main") {
            popUpTo("main")
            launchSingleTop = true
        }
    }

    TopAppBar(
        navigationIcon = {
            IconButton(onClick = { navController.navigateUp() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.m3_back))
            }
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(enabled = contact != null) {
                        navController.navigate("contact/${Uri.encode(contact!!.name())}/old")
                    }
                    .padding(end = 8.dp)
            ) {
                PeerAvatar(peerUri, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    if (address.isNotEmpty())
                        Text(address, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        actions = {
            if (known) {
                if (!account.isMobile)
                    IconButton(onClick = { call("video call") }) {
                        Icon(Icons.Outlined.Videocam, stringResource(R.string.video_call))
                    }
                IconButton(onClick = { call("call") }) {
                    Icon(Icons.Outlined.Call, stringResource(R.string.call))
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.m3_more_options))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false },
                    shape = MaterialTheme.shapes.large) {
                    val email = (contact as? Contact.BaresipContact)?.email.orEmpty()
                    if (email.isNotEmpty())
                        MenuItem(Icons.Outlined.Email, stringResource(R.string.email)) {
                            menuOpen = false
                            try {
                                ctx.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$email".toUri()))
                            } catch (e: Exception) {
                                Log.e(TAG, "Failed to start email activity: ${e.message}")
                            }
                        }
                    if (known && contact == null)
                        MenuItem(Icons.Outlined.PersonAddAlt, stringResource(R.string.add_contact)) {
                            menuOpen = false
                            navController.navigate("contact/${Uri.encode(peerUri)}/new")
                        }
                    if (known)
                        MenuItem(Icons.Outlined.Block, stringResource(R.string.block)) {
                            menuOpen = false
                            if (!BlockRule.exists(account.aor, peerUri)) BlockRule(account.aor, peerUri).add()
                            Toast.makeText(ctx, R.string.blocked, Toast.LENGTH_SHORT).show()
                        }
                    MenuItem(Icons.Outlined.Delete, stringResource(R.string.delete), enabled = canDelete) {
                        menuOpen = false
                        confirmDelete = true
                    }
                }
            }
        }
    )

    if (confirmDelete)
        ConfirmDelete(String.format(stringResource(R.string.short_chat_question), name),
            onDismiss = { confirmDelete = false }) {
            deleteChats(account, peerUri)
            navController.navigateUp()
        }
}

@Composable
private fun MenuItem(icon: ImageVector, text: String, enabled: Boolean = true, onClick: () -> Unit) =
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, enabled = enabled, onClick = onClick)

@Composable
private fun AccountLine(account: Account) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusDot(account.aor, size = 12.dp)
        Spacer(Modifier.width(8.dp))
        Text(account.text(), style = MaterialTheme.typography.labelMedium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun day(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()

/** Messages from the same side within five minutes of each other are drawn as one group. */
private fun sameGroup(a: Message, b: Message?): Boolean =
    b != null && (a.direction == MESSAGE_DOWN) == (b.direction == MESSAGE_DOWN) &&
        abs(a.timeStamp - b.timeStamp) < 5 * DateUtils.MINUTE_IN_MILLIS && day(a.timeStamp) == day(b.timeStamp)

/** [messages] are latest first. */
@Composable
private fun Conversation(
    ctx: Context,
    messages: List<Message>,
    modifier: Modifier,
    onResend: (Message) -> Unit
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<Message?>(null) }
    var toSelect by remember { mutableStateOf<String?>(null) }
    // Stable keys, so the list stays where it is when messages come and go: the time, plus a
    // counter for messages that share it, counted from the oldest.
    val keys = remember(messages) {
        val seen = HashMap<Long, Int>()
        messages.asReversed().map { m ->
            val n = seen.merge(m.timeStamp, 1, Int::plus)
            "${m.timeStamp}:$n"
        }.asReversed()
    }
    val scrolledUp by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }

    // Follow new messages, unless one is reading further up. One's own always show.
    LaunchedEffect(keys.firstOrNull()) {
        val newest = messages.firstOrNull() ?: return@LaunchedEffect
        if (newest.direction != MESSAGE_DOWN || !scrolledUp) listState.animateScrollToItem(0)
    }

    Box(modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            itemsIndexed(messages, key = { i, _ -> keys[i] }) { i, message ->
                val older = messages.getOrNull(i + 1)
                Column(Modifier.fillMaxWidth().animateItem()) {
                    if (older == null || day(older.timeStamp) != day(message.timeStamp))
                        DayHeader(ctx, message.timeStamp)
                    MessageBubble(
                        ctx, message,
                        joinsOlder = sameGroup(message, older),
                        joinsNewer = sameGroup(message, messages.getOrNull(i - 1)),
                        onResend = { onResend(message) },
                        onSelectText = { toSelect = message.message },
                        onDelete = { toDelete = message }
                    )
                }
            }
        }
        if (scrolledUp)
            SmallFloatingActionButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.m3_latest_messages)) }
    }

    toDelete?.let { message ->
        ConfirmDelete(stringResource(R.string.short_message_question), onDismiss = { toDelete = null }) {
            message.delete()
        }
    }
    toSelect?.let { text ->
        AlertDialog(
            onDismissRequest = { toSelect = null },
            text = {
                SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = { TextButton(onClick = { toSelect = null }) { Text(stringResource(R.string.ok)) } }
        )
    }
}

@Composable
private fun DayHeader(ctx: Context, time: Long) {
    val daysAgo = LocalDate.now().toEpochDay() - day(time).toEpochDay()
    Text(
        text = when (daysAgo) {
            0L -> stringResource(R.string.today)
            1L -> DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS)
                .toString()
            else -> DateUtils.formatDateTime(ctx, time,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL)
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        textAlign = TextAlign.Center
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    ctx: Context,
    message: Message,
    joinsOlder: Boolean,
    joinsNewer: Boolean,
    onResend: () -> Unit,
    onSelectText: () -> Unit,
    onDelete: () -> Unit
) {
    val received = message.direction == MESSAGE_DOWN
    val failed = message.direction == MESSAGE_UP_FAIL
    var menuOpen by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    val side = if (received) Alignment.Start else Alignment.End
    val joined = 6.dp
    val round = 20.dp
    val top = if (joinsOlder) joined else round
    val bottom = if (joinsNewer) joined else round
    val shape = if (received) RoundedCornerShape(top, round, round, bottom)
        else RoundedCornerShape(round, top, bottom, round)

    Column(
        modifier = Modifier.fillMaxWidth().padding(
            start = if (received) 0.dp else 56.dp,
            end = if (received) 56.dp else 0.dp,
            top = if (joinsOlder) 2.dp else 10.dp
        ),
        horizontalAlignment = side
    ) {
        Box {
            Surface(
                shape = shape,
                color = when {
                    failed -> MaterialTheme.colorScheme.errorContainer
                    received -> MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier.clip(shape).combinedClickable(
                    onClick = { if (failed) menuOpen = true else showTime = !showTime },
                    onLongClick = { menuOpen = true }
                )
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    if (message.message.isNotEmpty())
                        Text(message.message, style = MaterialTheme.typography.bodyLarge)
                    message.images.forEach { image ->
                        AsyncImage(
                            model = image,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.padding(vertical = 4.dp)
                                .sizeIn(maxWidth = 240.dp, maxHeight = 240.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false },
                shape = MaterialTheme.shapes.large) {
                if (failed)
                    MenuItem(Icons.Outlined.Refresh, stringResource(R.string.m3_send_again)) {
                        menuOpen = false
                        onResend()
                    }
                if (message.message.isNotEmpty()) {
                    MenuItem(Icons.Outlined.ContentCopy, stringResource(android.R.string.copy)) {
                        menuOpen = false
                        ctx.getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("", message.message))
                    }
                    MenuItem(Icons.Outlined.TextFields, stringResource(R.string.m3_select_text)) {
                        menuOpen = false
                        onSelectText()
                    }
                }
                MenuItem(Icons.Outlined.Delete, stringResource(R.string.delete)) {
                    menuOpen = false
                    onDelete()
                }
            }
        }
        // The last message of a group carries the time; failed and waiting ones always do.
        if (!joinsNewer || showTime || failed || message.direction == MESSAGE_UP_WAIT)
            MessageStatus(ctx, message)
    }
}

@Composable
private fun MessageStatus(ctx: Context, message: Message) {
    val failed = message.direction == MESSAGE_UP_FAIL
    val color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (failed) {
            Text(
                message.responseReason.ifEmpty {
                    if (message.responseCode != 0) message.responseCode.toString()
                    else stringResource(R.string.sending_failed)
                },
                style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
            )
            Text("·", style = MaterialTheme.typography.labelSmall, color = color)
        }
        Text(DateUtils.formatDateTime(ctx, message.timeStamp, DateUtils.FORMAT_SHOW_TIME),
            style = MaterialTheme.typography.labelSmall, color = color)
        val status = when (message.direction) {
            MESSAGE_UP -> Icons.Filled.Check to stringResource(R.string.m3_sent)
            MESSAGE_UP_WAIT -> Icons.Filled.Schedule to stringResource(R.string.m3_sending)
            MESSAGE_UP_FAIL -> Icons.Filled.ErrorOutline to stringResource(R.string.message_failed)
            else -> null
        }
        status?.let { (icon, label) -> Icon(icon, label, tint = color, modifier = Modifier.size(14.dp)) }
    }
}

@Composable
private fun Composer(
    viewModel: ViewModel,
    account: Account,
    peerUri: String,
    onSend: (String, List<Uri>) -> Boolean
) {
    // The view model keeps the draft while one visits other screens.
    var text by rememberSaveable { mutableStateOf(viewModel.getAorPeerMessage(account.aor, peerUri)) }
    val images = remember { mutableStateListOf<Uri>() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) {
        images.addAll(it)
    }
    fun edit(new: String) {
        text = new
        viewModel.updateAorPeerMessage(account.aor, peerUri, new)
    }

    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (images.isNotEmpty())
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(images) { uri ->
                    Box {
                        AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)))
                        Icon(
                            Icons.Filled.Cancel, stringResource(R.string.delete),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.TopEnd).clickable { images.remove(uri) }
                                .padding(4.dp).size(20.dp)
                        )
                    }
                }
            }
        Row(verticalAlignment = Alignment.Bottom) {
            TextField(
                value = text,
                onValueChange = ::edit,
                placeholder = { Text(stringResource(R.string.new_message)) },
                maxLines = 5,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                // Only a mobile account can send pictures (MMS).
                trailingIcon = if (!account.isMobile) null else {
                    {
                        IconButton(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Icon(Icons.Outlined.AddPhotoAlternate, stringResource(R.string.m3_attach_image)) }
                    }
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = {
                    if (onSend(text, images.toList())) {
                        images.clear()
                        edit("")
                    }
                },
                enabled = text.isNotBlank() || images.isNotEmpty(),
                modifier = Modifier.size(56.dp)
            ) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.m3_send)) }
        }
    }
}
