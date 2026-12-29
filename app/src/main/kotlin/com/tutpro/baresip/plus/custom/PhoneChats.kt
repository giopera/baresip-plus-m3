// baresip+ M3: the Chats tab of the home screen. A chat itself opens in PhoneChat.
package com.tutpro.baresip.plus.custom

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.BlockRule
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.MESSAGE_DOWN
import com.tutpro.baresip.plus.MESSAGE_UP_FAIL
import com.tutpro.baresip.plus.MESSAGE_UP_WAIT
import com.tutpro.baresip.plus.Message
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.checkLockedAndToast
import kotlinx.coroutines.delay

/** SIP gives up on a message after 32 seconds without an answer. */
private const val ANSWER_TIMEOUT = 40_000L

/** The direction of [message], with a SIP message nobody answered as failed. Upstream only hears
 *  about answers (BaresipService.messageResponse()): without one a message would wait forever. */
@Composable
internal fun messageState(message: Message): Int {
    if (message.direction != MESSAGE_UP_WAIT || UserAgent.ofAor(message.aor)?.account?.isMobile == true)
        return message.direction
    fun left() = message.timeStamp + ANSWER_TIMEOUT - System.currentTimeMillis()
    var timedOut by remember(message.timeStamp) { mutableStateOf(left() <= 0) }
    LaunchedEffect(message.timeStamp) {
        delay(left())
        timedOut = true
    }
    return if (timedOut) MESSAGE_UP_FAIL else MESSAGE_UP_WAIT
}

/** One chat: its newest message, and whether any of its messages is unread. */
private class ChatRow(val last: Message, val unread: Boolean)

/** The account's chats, latest first: one per peer, as upstream's ChatsScreen lists them. */
private fun chatRows(aor: String): List<ChatRow> {
    val messages = synchronized(BaresipService.messagesLock) { BaresipService.messages }
    return messages.asReversed().filter { it.aor == aor }.groupBy { it.peerUri }.values
        .map { ofPeer -> ChatRow(ofPeer.first(), ofPeer.any { it.new }) }
}

/** Deletes the account's chat with [peerUri], or all its chats when null. */
internal fun deleteChats(account: Account, peerUri: String?) {
    synchronized(BaresipService.messagesLock) {
        BaresipService.messages = BaresipService.messages.filterNot {
            it.aor == account.aor && (peerUri == null || it.peerUri == peerUri)
        }
    }
    Message.save()
    account.unreadMessages = Message.unreadMessages(account.aor)
}

internal fun openChat(navController: NavController, account: Account, peerUri: String) =
    navController.navigate("chat/${Uri.encode(account.aor)}/${Uri.encode(peerUri)}")

/** Chats of the selected account. Unlike upstream's list, showing it doesn't mark everything
 *  read (one swipes past this tab): a chat stays unread until it is opened. [refresh] changes
 *  when messages changed in place. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatsTab(
    ctx: Context,
    navController: NavController,
    account: Account?,
    refresh: Any?,
    onNewChat: () -> Unit
) {
    if (account == null) {
        NoAccount(ctx, navController)
        return
    }
    val messages = BaresipService.messages
    val chats = remember(account.aor, messages, refresh) { chatRows(account.aor) }
    var toDelete by remember(account.aor) { mutableStateOf<String?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "header") {
            Text(
                stringResource(R.string.m3_chats),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp)
            )
        }
        if (chats.isEmpty())
            item(key = "empty") {
                Box(Modifier.fillParentMaxHeight(0.8f)) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Outlined.Chat,
                        title = stringResource(R.string.m3_no_chats),
                        hint = stringResource(R.string.m3_no_chats_hint),
                        action = stringResource(R.string.m3_new_chat),
                        onAction = onNewChat
                    )
                }
            }
        items(chats, key = { "chat:${it.last.peerUri}" }) { chat ->
            ChatListItem(ctx, navController, account, chat, onDelete = { toDelete = chat.last.peerUri })
        }
    }

    toDelete?.let { peerUri ->
        ConfirmDelete(
            String.format(stringResource(R.string.short_chat_question), peerName(ctx, peerUri, account)),
            onDismiss = { toDelete = null }
        ) { deleteChats(account, peerUri) }
    }
}

/** Blocked messages and delete all, for the account pill's menu while the Chats tab shows. */
@Composable
internal fun ChatsMenuItems(ctx: Context, navController: NavController, account: Account, onDone: () -> Unit,
                            onDeleteAll: () -> Unit) {
    MenuItem(Icons.Outlined.Block, stringResource(R.string.blocked_messages)) {
        onDone()
        if (!checkLockedAndToast(ctx)) navController.navigate("blocked/message/${account.aor}")
    }
    MenuItem(Icons.Outlined.DeleteSweep, stringResource(R.string.m3_delete_all_chats),
        enabled = BaresipService.messages.any { it.aor == account.aor }) {
        onDone()
        if (!checkLockedAndToast(ctx)) onDeleteAll()
    }
}

@Composable
internal fun ConfirmDeleteAllChats(account: Account, onDismiss: () -> Unit) =
    ConfirmDelete(String.format(stringResource(R.string.delete_chats_alert), account.text()), onDismiss) {
        deleteChats(account, null)
    }

/** The address a chat with [uri] is kept under, or null when the account can't write to it. */
internal fun chatUri(account: Account, uri: String): String? = when {
    account.isMobile -> uri.takeIf { Utils.isTelUri(it) }
    !Utils.isTelUri(uri) -> uri
    account.telProvider == "" -> null
    else -> Utils.telToSip(uri, account)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatListItem(
    ctx: Context,
    navController: NavController,
    account: Account,
    chat: ChatRow,
    onDelete: () -> Unit
) {
    val message = chat.last
    val peerUri = message.peerUri
    var menuOpen by remember { mutableStateOf(false) }
    val failed = messageState(message) == MESSAGE_UP_FAIL
    val weight = if (chat.unread) FontWeight.Bold else null

    Box {
        ListItem(
            modifier = Modifier.combinedClickable(
                onClick = { if (!checkLockedAndToast(ctx)) openChat(navController, account, peerUri) },
                onLongClick = { if (!checkLockedAndToast(ctx)) menuOpen = true }
            ),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { PeerAvatar(peerUri, 44.dp) },
            headlineContent = {
                Text(peerName(ctx, peerUri, account), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = weight)
            },
            supportingContent = {
                val text = message.message.ifEmpty { if (message.images.isNotEmpty()) "📷" else "…" }
                Text(
                    if (message.direction == MESSAGE_DOWN) text else "${stringResource(R.string.you)}: $text",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = weight,
                    color = when {
                        failed -> MaterialTheme.colorScheme.error
                        chat.unread -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            },
            trailingContent = {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        DateUtils.formatDateTime(ctx, message.timeStamp,
                            if (DateUtils.isToday(message.timeStamp)) DateUtils.FORMAT_SHOW_TIME
                            else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL),
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (chat.unread) Badge(Modifier.padding(top = 8.dp))
                }
            }
        )
        // Upstream's long-press choices. An anonymous peer can only be deleted.
        Box(Modifier.align(Alignment.BottomCenter)) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false },
                shape = MaterialTheme.shapes.large) {
                if (!peerUri.contains("anonymous") && peerUri != stringResource(R.string.unknown)) {
                    if (Contact.findContact(peerUri) == null)
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.add_contact)) },
                            leadingIcon = { Icon(Icons.Outlined.PersonAddAlt, null) },
                            onClick = {
                                menuOpen = false
                                navController.navigate("contact/${Uri.encode(peerUri)}/new")
                            }
                        )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.block)) },
                        leadingIcon = { Icon(Icons.Outlined.Block, null) },
                        onClick = {
                            menuOpen = false
                            if (!BlockRule.exists(account.aor, peerUri)) BlockRule(account.aor, peerUri).add()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete)) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

@Composable
internal fun ConfirmDelete(question: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.confirmation)) },
        text = { Text(question) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onDelete() }) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Picks who to write to: a contact from the list, or a typed name, number or SIP address,
 *  resolved as upstream's "New Chat Peer" field does. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewChatSheet(ctx: Context, navController: NavController, account: Account, onDismiss: () -> Unit) {
    var peer by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val contacts = BaresipService.contacts
    val people = remember(peer, contacts, account) {
        val found = if (peer.isBlank())
            contacts.flatMap { c -> c.uris().map { Suggestion(c.name(), it.uri, it.label, null) } }
                .filter { !Utils.uriMatch(it.uri, account.aor) }
        else suggestions(peer.trim(), account, minLength = 1)
        found.filter { !account.isMobile || it.uri.startsWith("tel:") }
    }

    fun start(chatPeer: String) {
        val peerUri = if (Utils.isTelNumber(chatPeer)) "tel:$chatPeer" else chatPeer
        val uri = when {
            !Utils.isTelUri(peerUri) -> Utils.uriComplete(peerUri, account.aor)
            account.isMobile -> peerUri
            account.telProvider == "" -> {
                error = String.format(ctx.getString(R.string.no_telephony_provider), account.text())
                return
            }
            else -> Utils.telToSip(peerUri, account)
        }
        if (!Utils.checkUri(uri)) {
            error = String.format(ctx.getString(R.string.invalid_sip_or_tel_uri), uri)
            return
        }
        onDismiss()
        openChat(navController, account, uri)
    }

    fun startTyped() {
        val typed = peer.trim()
        if (typed.isEmpty()) return
        val uris = Contact.contactUrisOfNameOrNumber(typed, account)
        when {
            uris.size == 1 -> start(uris[0].uri)
            uris.size > 1 -> {}  // the list below shows the contact's addresses to choose from
            Contact.nameExists(typed, BaresipService.contacts, true) ->
                error = String.format(ctx.getString(
                    if (account.isMobile) R.string.contact_no_tel_uri else R.string.contact_no_sip_or_tel_uri), typed)
            else -> start(typed)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            Text(stringResource(R.string.m3_new_chat), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp))
            OutlinedTextField(
                value = peer,
                onValueChange = { peer = it; error = null },
                singleLine = true,
                label = { Text(stringResource(R.string.m3_chat_peer)) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                trailingIcon = {
                    IconButton(onClick = ::startTyped, enabled = peer.isNotBlank()) {
                        Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.m3_new_chat))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, autoCorrectEnabled = false,
                    imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { startTyped() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
            )
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(people, key = { i, p -> "$i:${p.uri}" }) { _, p ->
                    ListItem(
                        modifier = Modifier.clickable { start(p.uri) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { PeerAvatar(p.uri, 40.dp) },
                        headlineContent = { SuggestionName(p) },
                        supportingContent = { SuggestionAddress(p) }
                    )
                }
            }
        }
    }
}
