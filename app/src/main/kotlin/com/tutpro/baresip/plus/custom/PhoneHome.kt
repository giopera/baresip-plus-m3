package com.tutpro.baresip.plus.custom

// baresip+ M3: phone-style main screen. Upstream's MainScreen keeps the lifecycle handling,
// permission requests, service-event dialogs and the video layout; this replaces only what
// DefaultLayout drew (top bar, call cards, docked toolbar). Call logic is upstream's own
// (callClick, answer, showCall, ... in MainScreen.kt), so behaviour stays the same.

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build.VERSION
import android.widget.Toast
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Voicemail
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
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavController
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.Api
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.BaresipService.Companion.uas
import com.tutpro.baresip.plus.Call
import com.tutpro.baresip.plus.CallRow
import com.tutpro.baresip.plus.CustomElements
import com.tutpro.baresip.plus.MainActivity
import com.tutpro.baresip.plus.Message
import com.tutpro.baresip.plus.NavigationCommand
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.checkLockedAndToast
import com.tutpro.baresip.plus.handleIntent
import com.tutpro.baresip.plus.showCall
import com.tutpro.baresip.plus.spinToAor
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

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
    // Lives here, above the call screen, so the tab is kept while a call is shown. (Upstream's
    // "call" action, e.g. from a contact, opens the home screen anew: that ends on Recents.)
    val pager = rememberPagerState(initialPage = HomeTab.RECENTS.ordinal) { HomeTab.entries.size }
    var contactQuery by rememberSaveable { mutableStateOf("") }

    // Upstream's "dial" action (a contact's dial button, tel: links from other apps) fills in
    // the number, sets the redial address and sends the app home: show the Keypad tab then.
    // A "call" action clears the redial address at once, and the call screen takes over.
    fun showDialedNumber() {
        val dialer = viewModel.dialerState
        if (dialer.callUri.value.isNotBlank() && dialer.redialUri != "" && Call.calls().isEmpty()) {
            shownDial = dialer.callUri.value
            pager.requestScrollToPage(HomeTab.KEYPAD.ordinal)
        }
    }
    LaunchedEffect(Unit) {
        // Back from a contact's screen, but only once: the number stays in the field.
        if (viewModel.dialerState.callUri.value != shownDial) showDialedNumber()
        viewModel.navigationCommand.collect { if (it is NavigationCommand.NavigateToHome) showDialedNumber() }
    }

    LaunchedEffect(calls.isEmpty()) { if (calls.isEmpty()) AudioRouter.forget() }
    if (aorCalls.isNotEmpty()) {
        PhoneCallScreen(ctx, navController, viewModel, aorCalls)
        return
    }

    HomeScaffold(
        ctx, navController, viewModel, selectedAor, accountUpdate, calls,
        pager, contactQuery, { contactQuery = it },
        onBackupClick, onRestoreClick, onLogcatClick, onRestartClick, onQuitClick
    )
}

/** The dialed number the Keypad tab was last opened for; [callPeer] clears it. */
internal var shownDial = ""

/** The home screen's tabs, in bottom-bar and swipe order. Voicemail opens a dialog instead. */
internal enum class HomeTab { KEYPAD, RECENTS, CONTACTS, CHATS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScaffold(
    ctx: Context,
    navController: NavController,
    viewModel: ViewModel,
    selectedAor: String,
    accountUpdate: Int,
    calls: List<Call>,
    pager: PagerState,
    contactQuery: String,
    onContactQuery: (String) -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onLogcatClick: () -> Unit,
    onRestartClick: () -> Unit,
    onQuitClick: () -> Unit
) {
    val account = remember(selectedAor, accountUpdate) { Account.ofAor(selectedAor) }

    // The tab being shown or, during a swipe or a tap's animation, the one it will end on.
    val tab = HomeTab.entries[pager.targetPage]
    val scope = rememberCoroutineScope()
    fun showTab(to: HomeTab) { scope.launch { pager.animateScrollToPage(to.ordinal) } }

    // The search and address fields don't keep the keyboard open on another tab.
    val focus = LocalFocusManager.current
    LaunchedEffect(pager.currentPage) { focus.clearFocus() }

    // Over the lock screen (after a call) only Recents is reachable, as with the bottom bar's
    // buttons. Checked when a touch starts, before the pager sees it.
    val keyguard = remember { ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }
    var locked by remember { mutableStateOf(keyguard.isKeyguardLocked) }
    LifecycleResumeEffect(Unit) {
        locked = keyguard.isKeyguardLocked
        if (locked) pager.requestScrollToPage(HomeTab.RECENTS.ordinal)
        onPauseOrDispose {}
    }

    // Messages are marked read in place, which Compose can't see: look again on every message
    // event and when the app comes back.
    val messageUpdate by BaresipService.messageUpdate.observeAsState()
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose {} }
    val messages = BaresipService.messages
    val unread = remember(messages, messageUpdate, resumes, accountUpdate, selectedAor) {
        Message.unreadMessages(selectedAor)
    }
    var newChat by rememberSaveable { mutableStateOf(false) }
    var deleteAllChats by remember(selectedAor) { mutableStateOf(false) }

    // Back from another tab goes to Recents, sliding, and follows the finger while the
    // predictive back gesture is in progress (instead of the system's shrink-to-close).
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = tab != HomeTab.RECENTS) { progress ->
        try {
            progress.collect { backProgress = it.progress }
            showTab(HomeTab.RECENTS)
        } finally {
            backProgress = 0f
        }
    }

    val rail = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= RAIL_MIN_WIDTH
    Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (rail) HomeNavigation(ctx, viewModel, account, unread, tab, ::showTab, rail = true)
        Scaffold(
            // The rail already keeps clear of the system bars and the camera at its side.
            modifier = Modifier.weight(1f).then(
                if (rail) with(WindowInsets.systemBars.union(WindowInsets.displayCutout)) {
                    Modifier.consumeWindowInsets(only(WindowInsetsSides.Start)).windowInsetsPadding(only(WindowInsetsSides.End))
                }
                else Modifier
            ),
            contentWindowInsets = if (rail) ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Vertical)
                else ScaffoldDefaults.contentWindowInsets,
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                Crossfade(targetState = tab == HomeTab.CONTACTS, label = "topBar") { contacts ->
                    if (contacts)
                        ContactsSearchBar(ctx, navController, contactQuery, onContactQuery)
                    else
                        AccountBar(
                            ctx, navController, viewModel, selectedAor, accountUpdate,
                            inChats = tab == HomeTab.CHATS, onDeleteAllChats = { deleteAllChats = true },
                            onBackupClick, onRestoreClick, onLogcatClick, onRestartClick, onQuitClick
                        )
                }
            },
            bottomBar = { if (!rail) HomeNavigation(ctx, viewModel, account, unread, tab, ::showTab, rail = false) },
            floatingActionButton = {
                if (tab == HomeTab.CONTACTS)
                    FloatingActionButton(
                        onClick = { if (!checkLockedAndToast(ctx)) navController.navigate("contact//new") },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Outlined.PersonAddAlt, stringResource(R.string.add_contact))
                    }
                else if (tab == HomeTab.CHATS && account != null)
                    FloatingActionButton(
                        onClick = { if (!checkLockedAndToast(ctx)) newChat = true },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Outlined.AddComment, stringResource(R.string.m3_new_chat))
                    }
            }
        ) { padding ->
            HorizontalPager(
                state = pager,
                userScrollEnabled = !locked,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxSize().padding(padding)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            locked = keyguard.isKeyguardLocked
                        }
                    }
                    .graphicsLayer {
                        // Recents is right of Keypad and left of the others: lean towards it.
                        val towardsRecents = if (pager.currentPage > HomeTab.RECENTS.ordinal) 1f else -1f
                        translationX = towardsRecents * backProgress * size.width / 5
                        alpha = 1f - backProgress / 3
                    }
            ) { page ->
                Box(modifier = Modifier.fillMaxSize().wrapContentWidth().widthIn(max = CONTENT_MAX_WIDTH)) {
                    when (HomeTab.entries[page]) {
                        HomeTab.KEYPAD -> DialerBody(ctx, viewModel, inTab = true, active = pager.settledPage == page)
                        HomeTab.RECENTS -> RecentsTab(ctx, navController, viewModel, selectedAor, accountUpdate, calls)
                        HomeTab.CONTACTS -> ContactsTab(ctx, navController, viewModel, contactQuery)
                        HomeTab.CHATS -> ChatsTab(ctx, navController, account, refresh = messageUpdate to resumes,
                            onNewChat = { if (!checkLockedAndToast(ctx)) newChat = true })
                    }
                }
            }
        }
    }

    if (deleteAllChats && account != null)
        ConfirmDeleteAllChats(account, onDismiss = { deleteAllChats = false })
    if (newChat && account != null)
        NewChatSheet(ctx, navController, account, onDismiss = { newChat = false })
}

/** Recent calls of the selected account; pull down to register again. */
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

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            UserAgent.ofAor(selectedAor)?.let { if (it.account.regint > 0) Api.ua_register(it.uap) }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        AnimatedContent(
            targetState = selectedAor,
            transitionSpec = {
                val order = selectableAccounts().map { it.aor }
                val dir = if (order.indexOf(targetState) >= order.indexOf(initialState)) 1 else -1
                (slideInHorizontally { w -> dir * w / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { w -> -dir * w / 3 } + fadeOut())
            },
            label = "account"
        ) { aor ->
            val account = remember(aor, accountUpdate) { Account.ofAor(aor) }
            val recents = remember(aor, accountUpdate, calls) { callRows(aor) }
            when {
                account == null -> NoAccount(ctx, navController)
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

@Composable
internal fun NoAccount(ctx: Context, navController: NavController) = EmptyState(
    icon = Icons.Outlined.PersonAddAlt,
    title = stringResource(R.string.m3_add_account),
    hint = stringResource(R.string.m3_add_account_hint),
    action = stringResource(R.string.accounts),
    onAction = { if (!checkLockedAndToast(ctx)) navController.navigate("accounts") }
)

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
    val keys = remember(recents) { callRowKeys(recents) }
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
                    if (!checkLockedAndToast(ctx)) navController.navigate("calls/${android.net.Uri.encode(account.aor)}")
                }) { Text(stringResource(R.string.m3_see_all)) }
            }
        }
        items(recents, key = { keys[it]!! }) { row ->
            CallListItem(ctx, navController, viewModel, account, row, clock = false,
                onChanged = { viewModel.triggerAccountUpdate() })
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
    inChats: Boolean,
    onDeleteAllChats: () -> Unit,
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
    val accountLabel = stringResource(R.string.account)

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
                    // Swipe the pill for the next or previous account (upstream: anywhere on the
                    // main screen, but there a swipe changes tabs here).
                    .pointerInput(Unit) {
                        val threshold = 72.dp.toPx()
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = {
                                val step = if (drag < -threshold) 1 else if (drag > threshold) -1 else 0
                                if (step != 0 && !checkLockedAndToast(ctx))
                                    neighbourAccount(viewModel.selectedAor.value, step)
                                        ?.let { spinToAor(viewModel, it.aor) }
                            }
                        ) { _, amount -> drag += amount }
                    }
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
                        IconButton(
                            onClick = {
                                if (!checkLockedAndToast(ctx)) navController.navigate("account/$selectedAor/old")
                            },
                            modifier = Modifier.semantics { contentDescription = accountLabel }
                        ) {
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
                    // One menu for the whole screen: the Chats tab adds its own items on top.
                    if (inChats && account != null) {
                        ChatsMenuItems(ctx, navController, account, { menuExpanded = false }, onDeleteAllChats)
                        HorizontalDivider()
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

/** One destination of the home screen's navigation bar or rail. */
private class Destination(
    val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val selected: Boolean = false,
    val badge: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit
)

/** The tabs, in a bar at the bottom or, on wide windows, a [rail] at the side. */
@Composable
private fun HomeNavigation(
    ctx: Context,
    viewModel: ViewModel,
    account: Account?,
    unread: Boolean,
    tab: HomeTab,
    onTab: (HomeTab) -> Unit,
    rail: Boolean
) {
    var showVoicemail by remember { mutableStateOf(false) }
    val dot: @Composable () -> Unit = { Badge() }

    val destinations = buildList {
        add(Destination(R.string.m3_keypad, Icons.Filled.Dialpad, selected = tab == HomeTab.KEYPAD) {
            if (!checkLockedAndToast(ctx)) onTab(HomeTab.KEYPAD)
        })
        add(Destination(R.string.m3_recents, Icons.Outlined.Schedule, Icons.Filled.Schedule, tab == HomeTab.RECENTS,
            badge = dot.takeIf { account?.missedCalls == true }) { onTab(HomeTab.RECENTS) })
        add(Destination(R.string.contacts, Icons.Outlined.Person, Icons.Filled.Person, tab == HomeTab.CONTACTS) {
            if (!checkLockedAndToast(ctx)) onTab(HomeTab.CONTACTS)
        })
        add(Destination(R.string.m3_chats, Icons.AutoMirrored.Outlined.Chat, Icons.AutoMirrored.Filled.Chat,
            tab == HomeTab.CHATS, badge = dot.takeIf { unread }) {
            if (!checkLockedAndToast(ctx)) onTab(HomeTab.CHATS)
        })
        if (account != null && account.vmUri.isNotEmpty()) {
            val count: @Composable () -> Unit = { Badge { Text("${account.vmNew}") } }
            add(Destination(R.string.m3_voicemail, Icons.Outlined.Voicemail,
                badge = count.takeIf { account.vmNew > 0 }) {
                if (checkLockedAndToast(ctx)) return@Destination
                if (account.isMobile) callVoicemail(ctx, viewModel, account)
                else showVoicemail = true
            })
        }
    }
    val icon: @Composable (Destination) -> Unit = { d ->
        BadgedBox(badge = { d.badge?.invoke() }) { Icon(if (d.selected) d.selectedIcon else d.icon, null) }
    }

    if (rail)
        NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            // Centred; scrolls if large text makes the items too tall for a phone in landscape.
            Column(
                modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                destinations.forEach { d ->
                    NavigationRailItem(
                        selected = d.selected,
                        onClick = d.onClick,
                        icon = { icon(d) },
                        label = { FittingLabel(stringResource(d.label)) }
                    )
                }
            }
        }
    else
        NavigationBar {
            destinations.forEach { d ->
                NavigationBarItem(
                    selected = d.selected,
                    onClick = d.onClick,
                    icon = { icon(d) },
                    label = { FittingLabel(stringResource(d.label)) }
                )
            }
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
