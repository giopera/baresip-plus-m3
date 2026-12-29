// baresip+ M3: the list of accounts, under upstream's "accounts" route. Creating an account is
// upstream's own NewAccount(), shown in a sheet, so its checks and defaults stay upstream's.
package com.tutpro.baresip.plus.custom

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.Api
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.BlockRule
import com.tutpro.baresip.plus.Blocked
import com.tutpro.baresip.plus.CallHistory
import com.tutpro.baresip.plus.Message
import com.tutpro.baresip.plus.NewAccount
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.UserAgent
import com.tutpro.baresip.plus.accountsScreenRoute

fun NavGraphBuilder.customAccountsScreenRoute(navController: NavController) {
    if (PHONE_UI) composable("accounts") { AccountsScreen(navController) }
    else accountsScreenRoute(navController)
}

/** What a list screen of this app starts with: a back button and a title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackBar(
    navController: NavController,
    title: String,
    subtitle: String? = null,
    actions: @Composable () -> Unit = {}
) = TopAppBar(
    navigationIcon = {
        IconButton(onClick = { navController.navigateUp() }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.m3_back))
        }
    },
    title = {
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    },
    actions = { actions() }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountsScreen(navController: NavController) {
    var adding by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf<UserAgent?>(null) }
    val uas = BaresipService.uas.value

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { BackBar(navController, stringResource(R.string.accounts)) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Filled.Add, stringResource(R.string.m3_add_account)) },
                text = { Text(stringResource(R.string.m3_add_account)) }
            )
        }
    ) { padding ->
        if (uas.isEmpty())
            Box(Modifier.padding(padding)) {
                EmptyState(Icons.Outlined.ManageAccounts, stringResource(R.string.m3_add_account),
                    stringResource(R.string.m3_add_account_hint))
            }
        else
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)  // room for the button
                ) {
                    items(uas) { ua ->
                        val account = ua.account
                        ListItem(
                            modifier = Modifier.clickable { navController.navigate("account/${account.aor}/old") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { StatusDot(account.aor) },
                            headlineContent = {
                                Text(account.text(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = account.secondaryText()?.let {
                                { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            },
                            trailingContent = {
                                IconButton(onClick = { delete = ua }) {
                                    Icon(Icons.Outlined.Delete, stringResource(R.string.delete) + ": " + account.text())
                                }
                            }
                        )
                    }
                }
            }
    }

    if (adding)
        ModalBottomSheet(
            onDismissRequest = { adding = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            // Scrolls, so that with the keyboard open the field below keeps its height.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.m3_add_account), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() })
                Text(stringResource(R.string.accounts_help), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
            }
            NewAccount(navController)
        }

    delete?.let { ua ->
        ConfirmDelete(String.format(stringResource(R.string.delete_account), ua.account.text()),
            onDismiss = { delete = null }) { deleteAccount(ua) }
    }
}

/** The steps of the delete button in upstream's AccountsContent(). */
private fun deleteAccount(ua: UserAgent) {
    val aor = ua.account.aor
    CallHistory.clear(aor)
    Message.clearMessagesOfAor(aor)
    Blocked.clear(aor)
    BlockRule.clear(aor)
    ua.remove()
    Api.ua_destroy(ua.uap)
    Account.saveAccounts()
}
