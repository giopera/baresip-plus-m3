// baresip+ M3: audio and video codecs of an account, under upstream's "codecs/{aor}/{media}"
// route, with upstream's draggable list. Upstream switches a codec on and off by long press.
package com.tutpro.baresip.plus.custom

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.Api
import com.tutpro.baresip.plus.Codec
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.TAG
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.codecsScreenRoute
import com.tutpro.baresip.plus.dragHandle
import com.tutpro.baresip.plus.draggableItems
import com.tutpro.baresip.plus.rememberDraggableListState

fun NavGraphBuilder.customCodecsScreenRoute(navController: NavController) {
    if (!PHONE_UI) return codecsScreenRoute(navController)
    composable(
        route = "codecs/{aor}/{media}",
        arguments = listOf(
            navArgument("aor") { type = NavType.StringType },
            navArgument("media") { type = NavType.StringType }
        )
    ) { entry ->
        val account = Account.ofAor(entry.arguments?.getString("aor")!!)
        if (account == null) LaunchedEffect(Unit) { navController.navigateUp() }
        else CodecsScreen(navController, account, audio = entry.arguments?.getString("media") == "audio")
    }
}

/** The account's codecs in their order, then the others, unchecked. */
private fun codecsOf(account: Account, audio: Boolean): SnapshotStateList<Codec> {
    val all = (if (audio) Api.audio_codecs() else Api.video_codecs()).split(",").distinct()
    val used = if (audio) account.audioCodec else account.videoCodec
    return (used.map { Codec(it, mutableStateOf(true)) } +
        all.filter { it !in used }.map { Codec(it, mutableStateOf(false)) }).toMutableStateList()
}

private fun save(account: Account, audio: Boolean, codecs: List<Codec>) {
    val names = codecs.filter { it.enabled.value }.map { it.name }
    val list = Utils.implode(names, ",")
    val error = if (audio) Api.account_set_audio_codecs(account.accp, list)
        else Api.account_set_video_codecs(account.accp, list)
    if (error != 0) {
        Log.e(TAG, "Failed to set codecs of ${account.aor}")
        return
    }
    if (audio) account.audioCodec = ArrayList(names) else account.videoCodec = ArrayList(names)
    Account.saveAccounts()
}

@Composable
private fun CodecsScreen(navController: NavController, account: Account, audio: Boolean) {
    val codecs = remember { codecsOf(account, audio) }
    fun move(from: Int, to: Int) { if (to in codecs.indices) codecs.add(to, codecs.removeAt(from)) }
    val dragging = rememberDraggableListState(onMove = ::move)
    val up = stringResource(R.string.m3_move_up)
    val down = stringResource(R.string.m3_move_down)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            BackBar(navController, stringResource(if (audio) R.string.audio_codecs else R.string.video_codecs),
                account.text()) {
                TextButton(onClick = { save(account, audio, codecs); navController.navigateUp() }) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = CONTENT_MAX_WIDTH)) {
                Text(stringResource(R.string.m3_codecs_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                LazyColumn(state = dragging.listState, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)) {
                    draggableItems(state = dragging, items = codecs, key = { it.name }) { codec, isDragging ->
                        ListItem(
                            modifier = Modifier
                                .toggleable(value = codec.enabled.value, role = Role.Checkbox) { on ->
                                    // Joins the end of the used ones, or the start of the others.
                                    codec.enabled.value = on
                                    val from = codecs.indexOf(codec)
                                    codecs.removeAt(from)
                                    codecs.add(codecs.count { it.enabled.value }, codec)
                                }
                                .semantics {
                                    customActions = listOf(
                                        CustomAccessibilityAction(up) { move(codecs.indexOf(codec), codecs.indexOf(codec) - 1); true },
                                        CustomAccessibilityAction(down) { move(codecs.indexOf(codec), codecs.indexOf(codec) + 1); true }
                                    )
                                },
                            colors = ListItemDefaults.colors(
                                containerColor = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
                            ),
                            leadingContent = { Checkbox(checked = codec.enabled.value, onCheckedChange = null) },
                            headlineContent = { Text(codec.name) },
                            trailingContent = {
                                Icon(Icons.Filled.DragHandle, contentDescription = null,
                                    modifier = Modifier.dragHandle(state = dragging, key = codec.name).padding(12.dp))
                            }
                        )
                    }
                }
            }
        }
    }
}
