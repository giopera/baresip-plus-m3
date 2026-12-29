// baresip+ M3: blocked calls and messages, and the blocking settings of an account, under
// upstream's "blocked/{request}/{aor}" and "blocking/{aor}" routes.
package com.tutpro.baresip.plus.custom

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.BlockRule
import com.tutpro.baresip.plus.Blocked
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.blockedScreenRoute
import com.tutpro.baresip.plus.blockingScreenRoute

fun NavGraphBuilder.customBlockedScreenRoute(navController: NavController) {
    if (!PHONE_UI) return blockedScreenRoute(navController)
    composable(
        route = "blocked/{request}/{aor}",
        arguments = listOf(
            navArgument("aor") { type = NavType.StringType },
            navArgument("request") { type = NavType.StringType }
        )
    ) { entry ->
        val account = Account.ofAor(entry.arguments?.getString("aor")!!)
        if (account == null) LaunchedEffect(Unit) { navController.navigateUp() }
        else BlockedScreen(navController, account, entry.arguments?.getString("request")!!)
    }
}

fun NavGraphBuilder.customBlockingScreenRoute(navController: NavController) {
    if (!PHONE_UI) return blockingScreenRoute(navController)
    composable(
        route = "blocking/{aor}",
        arguments = listOf(navArgument("aor") { type = NavType.StringType })
    ) { entry ->
        val account = Account.ofAor(entry.arguments?.getString("aor")!!)
        if (account == null) LaunchedEffect(Unit) { navController.navigateUp() }
        else BlockingScreen(navController, account)
    }
}

private fun blockedOf(aor: String, request: String): List<Blocked> =
    synchronized(BaresipService.blocked) {
        BaresipService.blocked.filter { it.aor == aor && it.request == request }.asReversed()
    }

/** Deletes the blocked calls or the blocked messages, of everyone or of [peerUri]. Upstream's
 *  `clear()` and `remove()` always delete both kinds. */
private fun deleteBlocked(aor: String, request: String, peerUri: String? = null) {
    synchronized(BaresipService.blocked) {
        BaresipService.blocked.removeAll {
            it.aor == aor && it.request == request && (peerUri == null || it.peerUri == peerUri)
        }
    }
    Blocked.save()
}

private fun ruleFor(aor: String, peerUri: String): BlockRule? =
    BaresipService.blockRules.find {
        (it.aor == aor || it.aor == "") && it.pattern.equals(peerUri, ignoreCase = true)
    }

@Composable
private fun BlockedScreen(navController: NavController, account: Account, request: String) {
    val ctx = LocalContext.current
    val calls = request == "invite"
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(account.aor) { refresh++; onPauseOrDispose {} }
    val blocked = remember(refresh, account.aor, request) { blockedOf(account.aor, request) }
    val history = stringResource(if (calls) R.string.blocked_calls_history else R.string.blocked_messages_history)
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    val deleteAll = String.format(stringResource(R.string.blocked_history_delete_alert), history, account.text())
    val title = stringResource(if (calls) R.string.blocked_calls else R.string.blocked_messages)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            BackBar(navController, title, account.text()) {
                if (blocked.isNotEmpty())
                    IconButton(onClick = { confirm = deleteAll to { deleteBlocked(account.aor, request) } }) {
                        Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.delete))
                    }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (blocked.isEmpty())
                EmptyState(Icons.Outlined.Block, stringResource(R.string.m3_nothing_blocked), "")
            else
                LazyColumn(modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(blocked) { entry ->
                        BlockedItem(ctx, navController, account, entry, history,
                            onDelete = { question, action -> confirm = question to action },
                            onChanged = { refresh++ })
                    }
                }
        }
    }

    confirm?.let { (question, action) ->
        ConfirmDelete(question, onDismiss = { confirm = null }) { action(); refresh++ }
    }
}

/** Tap for what can be done: add the contact, unblock, delete. */
@Composable
private fun BlockedItem(
    ctx: Context,
    navController: NavController,
    account: Account,
    entry: Blocked,
    history: String,
    onDelete: (String, () -> Unit) -> Unit,
    onChanged: () -> Unit
) {
    val peerUri = entry.peerUri
    val name = remember(peerUri, BaresipService.contacts) { peerName(ctx, peerUri, account) }
    val address = remember(peerUri, name) { peerAddress(ctx, peerUri, account, name) }
    val known = !peerUri.contains("anonymous") && peerUri != stringResource(R.string.unknown)
    val question = String.format(stringResource(R.string.blocked_peer_delete_alert), name, history)
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        ListItem(
            modifier = Modifier.clickable { menuOpen = true },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { PeerAvatar(peerUri, 44.dp) },
            headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = if (address.isEmpty()) null else {
                { Text(address, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            trailingContent = {
                Text(DateUtils.getRelativeTimeSpanString(entry.timeStamp, System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString())
            }
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, shape = MaterialTheme.shapes.large) {
            if (known && Contact.findContact(peerUri) == null)
                MenuItem(Icons.Outlined.PersonAddAlt, stringResource(R.string.add_contact)) {
                    menuOpen = false
                    navController.navigate("contact/${Uri.encode(Utils.sipToTel(peerUri))}/new")
                }
            val rule = if (menuOpen) ruleFor(account.aor, peerUri) else null
            if (rule != null)
                MenuItem(Icons.Outlined.LockOpen, stringResource(R.string.unblock)) {
                    menuOpen = false
                    BaresipService.blockRules.remove(rule)
                    BlockRule.save()
                    onChanged()
                }
            MenuItem(Icons.Outlined.Delete, stringResource(R.string.delete)) {
                menuOpen = false
                onDelete(question) { deleteBlocked(account.aor, entry.request, peerUri) }
            }
        }
    }
}

@Composable
private fun BlockingScreen(navController: NavController, account: Account) {
    val ctx = LocalContext.current
    fun current() = BaresipService.blockRules.filter { it.aor == account.aor || it.aor == "" }
    var rules by remember { mutableStateOf(current()) }
    var unknown by remember { mutableStateOf(account.blockUnknown) }
    var hidden by remember { mutableStateOf(account.blockHidden) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var delete by remember { mutableStateOf<BlockRule?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { BackBar(navController, stringResource(R.string.blocking), account.text()) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Filled.Add, stringResource(R.string.new_blocking_rule)) },
                text = { Text(stringResource(R.string.new_blocking_rule)) }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)) {
                item {
                    SwitchItem(stringResource(R.string.block_unknown), stringResource(R.string.block_unknown_help), unknown) {
                        unknown = it
                        account.blockUnknown = it
                        Account.saveAccounts()
                    }
                    SwitchItem(stringResource(R.string.block_hidden), stringResource(R.string.block_hidden_help), hidden) {
                        hidden = it
                        account.blockHidden = it
                        Account.saveAccounts()
                    }
                    Text(
                        stringResource(R.string.blocking_rules),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
                            .semantics { heading() }
                    )
                    if (rules.isEmpty())
                        Text(stringResource(R.string.m3_no_rules), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                items(rules) { rule ->
                    val text = Utils.friendlyUri(ctx, rule.pattern, account)
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Outlined.Block, null) },
                        headlineContent = { Text(text) },
                        trailingContent = {
                            IconButton(onClick = { delete = rule }) {
                                Icon(Icons.Outlined.Delete, stringResource(R.string.delete) + ": " + text)
                            }
                        }
                    )
                }
            }
        }
    }

    if (adding)
        NewRuleDialog(onDismiss = { adding = false }) { pattern ->
            if (!BlockRule.exists(account.aor, pattern)) BlockRule(account.aor, pattern).add()
            rules = current()
        }
    delete?.let { rule ->
        ConfirmDelete(
            String.format(stringResource(R.string.blocking_delete_alert), Utils.friendlyUri(ctx, rule.pattern, account)),
            onDismiss = { delete = null }
        ) {
            BaresipService.blockRules.remove(rule)
            BlockRule.save()
            rules = current()
        }
    }
}

/** A setting with its explanation; the whole row switches it. */
@Composable
private fun SwitchItem(title: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    ListItem(
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title) },
        supportingContent = { Text(help) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) }
    )

@Composable
private fun NewRuleDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var pattern by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_blocking_rule)) },
        text = {
            Column {
                Text(stringResource(R.string.blocking_rule_help))
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text(stringResource(R.string.new_blocking_rule)) },
                    singleLine = true,
                    modifier = Modifier.padding(top = 16.dp).fillMaxWidth().focusRequester(focus)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = pattern.isNotBlank(), onClick = { onDismiss(); onAdd(pattern.trim()) }) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}
