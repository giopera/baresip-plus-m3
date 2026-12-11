package com.tutpro.baresip.plus.custom

// baresip+ M3: phone-style main screen. Upstream's MainScreen keeps the lifecycle handling,
// permission requests, service-event dialogs and the video layout; this replaces only what
// DefaultLayout drew (top bar, call cards, docked toolbar). Call logic is upstream's own
// (callClick, answer, showCall, ... in MainScreen.kt), so behaviour stays the same.

import android.content.Context
import android.content.Intent
import android.os.Build.VERSION
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import com.tutpro.baresip.plus.NavigationCommand
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.Api
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.BaresipService.Companion.uas
import com.tutpro.baresip.plus.BaresipService.Companion.uasStatus
import com.tutpro.baresip.plus.CALL_DOWN_BLUE
import com.tutpro.baresip.plus.CALL_DOWN_GREEN
import com.tutpro.baresip.plus.CALL_DOWN_RED
import com.tutpro.baresip.plus.CALL_MISSED_IN
import com.tutpro.baresip.plus.CALL_MISSED_OUT
import com.tutpro.baresip.plus.CALL_UP_GREEN
import com.tutpro.baresip.plus.CALL_UP_RED
import com.tutpro.baresip.plus.Call
import com.tutpro.baresip.plus.CallRow
import com.tutpro.baresip.plus.CustomElements
import com.tutpro.baresip.plus.MainActivity
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.callTint
import com.tutpro.baresip.plus.callUp
import com.tutpro.baresip.plus.checkLockedAndToast
import com.tutpro.baresip.plus.handleIntent
import com.tutpro.baresip.plus.showCall
import com.tutpro.baresip.plus.spinToAor

@Composable
fun PhoneHome(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onLogcatClick: () -> Unit,
    onRestartClick: () -> Unit,
    onQuitClick: () -> Unit
) {
    val calls by viewModel.calls.collectAsState()
    val selectedAor by viewModel.selectedAor.collectAsState()
    val accountUpdate by viewModel.accountUpdate.collectAsState()
    val uasValue by uas

    // Same as upstream's AccountSpinner: keep a valid account selected and let showCall()
    // refresh the dialer and call state whenever the accounts or the selection change.
    LaunchedEffect(uasValue, selectedAor, accountUpdate) {
        val selected = viewModel.selectedAor.value
        if (uas.value.isEmpty()) {
            if (selected != "") viewModel.updateSelectedAor("")
        }
        else if (selected == "" || UserAgent.ofAor(selected) == null)
            viewModel.updateSelectedAor(uas.value.first().account.aor)
        val ua = UserAgent.ofAor(viewModel.selectedAor.value)
        if (ua != null) {
            val callToShow = if (viewModel.focusedCall.value?.ua?.account?.aor == ua.account.aor)
                viewModel.focusedCall.value
            else
                ua.currentCall()
            showCall(ctx, viewModel, ua, callToShow)
        }
    }

    // Upstream draws this picker in MainContent, which this layout replaces: makeCall() and
    // transfer use it when a contact has several addresses.
    CustomElements.SelectableAlertDialog(
        openDialog = CustomElements.showSelectItemDialog,
        title = stringResource(R.string.choose_destination_uri),
        items = CustomElements.selectItems.value,
        onItemClicked = CustomElements.selectItemAction.value,
        neutralButtonText = stringResource(R.string.cancel),
        onNeutralClicked = {}
    )

    val aorCalls = calls.filter { it.ua.account.aor == selectedAor }
    var tab by rememberSaveable { mutableStateOf(HomeTab.RECENTS) }
    var contactQuery by rememberSaveable { mutableStateOf("") }

    // Upstream's "dial" action (a contact's dial button, tel: links from other apps) fills in
    // the number, sets the redial address and sends the app home: show the Keypad tab then.
    // A "call" action clears the redial address at once, and the call screen takes over.
    fun showDialedNumber() {
        val dialer = viewModel.dialerState
        if (dialer.callUri.value.isNotBlank() && dialer.redialUri != "" && Call.calls().isEmpty())
            tab = HomeTab.KEYPAD
    }
    LaunchedEffect(Unit) {
        showDialedNumber()  // back from upstream's contact screen
        viewModel.navigationCommand.collect { if (it is NavigationCommand.NavigateToHome) showDialedNumber() }
    }

    if (aorCalls.isNotEmpty()) {
        PhoneCallScreen(ctx, navController, viewModel, aorCalls)
        return
    }

    HomeScaffold(
        ctx, navController, viewModel, selectedAor, accountUpdate, calls,
        tab, { tab = it }, contactQuery, { contactQuery = it },
        onBackupClick, onRestoreClick, onLogcatClick, onRestartClick, onQuitClick
    )
}

/** The home screen's tabs, in bottom-bar order. Chats and voicemail open their own screens. */
internal enum class HomeTab { KEYPAD, RECENTS, CONTACTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScaffold(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    selectedAor: String,
    accountUpdate: Int,
    calls: List<Call>,
    tab: HomeTab,
    onTab: (HomeTab) -> Unit,
    contactQuery: String,
    onContactQuery: (String) -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onLogcatClick: () -> Unit,
    onRestartClick: () -> Unit,
    onQuitClick: () -> Unit
) {
    val account = remember(selectedAor, accountUpdate) { Account.ofAor(selectedAor) }

    // Back from Keypad or Contacts goes to Recents, sliding, and follows the finger while
    // the predictive back gesture is in progress (instead of the system's shrink-to-close).
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = tab != HomeTab.RECENTS) { progress ->
        try {
            progress.collect { backProgress = it.progress }
            onTab(HomeTab.RECENTS)
        } finally {
            backProgress = 0f
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Crossfade(targetState = tab == HomeTab.CONTACTS, label = "topBar") { contacts ->
                if (contacts)
                    ContactsSearchBar(ctx, navController, contactQuery, onContactQuery)
                else
                    AccountBar(
                        ctx, navController, viewModel, selectedAor, accountUpdate,
                        onBackupClick, onRestoreClick, onLogcatClick, onRestartClick, onQuitClick
                    )
            }
        },
        bottomBar = { HomeNavigationBar(ctx, navController, viewModel, account, tab, onTab) },
        floatingActionButton = {
            if (tab == HomeTab.CONTACTS)
                FloatingActionButton(
                    onClick = { if (!checkLockedAndToast(ctx)) navController.navigate("contact//new") },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(Icons.Outlined.PersonAddAlt, stringResource(R.string.add_contact))
                }
        }
    ) { padding ->
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (slideInHorizontally { w -> dir * w / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { w -> -dir * w / 4 } + fadeOut())
            },
            label = "tab",
            modifier = Modifier.fillMaxSize().padding(padding).graphicsLayer {
                // Recents is left of Contacts and right of Keypad: lean towards it.
                val towardsRecents = if (tab == HomeTab.CONTACTS) 1f else -1f
                translationX = towardsRecents * backProgress * size.width / 5
                alpha = 1f - backProgress / 3
            }
        ) { shown ->
            when (shown) {
                HomeTab.KEYPAD -> DialerBody(ctx, viewModel, inTab = true)
                HomeTab.CONTACTS -> ContactsTab(ctx, navController, viewModel, contactQuery)
                HomeTab.RECENTS -> RecentsTab(ctx, navController, viewModel, selectedAor, accountUpdate, calls)
            }
        }
    }
}

/** Recent calls of the selected account; swipe left/right to switch accounts, as on
 *  upstream's main screen, and pull down to register again. */
@Composable
private fun RecentsTab(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    selectedAor: String,
    accountUpdate: Int,
    calls: List<Call>
) {
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (refreshing) { kotlinx.coroutines.delay(1000); refreshing = false }
    }
    // The swipe direction is kept for the slide animation; a pick from the account menu
    // slides by list order.
    val swipeThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val swipeDir = remember { IntArray(1) }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            UserAgent.ofAor(selectedAor)?.let { if (it.account.regint > 0) Api.ua_register(it.uap) }
        },
        modifier = Modifier.fillMaxSize()
            .pointerInput(Unit) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        val step = when {
                            drag < -swipeThreshold -> 1
                            drag > swipeThreshold -> -1
                            else -> 0
                        }
                        if (step != 0 && !checkLockedAndToast(ctx))
                            neighbourAccount(viewModel.selectedAor.value, step)?.let {
                                swipeDir[0] = step
                                spinToAor(viewModel, it.aor)
                            }
                    }
                ) { _, amount -> drag += amount }
            }
    ) {
        AnimatedContent(
            targetState = selectedAor,
            transitionSpec = {
                val order = selectableAccounts().map { it.aor }
                val dir = swipeDir[0].takeIf { it != 0 }
                    ?: if (order.indexOf(targetState) >= order.indexOf(initialState)) 1 else -1
                swipeDir[0] = 0
                (slideInHorizontally { w -> dir * w / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { w -> -dir * w / 3 } + fadeOut())
            },
            label = "account"
        ) { aor ->
            val account = remember(aor, accountUpdate) { Account.ofAor(aor) }
            val recents = remember(aor, accountUpdate, calls) { recentCalls(aor) }
            when {
                account == null -> EmptyState(
                    icon = Icons.Outlined.PersonAddAlt,
                    title = stringResource(R.string.m3_add_account),
                    hint = stringResource(R.string.m3_add_account_hint),
                    action = stringResource(R.string.accounts),
                    onAction = { if (!checkLockedAndToast(ctx)) navController.navigate("accounts") }
                )
                recents.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.History,
                    title = stringResource(R.string.m3_no_recent_calls),
                    hint = stringResource(R.string.m3_no_recent_calls_hint)
                )
                else -> RecentsList(ctx, navController, viewModel, account, recents)
            }
        }
    }
}

/** Call history of one account, newest first, consecutive calls with the same peer merged:
 *  the same grouping as upstream's CallsScreen, so "call_details" shows the same rows. */
private fun recentCalls(aor: String): List<CallRow> {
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
        if (res.isNotEmpty() && res.last().peerUri == h.peerUri)
            res.last().details.add(CallRow.Details(direction, h.startTime, h.stopTime, h.recording.toList()))
        else
            res.add(CallRow(h.aor, h.peerUri, direction, h.startTime, h.stopTime, h.recording.toList()))
    }
    return res
}

@Composable
internal fun EmptyState(
    icon: ImageVector,
    title: String,
    hint: String,
    action: String? = null,
    onAction: () -> Unit = {}
) {
    // Scrollable so pull-to-refresh works on the empty screen too.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        item {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(96.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        item {
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            if (hint.isNotEmpty()) Text(
                hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
            if (action != null) {
                Spacer(Modifier.height(20.dp))
                Button(onClick = onAction) { Text(action) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentsList(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    account: Account,
    recents: List<CallRow>
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.m3_recents),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    if (!checkLockedAndToast(ctx)) navController.navigate("calls/${account.aor}")
                }) { Text(stringResource(R.string.m3_see_all)) }
            }
        }
        items(recents, key = { "${it.peerUri}:${it.stopTime.timeInMillis}" }) { row ->
            val name = remember(row.peerUri) { peerName(ctx, row.peerUri, account) }
            val missed = row.direction == CALL_MISSED_IN
            ListItem(
                modifier = Modifier.clickable {
                    if (checkLockedAndToast(ctx)) return@clickable
                    viewModel.selectCallRow(row)
                    navController.navigate("call_details")
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { PeerAvatar(row.peerUri, 44.dp) },
                headlineContent = {
                    Text(
                        name,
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
                                row.direction == CALL_MISSED_IN -> Icons.AutoMirrored.Filled.CallMissed
                                callUp(row.direction) -> Icons.AutoMirrored.Filled.CallMade
                                else -> Icons.AutoMirrored.Filled.CallReceived
                            },
                            contentDescription = null,
                            tint = colorResource(callTint(row.direction)),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        val count = if (row.details.size > 1) "(${row.details.size}) " else ""
                        val now = System.currentTimeMillis()
                        val time = row.stopTime.timeInMillis
                        Text(
                            count + if (now - time < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.m3_just_now)
                                else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS,
                                    DateUtils.FORMAT_ABBREV_RELATIVE),
                            maxLines = 1
                        )
                    }
                },
                trailingContent = {
                    IconButton(onClick = {
                        if (checkLockedAndToast(ctx)) return@IconButton
                        val ua = UserAgent.ofAor(row.aor) ?: return@IconButton
                        val intent = Intent(ctx, MainActivity::class.java)
                        intent.putExtra("uap", ua.uap)
                        intent.putExtra("peer", row.peerUri)
                        handleIntent(ctx, viewModel, intent, "call")
                    }) {
                        Icon(Icons.Outlined.Call, stringResource(R.string.m3_call_back),
                            tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountBar(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    selectedAor: String,
    accountUpdate: Int,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onLogcatClick: () -> Unit,
    onRestartClick: () -> Unit,
    onQuitClick: () -> Unit
) {
    var accountsExpanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var isRecOn by remember { mutableStateOf(BaresipService.isRecOn) }
    val account = remember(selectedAor, accountUpdate) { Account.ofAor(selectedAor) }
    val density = LocalDensity.current
    var pillWidth by remember { mutableStateOf(0.dp) }

    Row(
        modifier = Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f).onSizeChanged { pillWidth = with(density) { it.width.toDp() } }) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {
                            if (checkLockedAndToast(ctx)) return@combinedClickable
                            if (account == null) navController.navigate("accounts")
                            else accountsExpanded = true
                        },
                        onLongClick = { account?.let { toggleRegistration(it) } },
                        onLongClickLabel = stringResource(R.string.m3_toggle_registration)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (account != null)
                        IconButton(onClick = {
                            if (!checkLockedAndToast(ctx)) navController.navigate("account/$selectedAor/old")
                        }) {
                            StatusDot(selectedAor)
                        }
                    else Spacer(Modifier.width(16.dp))
                    Text(
                        text = account?.text() ?: stringResource(R.string.m3_add_account),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectableAccounts().size > 1)
                        Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.m3_choose_account),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Outlined.MoreVert, stringResource(R.string.m3_more_options))
                    }
                }
            }
            AccountMenu(
                expanded = accountsExpanded,
                onDismiss = { accountsExpanded = false },
                selectedAor = selectedAor,
                onSelect = { if (!checkLockedAndToast(ctx)) spinToAor(viewModel, it.aor) },
                width = pillWidth
            )
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = MaterialTheme.shapes.large
                ) {
                    fun item(label: Int, icon: ImageVector, action: () -> Unit): @Composable () -> Unit = {
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            leadingIcon = { Icon(icon, null) },
                            onClick = {
                                menuExpanded = false
                                if (!checkLockedAndToast(ctx)) action()
                            }
                        )
                    }
                    if (account != null && !account.isMobile)
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.m3_record_calls)) },
                            leadingIcon = { Icon(Icons.Outlined.FiberManualRecord, null,
                                tint = if (isRecOn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                            trailingIcon = { Checkbox(checked = isRecOn, onCheckedChange = null) },
                            onClick = {
                                if (checkLockedAndToast(ctx)) return@DropdownMenuItem
                                if (Call.call("connected") == null) {
                                    BaresipService.isRecOn = !BaresipService.isRecOn
                                    if (BaresipService.isRecOn) Api.module_load("sndfile")
                                    else Api.module_unload("sndfile")
                                    isRecOn = BaresipService.isRecOn
                                }
                                else
                                    Toast.makeText(ctx, R.string.rec_in_call, Toast.LENGTH_SHORT).show()
                            }
                        )
                    item(R.string.accounts, Icons.Outlined.ManageAccounts) { navController.navigate("accounts") }()
                    item(R.string.configuration, Icons.Outlined.Settings) { navController.navigate("settings") }()
                    HorizontalDivider()
                    item(R.string.backup, Icons.Outlined.Upload, onBackupClick)()
                    item(R.string.restore, Icons.Outlined.Download, onRestoreClick)()
                    if (VERSION.SDK_INT >= 29)
                        item(R.string.logcat, Icons.AutoMirrored.Outlined.ReceiptLong, onLogcatClick)()
                    HorizontalDivider()
                    item(R.string.about, Icons.Outlined.Info) { navController.navigate("about") }()
                    item(R.string.restart, Icons.Outlined.RestartAlt, onRestartClick)()
                    item(R.string.quit, Icons.AutoMirrored.Outlined.Logout, onQuitClick)()
                }
            }
        }
    }
}

/** Upstream's long-press on the account: register or unregister (not for SIM accounts). */
private fun toggleRegistration(account: Account) {
    val ua = UserAgent.ofAor(account.aor) ?: return
    if (account.isMobile) return
    if (Api.account_regint(account.accp) > 0) {
        Api.account_set_regint(account.accp, 0)
        Api.ua_unregister(ua.uap)
    }
    else {
        Api.account_set_regint(account.accp, account.configuredRegInt)
        Api.ua_register(ua.uap)
    }
    account.regint = Api.account_regint(account.accp)
    Account.saveAccounts()
}

@Composable
private fun HomeNavigationBar(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    account: Account?,
    tab: HomeTab,
    onTab: (HomeTab) -> Unit
) {
    var showVoicemail by remember { mutableStateOf(false) }
    val aor = account?.aor ?: ""

    NavigationBar {
        NavigationBarItem(
            selected = tab == HomeTab.KEYPAD,
            onClick = { if (!checkLockedAndToast(ctx)) onTab(HomeTab.KEYPAD) },
            icon = { Icon(Icons.Filled.Dialpad, null) },
            label = { Text(stringResource(R.string.m3_keypad)) }
        )
        NavigationBarItem(
            selected = tab == HomeTab.RECENTS,
            onClick = { onTab(HomeTab.RECENTS) },
            icon = {
                BadgedBox(badge = { if (account?.missedCalls == true) Badge() }) {
                    Icon(if (tab == HomeTab.RECENTS) Icons.Filled.Schedule else Icons.Outlined.Schedule, null)
                }
            },
            label = { Text(stringResource(R.string.m3_recents)) }
        )
        NavigationBarItem(
            selected = tab == HomeTab.CONTACTS,
            onClick = { if (!checkLockedAndToast(ctx)) onTab(HomeTab.CONTACTS) },
            icon = { Icon(if (tab == HomeTab.CONTACTS) Icons.Filled.Person else Icons.Outlined.Person, null) },
            label = { Text(stringResource(R.string.contacts)) }
        )
        NavigationBarItem(
            selected = false,
            enabled = account != null,
            onClick = { if (!checkLockedAndToast(ctx)) navController.navigate("chats/$aor") },
            icon = {
                BadgedBox(badge = { if (account?.unreadMessages == true) Badge() }) {
                    Icon(Icons.AutoMirrored.Outlined.Chat, null)
                }
            },
            label = { Text(stringResource(R.string.m3_chats)) }
        )
        if (account != null && account.vmUri.isNotEmpty())
            NavigationBarItem(
                selected = false,
                onClick = {
                    if (checkLockedAndToast(ctx)) return@NavigationBarItem
                    if (account.isMobile) callVoicemail(ctx, viewModel, account)
                    else showVoicemail = true
                },
                icon = {
                    BadgedBox(badge = { if (account.vmNew > 0) Badge { Text("${account.vmNew}") } }) {
                        Icon(Icons.Outlined.Voicemail, null)
                    }
                },
                label = { Text(stringResource(R.string.m3_voicemail)) }
            )
    }

    if (showVoicemail && account != null)
        AlertDialog(
            onDismissRequest = { showVoicemail = false },
            icon = { Icon(Icons.Filled.Voicemail, null) },
            title = { Text(stringResource(R.string.voicemail_messages)) },
            text = { Text(account.vmMessages(ctx)) },
            confirmButton = {
                TextButton(onClick = { showVoicemail = false; callVoicemail(ctx, viewModel, account) }) {
                    Text(stringResource(R.string.listen))
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoicemail = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
}

private fun callVoicemail(ctx: Context, viewModel: ViewModel, account: Account) {
    val ua = UserAgent.ofAor(account.aor) ?: return
    val intent = Intent(ctx, MainActivity::class.java)
    intent.putExtra("uap", ua.uap)
    intent.putExtra("peer", account.vmUri)
    handleIntent(ctx, viewModel, intent, "call")
}
