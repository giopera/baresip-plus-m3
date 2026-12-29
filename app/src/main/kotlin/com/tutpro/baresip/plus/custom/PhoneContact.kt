// baresip+ M3: a contact's info screen. Adding and editing stay in upstream's ContactScreen.
package com.tutpro.baresip.plus.custom

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.ViewModel

/** Takes "contact/<name>/old" from upstream's "contact/{uri_or_name}/{kind}": Navigation prefers
 *  the route with more literal segments. "new" and "edit" still open upstream's screen. */
fun NavGraphBuilder.customContactScreenRoute(navController: NavController, viewModel: ViewModel) {
    if (!PHONE_UI) return
    composable(
        route = "contact/{name}/old",
        arguments = listOf(navArgument("name") { type = NavType.StringType })
    ) { entry ->
        // Upstream's editor leaves the saved name here (meant for its contact list to scroll to).
        val saved by entry.savedStateHandle.getStateFlow("scrollToContact", "").collectAsState()
        val name = saved.trim().ifEmpty { entry.arguments?.getString("name").orEmpty() }
        ContactInfo(navController, viewModel, name)
    }
}

/** By id first, as the name may have been edited; by name when the id is new (it changes with
 *  the picture). */
private fun findContact(contacts: List<Contact>, id: Long, name: String): Contact? =
    contacts.find { it.id() == id } ?: contacts.find { it.name() == name }
        ?: Contact.baresipContact(name) ?: Contact.androidContact(name)

private fun usable(account: Account?, uri: String): Boolean = when {
    account == null -> false
    uri.startsWith("tel:") -> account.isMobile || account.telProvider != ""
    else -> !account.isMobile
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactInfo(navController: NavController, viewModel: ViewModel, name: String) {
    val ctx = LocalContext.current
    var id by rememberSaveable { mutableLongStateOf(0L) }
    val contacts = BaresipService.contacts
    val contact = remember(contacts, id, name) { findContact(contacts, id, name) }
    if (contact == null) {  // deleted, here or elsewhere
        LaunchedEffect(Unit) { navController.navigateUp() }
        return
    }
    LaunchedEffect(contact) { id = contact.id() }

    val selectedAor by viewModel.selectedAor.collectAsState()
    val account = remember(selectedAor) { Account.ofAor(selectedAor) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        if (contact is Contact.AndroidContact) reloadAndroidContacts(ctx)  // edited in the Contacts app
        onPauseOrDispose {}
    }
    val calls = remember(refresh, contact, selectedAor) {
        val mine = HashMap<String, Boolean>()
        callRows(selectedAor, perDay = true) { peerUri, _ ->
            mine.getOrPut(peerUri) { Contact.findContact(peerUri)?.id() == contact.id() }
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.m3_back))
                    }
                },
                title = {},
                actions = {
                    IconButton(onClick = { toggleFavorite(ctx, contact) }) {
                        Icon(
                            if (contact.favorite()) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            stringResource(R.string.favorite),
                            tint = if (contact.favorite()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { edit(ctx, navController, contact) }) {
                        Icon(Icons.Outlined.Edit, stringResource(R.string.edit))
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.delete))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ContactAvatar(contact, 120.dp)
            Spacer(Modifier.height(16.dp))
            Text(contact.name(), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            QuickActions(ctx, navController, viewModel, account, contact)

            if (contact.uris().isNotEmpty() || contact.email().isNotEmpty())
                Section {
                    contact.uris().forEach { AddressRow(ctx, navController, viewModel, account, it) }
                    if (contact.email().isNotEmpty())
                        InfoRow(ctx, Icons.Outlined.Email, contact.email(), stringResource(R.string.email),
                            onClick = { sendEmail(ctx, contact.email()) })
                }
            if (calls.isNotEmpty() && account != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.m3_recent_calls), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        navController.navigate(
                            "calls/${Uri.encode(account.aor)}?query=${Uri.encode(contact.name())}")
                    }) { Text(stringResource(R.string.m3_see_all)) }
                }
                Section(top = 0) {
                    calls.take(3).forEach { row ->
                        CallListItem(ctx, navController, viewModel, account, row, clock = false, named = false,
                            onChanged = { refresh++ })
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (confirmDelete)
        ConfirmDelete(String.format(stringResource(R.string.contact_delete_question), contact.name()),
            onDismiss = { confirmDelete = false }) {
            // The screen closes by itself once the contact is gone.
            deleteContact(ctx, contact)
            if (contact is Contact.AndroidContact) reloadAndroidContacts(ctx)
        }
}

@Composable
private fun Section(top: Int = 24, content: @Composable () -> Unit) {
    Spacer(Modifier.height(top.dp))
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) { Column(Modifier.padding(vertical = 8.dp)) { content() } }
}

/** Call, video, message and email. With several addresses the first three ask which one. */
@Composable
private fun QuickActions(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    account: Account?,
    contact: Contact
) {
    val uris = contact.uris().filter { usable(account, it.uri) }
    var choose by remember { mutableStateOf<((String) -> Unit)?>(null) }
    fun act(action: (String) -> Unit) { if (uris.size == 1) action(uris[0].uri) else choose = action }

    Row {
        if (account != null && uris.isNotEmpty()) {
            ActionButton(Icons.Outlined.Call, stringResource(R.string.call)) {
                act { callPeer(ctx, viewModel, account, it, BaresipService.contactAction) }
            }
            if (!account.isMobile && BaresipService.contactAction != "dial")
                ActionButton(Icons.Outlined.Videocam, stringResource(R.string.m3_video)) {
                    act { callPeer(ctx, viewModel, account, it, "video call") }
                }
            ActionButton(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.m3_message)) {
                act { message(ctx, navController, account, it) }
            }
        }
        if (contact.email().isNotEmpty())
            ActionButton(Icons.Outlined.Email, stringResource(R.string.email)) { sendEmail(ctx, contact.email()) }
    }

    choose?.let { action ->
        AlertDialog(
            onDismissRequest = { choose = null },
            title = { Text(stringResource(R.string.choose_destination_uri)) },
            text = {
                Column {
                    uris.forEach { u ->
                        TextButton(onClick = { choose = null; action(u.uri) }, modifier = Modifier.fillMaxWidth()) {
                            Text(listOf(u.label, u.uri.substringAfter(":")).filter { it.isNotEmpty() }
                                .joinToString(" · "), modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choose = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
internal fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    // As wide for every button, so that four fit and a long label can take two lines.
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(80.dp)) {
        FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(56.dp)) { Icon(icon, label) }
        Spacer(Modifier.height(6.dp))
        // The button itself carries the name for screen readers.
        FittingLabel(label, Modifier.clearAndSetSemantics {}, MaterialTheme.typography.labelMedium)
    }
}

/** Tap calls the address, its button sends a message, a long press copies it. An address the
 *  selected account can't reach is only shown. */
@Composable
private fun AddressRow(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    account: Account?,
    address: Contact.ContactUri
) {
    val uri = address.uri
    val reachable = usable(account, uri)
    InfoRow(
        ctx,
        icon = Icons.Outlined.Call,
        text = Utils.uriUnescape(uri.substringAfter(":")),
        label = address.label.ifEmpty {
            stringResource(if (uri.startsWith("tel:")) R.string.tel_uri else R.string.sip_uri)
        },
        onClick = if (!reachable) null else {
            { callPeer(ctx, viewModel, account!!, uri, BaresipService.contactAction) }
        },
        trailing = if (!reachable) null else {
            {
                IconButton(onClick = { message(ctx, navController, account!!, uri) }) {
                    Icon(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.send_message),
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InfoRow(
    ctx: Context,
    icon: ImageVector,
    text: String,
    label: String,
    onClick: (() -> Unit)?,
    trailing: (@Composable () -> Unit)? = null
) {
    Box {
        ListItem(
            modifier = Modifier.combinedClickable(
                onClick = { onClick?.invoke() },
                onLongClickLabel = stringResource(android.R.string.copy),
                onLongClick = {
                    ctx.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("", text))
                }
            ),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                Icon(icon, null, tint = if (onClick != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            },
            headlineContent = { Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(label) },
            trailingContent = trailing
        )
    }
}

private fun message(ctx: Context, navController: NavController, account: Account, uri: String) {
    if (mobileReady(ctx, account)) chatUri(account, uri)?.let { openChat(navController, account, it) }
}

private fun edit(ctx: Context, navController: NavController, contact: Contact) {
    if (contact is Contact.BaresipContact) {
        navController.navigate("contact/${Uri.encode(contact.name())}/edit")
        return
    }
    // As upstream: Android contacts are edited in the Contacts app.
    val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id())
    try {
        ctx.startActivity(Intent(Intent.ACTION_EDIT)
            .setDataAndType(uri, ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            .putExtra("finishActivityOnSaveCompleted", true))
    } catch (e: Exception) {
        Log.e(TAG, "Failed to edit Android contact: ${e.message}")
    }
}

private fun toggleFavorite(ctx: Context, contact: Contact) {
    when (contact) {
        is Contact.BaresipContact -> {
            val changed = contact.copy() as Contact.BaresipContact
            changed.favorite = !contact.favorite
            Contact.updateBaresipContact(contact.id, changed)
        }
        is Contact.AndroidContact -> {
            val values = ContentValues()
            values.put(ContactsContract.Contacts.STARRED, if (contact.favorite) 0 else 1)
            try {
                ctx.contentResolver.update(
                    ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id), values, null, null)
                reloadAndroidContacts(ctx)
            } catch (e: Exception) {
                Log.e(TAG, "Update of Android favorite failed: ${e.message}")
            }
        }
    }
}

private fun reloadAndroidContacts(ctx: Context) {
    Contact.loadAndroidContacts(ctx)
    Contact.contactsUpdate()
}
