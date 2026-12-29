// baresip+ M3: the Contacts tab of the home screen and its search bar.
package com.tutpro.baresip.plus.custom

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.util.Log
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.CustomElements
import com.tutpro.baresip.plus.MainActivity
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.checkLockedAndToast
import com.tutpro.baresip.plus.handleIntent
import java.io.File
import java.text.Collator
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/** The Contacts tab's top bar: a search field in the account pill's place and shape. */
@Composable
internal fun ContactsSearchBar(ctx: Context, navController: NavController, query: String, onQueryChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Row(
        modifier = Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.weight(1f).height(56.dp)
        ) {
            Row(modifier = Modifier.padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    val hint = stringResource(R.string.m3_search_contacts)
                    if (query.isEmpty())
                        Text(hint, style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint }
                    )
                }
                if (query.isNotEmpty())
                    IconButton(onClick = { onQueryChange(""); focus.clearFocus() }) {
                        Icon(Icons.Outlined.Clear, stringResource(R.string.cancel))
                    }
                ContactsMenu(ctx, navController)
            }
        }
    }
}

private class ContactRow(val contact: Contact, val name: AnnotatedString, val detail: AnnotatedString?)

private fun header(c: Contact): String {
    if (c.favorite()) return "★"
    val first = Utils.unaccent(c.name().trim()).take(1).uppercase()
    return if (first.firstOrNull()?.isLetter() == true) first else "#"
}

/** Favourites first, then by letter whatever its case or accent; upstream lists "anna" and
 *  "Élodie" after "Zoe". Each heading must come up only once, as it is also a list key. */
private fun sorted(contacts: List<Contact>): List<Contact> {
    val collator = Collator.getInstance()
    return contacts.map { header(it) to it }.sortedWith(
        compareBy<Pair<String, Contact>>({ it.first != "★" }, { it.first == "#" })
            .thenComparing({ it.first }, collator).thenBy { it.first }
            .thenComparing({ it.second.name() }, collator)
    ).map { it.second }
}

/** Filtered as upstream's search does: by name, or by phone number for digits. */
private fun contactRows(query: String, contacts: List<Contact>): List<ContactRow> {
    fun firstAddress(c: Contact) = c.uris().firstOrNull()?.let {
        AnnotatedString(listOf(it.label, it.uri.substringAfter(":")).filter { s -> s.isNotEmpty() }.joinToString(" · "))
    }
    if (query.isBlank())
        return contacts.map { c -> ContactRow(c, AnnotatedString(c.name()), firstAddress(c)) }
    val normalized = Utils.unaccent(query)
    val numeric = query.filter { it.isDigit() || it == '+' }
    return contacts.mapNotNull { c ->
        val nameMatch = Utils.unaccent(c.name()).contains(normalized, ignoreCase = true)
        val uriMatch = if (numeric.isEmpty()) null
            else c.uris().find { it.uri.startsWith("tel:") && it.uri.substring(4).contains(numeric) }
        if (!nameMatch && uriMatch == null) return@mapNotNull null
        val name = if (nameMatch) Utils.buildAnnotatedStringWithHighlight(c.name(), query) else AnnotatedString(c.name())
        val detail = uriMatch?.let {
            val tel = Utils.buildAnnotatedStringWithHighlight(it.uri.substring(4), numeric)
            if (it.label.isEmpty()) tel else AnnotatedString("${it.label} · ") + tel
        } ?: firstAddress(c)
        ContactRow(c, name, detail)
    }
}

@Composable
internal fun ContactAvatar(contact: Contact, size: Dp) {
    when (contact) {
        is Contact.BaresipContact -> {
            val image = contact.avatarImage
            if (image != null) CustomElements.ImageAvatar(image, size)
            else CustomElements.TextAvatar(contact.name(), contact.color, size)
        }
        is Contact.AndroidContact -> {
            val thumb = contact.thumbnailUri
            if (thumb != null)
                AsyncImage(model = thumb, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape))
            else CustomElements.TextAvatar(contact.name(), contact.color, size)
        }
    }
}

/** Calls the contact from the selected account; with several addresses, asks which one
 *  (the picker PhoneHome draws, as upstream's main screen does). */
private fun callContact(ctx: Context, viewModel: ViewModel, contact: Contact) {
    if (checkLockedAndToast(ctx)) return
    val ua = UserAgent.ofAor(viewModel.selectedAor.value) ?: return
    val uris = contact.uris()
    fun call(uri: String) {
        val intent = Intent(ctx, MainActivity::class.java)
        intent.putExtra("uap", ua.uap)
        intent.putExtra("peer", uri)
        handleIntent(ctx, viewModel, intent, BaresipService.contactAction)
    }
    when {
        uris.isEmpty() -> return
        uris.size == 1 -> call(uris[0].uri)
        else -> {
            CustomElements.selectItems.value = uris.map { u ->
                listOf(u.label, u.uri.substringAfter(":")).filter { it.isNotEmpty() }.joinToString(" · ")
            }
            CustomElements.selectItemAction.value = { index ->
                CustomElements.showSelectItemDialog.value = false
                call(uris[index].uri)
            }
            CustomElements.showSelectItemDialog.value = true
        }
    }
}

/** Upstream's long-press delete, with the same confirmation. */
internal fun deleteContact(ctx: Context, contact: Contact) {
    when (contact) {
        is Contact.BaresipContact -> {
            val avatar = File(BaresipService.filesPath, "${contact.id}.png")
            if (avatar.exists())
                try { avatar.delete() } catch (e: Exception) { Log.e(TAG, "Could not delete ${avatar.name}: $e") }
            Contact.removeBaresipContact(contact)
        }
        is Contact.AndroidContact ->
            ctx.contentResolver.delete(
                ContactsContract.RawContacts.CONTENT_URI,
                ContactsContract.Contacts.DISPLAY_NAME + "='" + contact.name() + "'",
                null
            )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ContactsTab(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    query: String,
    contentPadding: PaddingValues = PaddingValues()
) {
    val contacts = BaresipService.contacts
    val rows = remember(contacts, query) { contactRows(query, sorted(contacts)) }
    val listState = rememberLazyListState()
    var toDelete by remember { mutableStateOf<Contact?>(null) }
    LaunchedEffect(query) { if (rows.isNotEmpty()) listState.scrollToItem(0) }

    if (rows.isEmpty()) {
        if (query.isBlank())
            EmptyState(
                icon = Icons.Outlined.PersonAddAlt,
                title = stringResource(R.string.m3_no_contacts),
                hint = stringResource(R.string.m3_no_contacts_hint),
                action = stringResource(R.string.add_contact),
                onAction = { if (!checkLockedAndToast(ctx)) navController.navigate("contact//new") }
            )
        else
            EmptyState(
                icon = Icons.Outlined.PersonSearch,
                title = stringResource(R.string.m3_no_matches),
                hint = ""
            )
        return
    }

    LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxWidth()) {
        // A star heads the favourites, then initial letters.
        var lastHeader: String? = null
        rows.forEach { row ->
            val header = header(row.contact)
            if (header != lastHeader) {
                lastHeader = header
                stickyHeader(key = "header:$header") {
                    Box(
                        // Opaque: the rows scroll under it.
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                            .padding(start = 24.dp, top = 8.dp, bottom = 4.dp).semantics { heading() },
                    ) {
                        if (header == "★")
                            Icon(Icons.Filled.Star, stringResource(R.string.favorite), tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp))
                        else
                            Text(header, style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item(key = "${row.contact.id()}:${row.contact.name()}") {
                ListItem(
                    modifier = Modifier.combinedClickable(
                        onClick = {
                            if (!checkLockedAndToast(ctx)) navController.navigate("contact/${android.net.Uri.encode(row.contact.name())}/old")
                        },
                        onLongClick = { if (!checkLockedAndToast(ctx)) toDelete = row.contact }
                    ),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { ContactAvatar(row.contact, 40.dp) },
                    headlineContent = { Text(row.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = row.detail?.let {
                        { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    },
                    trailingContent = if (row.contact.uris().isNotEmpty() && viewModel.selectedAor.value != "") {
                        {
                            IconButton(onClick = { callContact(ctx, viewModel, row.contact) }) {
                                Icon(Icons.Outlined.Call, stringResource(R.string.call),
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else null
                )
            }
        }
        item { Spacer(Modifier.height(88.dp)) }  // room above the add button
    }

    toDelete?.let { contact ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.confirmation)) },
            text = { Text(String.format(stringResource(R.string.contact_delete_question), contact.name())) },
            confirmButton = {
                TextButton(onClick = { toDelete = null; deleteContact(ctx, contact) }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
