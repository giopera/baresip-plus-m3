// baresip+ M3: the call history behind Recents' "See all", under upstream's "calls/{aor}" route,
// and the call rows it shares with Recents and the contact screen.
package com.tutpro.baresip.plus.custom

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.tutpro.baresip.plus.BaresipService.Companion.circleGreen
import com.tutpro.baresip.plus.BaresipService.Companion.colorblind
import com.tutpro.baresip.plus.BlockRule
import com.tutpro.baresip.plus.Blocked
import com.tutpro.baresip.plus.CALL_DOWN_BLUE
import com.tutpro.baresip.plus.CALL_DOWN_GREEN
import com.tutpro.baresip.plus.CALL_DOWN_RED
import com.tutpro.baresip.plus.CALL_MISSED_IN
import com.tutpro.baresip.plus.CALL_MISSED_OUT
import com.tutpro.baresip.plus.CALL_UP_GREEN
import com.tutpro.baresip.plus.CALL_UP_RED
import com.tutpro.baresip.plus.CallHistory
import com.tutpro.baresip.plus.CallRow
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.MainActivity
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.callTint
import com.tutpro.baresip.plus.callUp
import com.tutpro.baresip.plus.callsScreenRoute
import com.tutpro.baresip.plus.checkLockedAndToast
import com.tutpro.baresip.plus.handleIntent

/** Upstream's route plus an optional search text (the contact screen's "See all" fills it in). */
fun NavGraphBuilder.customCallsScreenRoute(navController: NavController, viewModel: ViewModel) {
    if (!PHONE_UI) {
        callsScreenRoute(navController, viewModel)
        return
    }
    composable(
        route = "calls/{aor}?query={query}",
        arguments = listOf(
            navArgument("aor") { type = NavType.StringType },
            navArgument("query") { type = NavType.StringType; defaultValue = "" }
        )
    ) { entry ->
        val aor = entry.arguments?.getString("aor")!!
        val account = Account.ofAor(aor)
        if (account == null)
            LaunchedEffect(Unit) { navController.navigateUp() }
        else
            HistoryScreen(navController, viewModel, account, entry.arguments?.getString("query").orEmpty())
    }
}

private enum class CallFilter(val label: Int, val accepts: (CallRow.Details) -> Boolean) {
    ALL(R.string.m3_all, { true }),
    MISSED(R.string.m3_missed, { it.direction == CALL_MISSED_IN }),
    INCOMING(R.string.m3_incoming, { !callUp(it.direction) }),
    OUTGOING(R.string.m3_outgoing, { callUp(it.direction) }),
    RECORDED(R.string.m3_recorded, { it.recorded() })
}

private fun CallRow.Details.recorded() = !recording.firstOrNull().isNullOrEmpty()

/** Call history of one account, newest first, consecutive calls with the same peer merged as
 *  upstream's CallsScreen does. [perDay] starts a new row on another day. */
internal fun callRows(
    aor: String,
    perDay: Boolean = false,
    accepts: (peerUri: String, CallRow.Details) -> Boolean = { _, _ -> true }
): List<CallRow> {
    val res = mutableListOf<CallRow>()
    val history = synchronized(BaresipService.callHistory) { ArrayList(BaresipService.callHistory) }
    for (h in history.asReversed()) {
        if (h.aor != aor) continue
        val direction = if (h.direction == "in") {
            if (h.startTime != null) { if (h.startTime != h.stopTime) CALL_DOWN_GREEN else CALL_DOWN_BLUE }
            else if (h.rejected) CALL_DOWN_RED else CALL_MISSED_IN
        }
        else {
            if (h.startTime != null) CALL_UP_GREEN
            else if (h.rejected) CALL_UP_RED else CALL_MISSED_OUT
        }
        val call = CallRow.Details(direction, h.startTime, h.stopTime, h.recording.toList())
        if (!accepts(h.peerUri, call)) continue
        val last = res.lastOrNull()
        if (last != null && last.peerUri == h.peerUri &&
                (!perDay || day(last.stopTime.timeInMillis) == day(h.stopTime.timeInMillis)))
            last.details.add(call)
        else
            res.add(CallRow(h.aor, h.peerUri, direction, h.startTime, h.stopTime, h.recording.toList()))
    }
    return res
}

/** List keys for call rows: calls that ended in the same millisecond are told apart by a counter. */
internal fun callRowKeys(rows: List<CallRow>): Map<CallRow, String> {
    val seen = HashMap<String, Int>()
    val keys = java.util.IdentityHashMap<CallRow, String>()
    for (row in rows) {
        val key = "${row.peerUri}:${row.stopTime.timeInMillis}"
        keys[row] = "$key:${seen.merge(key, 1, Int::plus)}"
    }
    return keys
}

/** False, after telling why, when a SIM account can't call or send right now. */
internal fun mobileReady(ctx: Context, account: Account): Boolean {
    val ua = UserAgent.ofAor(account.aor) ?: return false
    if (!account.isMobile || ua.status == circleGreen.getValue(colorblind)) return true
    Toast.makeText(ctx, Utils.mobileStatusMessage(ctx, ua.status), Toast.LENGTH_LONG).show()
    return false
}

/** Upstream's [action] ("call", "video call", ...) to the peer; the app then goes to the call. */
internal fun callPeer(ctx: Context, viewModel: ViewModel, account: Account, peerUri: String, action: String = "call") {
    val ua = UserAgent.ofAor(account.aor) ?: return
    if (!mobileReady(ctx, account)) return
    shownDial = ""
    val intent = Intent(ctx, MainActivity::class.java).putExtra("uap", ua.uap).putExtra("peer", peerUri)
    handleIntent(ctx, viewModel, intent, action)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScreen(navController: NavController, viewModel: ViewModel, account: Account, initialQuery: String) {
    val ctx = LocalContext.current
    var filter by rememberSaveable { mutableStateOf(CallFilter.ALL) }
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var searching by rememberSaveable { mutableStateOf(initialQuery.isNotEmpty()) }
    // The history isn't Compose state: read it again on return and after a change made here.
    var refresh by remember { mutableIntStateOf(0) }
    var historyOn by remember { mutableStateOf(account.callHistory) }
    var confirmDelete by remember { mutableStateOf(false) }

    LifecycleResumeEffect(account.aor) {
        refresh++
        clearMissed(ctx, account)
        onPauseOrDispose {}
    }

    val all = remember(refresh, account.aor) { callRows(account.aor, perDay = true) }
    val hasRecordings = remember(all) { all.any { row -> row.details.any { it.recorded() } } }
    val rows = remember(all, filter, query, BaresipService.contacts) {
        if (filter == CallFilter.ALL && query.isBlank()) all
        else {
            val text = query.trim()
            val matches = HashMap<String, Boolean>()
            callRows(account.aor, perDay = true) { peerUri, call ->
                filter.accepts(call) && (text.isEmpty() || matches.getOrPut(peerUri) {
                    peerName(ctx, peerUri, account).contains(text, ignoreCase = true) ||
                        Utils.uriUnescape(peerUri.substringAfter(":")).contains(text, ignoreCase = true)
                })
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.m3_back))
                    }
                },
                title = {
                    if (searching)
                        SearchField(query, focus = initialQuery.isEmpty(), onQuery = { query = it })
                    else
                        Column {
                            Text(stringResource(R.string.call_history), style = MaterialTheme.typography.titleLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(account.text(), style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                },
                actions = {
                    IconButton(onClick = { searching = !searching; query = "" }) {
                        if (searching) Icon(Icons.Outlined.Clear, stringResource(R.string.cancel))
                        else Icon(Icons.Outlined.Search, stringResource(R.string.m3_search_calls))
                    }
                    HistoryMenu(
                        historyOn,
                        canDelete = all.isNotEmpty(),
                        onToggle = {
                            account.callHistory = !account.callHistory
                            Account.saveAccounts()
                            historyOn = account.callHistory
                        },
                        onBlocked = { navController.navigate("blocked/invite/${account.aor}") },
                        onDelete = { confirmDelete = true }
                    )
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallFilter.entries.forEach {
                    if (it != CallFilter.RECORDED || hasRecordings || filter == it)
                        FilterChip(selected = filter == it, onClick = { filter = it },
                            label = { Text(stringResource(it.label)) })
                }
            }
            if (!historyOn)
                Text(stringResource(R.string.m3_history_off), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (rows.isEmpty())
                EmptyState(
                    icon = Icons.Outlined.History,
                    title = stringResource(if (all.isEmpty()) R.string.m3_no_recent_calls else R.string.m3_no_matching_calls),
                    hint = if (all.isEmpty()) stringResource(R.string.m3_no_recent_calls_hint) else ""
                )
            else
                HistoryList(ctx, navController, viewModel, account, rows, onChanged = { refresh++ })
        }
    }

    if (confirmDelete)
        ConfirmDelete(String.format(stringResource(R.string.delete_history_alert), account.text()),
            onDismiss = { confirmDelete = false }) {
            // Upstream clears the blocked calls together with the history.
            CallHistory.clear(account.aor)
            Blocked.clear(account.aor)
            refresh++
        }
}

private fun clearMissed(ctx: Context, account: Account) {
    if (account.isMobile) Utils.cancelMissedCallsNotification(ctx)
    val ua = UserAgent.ofAor(account.aor) ?: return
    try {
        ctx.startService(Intent(ctx, BaresipService::class.java).setAction("Clear Missed").putExtra("uap", ua.uap))
    } catch (e: Exception) {
        Log.e(TAG, "Failed to start service to clear missed: $e")
    }
}

@Composable
private fun SearchField(query: String, focus: Boolean, onQuery: (String) -> Unit) {
    val requester = remember { FocusRequester() }
    TextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.m3_search_calls)) },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(requester)
    )
    LaunchedEffect(Unit) { if (focus && query.isEmpty()) requester.requestFocus() }
}

@Composable
private fun HistoryMenu(
    historyOn: Boolean,
    canDelete: Boolean,
    onToggle: () -> Unit,
    onBlocked: () -> Unit,
    onDelete: () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.m3_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.m3_keep_history)) },
                leadingIcon = { Icon(Icons.Outlined.History, null) },
                trailingIcon = { Checkbox(checked = historyOn, onCheckedChange = null) },
                onClick = { open = false; onToggle() }
            )
            MenuItem(Icons.Outlined.Block, stringResource(R.string.blocked_calls)) { open = false; onBlocked() }
            MenuItem(Icons.Outlined.DeleteSweep, stringResource(R.string.m3_delete_history), enabled = canDelete) {
                open = false
                onDelete()
            }
        }
    }
}

@Composable
private fun HistoryList(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    account: Account,
    rows: List<CallRow>,
    onChanged: () -> Unit
) {
    val days = remember(rows) { rows.groupBy { day(it.stopTime.timeInMillis) }.toList() }
    val keys = remember(rows) { callRowKeys(rows) }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        days.forEach { (date, ofDay) ->
            item(key = "day:$date") {
                Text(
                    dayLabel(ctx, ofDay.first().stopTime.timeInMillis),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp)
                )
            }
            items(ofDay, key = { keys[it]!! }) { row ->
                CallListItem(ctx, navController, viewModel, account, row, clock = true, onChanged = onChanged)
            }
        }
    }
}

/** One row of calls with a peer: tap for upstream's call details, long press for the menu.
 *  [clock] shows the time of day and duration (under a day header) instead of "5 min. ago".
 *  [named] false leaves the peer out, on the contact's own screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CallListItem(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    account: Account,
    row: CallRow,
    clock: Boolean,
    named: Boolean = true,
    onChanged: () -> Unit
) {
    val peerUri = row.peerUri
    val contacts = BaresipService.contacts
    val name = remember(peerUri, contacts, account) { peerName(ctx, peerUri, account) }
    val known = !peerUri.contains("anonymous") && peerUri != stringResource(R.string.unknown)
    val missed = row.direction == CALL_MISSED_IN
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Box {
        ListItem(
            modifier = Modifier.combinedClickable(
                onClick = {
                    if (checkLockedAndToast(ctx)) return@combinedClickable
                    viewModel.selectCallRow(row)
                    navController.navigate("call_details")
                },
                onLongClick = { if (!checkLockedAndToast(ctx)) menuOpen = true }
            ),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = if (named) { { PeerAvatar(peerUri, 44.dp) } } else null,
            headlineContent = {
                Text(
                    if (named) name else callKind(row.direction),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (missed) FontWeight.SemiBold else null,
                    color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            },
            supportingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            missed -> Icons.AutoMirrored.Filled.CallMissed
                            callUp(row.direction) -> Icons.AutoMirrored.Filled.CallMade
                            else -> Icons.AutoMirrored.Filled.CallReceived
                        },
                        contentDescription = callKind(row.direction),
                        // Upstream's yellow for missed calls is hard to see on a light background.
                        tint = if (missed) MaterialTheme.colorScheme.error else colorResource(callTint(row.direction)),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(callTime(ctx, row, clock), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    if (row.details.any { it.recorded() })
                        Icon(Icons.Filled.Mic, stringResource(R.string.m3_recorded),
                            tint = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                }
            },
            trailingContent = if (!known || !named) null else {
                {
                    IconButton(onClick = {
                        if (!checkLockedAndToast(ctx)) callPeer(ctx, viewModel, account, peerUri)
                    }) {
                        Icon(Icons.Outlined.Call, stringResource(R.string.m3_call_back),
                            tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        )
        Box(Modifier.align(Alignment.BottomCenter)) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false },
                shape = MaterialTheme.shapes.large) {
                if (known && named) {
                    val contact = Contact.findContact(peerUri)
                    if (contact != null)
                        MenuItem(Icons.Outlined.PersonOutline, contact.name()) {
                            menuOpen = false
                            navController.navigate("contact/${Uri.encode(contact.name())}/old")
                        }
                    else
                        MenuItem(Icons.Outlined.PersonAddAlt, stringResource(R.string.add_contact)) {
                            menuOpen = false
                            navController.navigate("contact/${Uri.encode(Utils.sipToTel(peerUri))}/new")
                        }
                    chatUri(account, peerUri)?.let { uri ->
                        MenuItem(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.send_message)) {
                            menuOpen = false
                            openChat(navController, account, uri)
                        }
                    }
                    MenuItem(Icons.Outlined.Block, stringResource(R.string.block)) {
                        menuOpen = false
                        if (!BlockRule.exists(account.aor, peerUri)) BlockRule(account.aor, peerUri).add()
                        Toast.makeText(ctx, R.string.blocked, Toast.LENGTH_SHORT).show()
                    }
                }
                MenuItem(Icons.Outlined.Delete, stringResource(R.string.delete)) {
                    menuOpen = false
                    confirmDelete = true
                }
            }
        }
    }

    if (confirmDelete)
        ConfirmDelete(
            String.format(stringResource(R.string.calls_delete_question), name,
                stringResource(if (row.details.size > 1) R.string.calls_calls else R.string.calls_call)),
            onDismiss = { confirmDelete = false }
        ) {
            row.details.toList().forEach { CallHistory.remove(it.startTime, it.stopTime) }
            onChanged()
        }
}

@Composable
private fun callKind(direction: Int): String = stringResource(when {
    direction == CALL_MISSED_IN -> R.string.m3_missed
    callUp(direction) -> R.string.m3_outgoing
    else -> R.string.m3_incoming
})

@Composable
private fun callTime(ctx: Context, row: CallRow, clock: Boolean): String {
    val count = if (row.details.size > 1) "(${row.details.size}) " else ""
    val time = row.stopTime.timeInMillis
    val now = System.currentTimeMillis()
    if (clock) {
        val seconds = row.startTime?.let { (time - it.timeInMillis) / 1000 } ?: 0
        val duration = if (seconds > 0) " · ${DateUtils.formatElapsedTime(seconds)}" else ""
        return count + DateUtils.formatDateTime(ctx, time, DateUtils.FORMAT_SHOW_TIME) + duration
    }
    return count + if (now - time < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.m3_just_now)
        else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
}
