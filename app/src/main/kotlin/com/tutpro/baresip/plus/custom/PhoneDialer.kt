package com.tutpro.baresip.plus.custom

// baresip+ M3: full-screen dialer. It edits upstream's DialerState and places calls with
// upstream's callClick(), so redial, conference calls and contact URIs behave as before.

import androidx.compose.material.icons.filled.ArrowDropDown
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.Utils
import com.tutpro.baresip.plus.ViewModel
import com.tutpro.baresip.plus.callClick
import com.tutpro.baresip.plus.spinToAor
import com.tutpro.baresip.plus.checkLockedAndToast

/** A contact address to suggest; [match] is the part of the name that matched, if any. */
private data class Suggestion(val name: String, val uri: String, val label: String, val match: IntRange?)

/** The keypad digit of a letter (2 = ABC ... 9 = WXYZ); digits stand for themselves. */
private fun keypadDigit(c: Char): Char? = when (c.lowercaseChar()) {
    in 'a'..'c' -> '2'
    in 'd'..'f' -> '3'
    in 'g'..'i' -> '4'
    in 'j'..'l' -> '5'
    in 'm'..'o' -> '6'
    in 'p'..'s' -> '7'
    in 't'..'v' -> '8'
    in 'w'..'z' -> '9'
    in '0'..'9' -> c
    else -> null
}

/** Where [digits], typed on the keypad, spell part of [name]: from the start of a word on,
 *  letters as on the keys, accents ignored, spaces and punctuation skipped (so 253733 finds
 *  "Alfred" and 4677 "Grace Hopper"). The range is in [name]'s characters. */
private fun keypadMatch(name: String, digits: String): IntRange? {
    val plain = Utils.unaccent(name).let { if (it.length == name.length) it else name }
    val keys = plain.indices.mapNotNull { i -> keypadDigit(plain[i])?.let { it to i } }
    for (start in 0..keys.size - digits.length) {
        val at = keys[start].second
        if (at > 0 && plain[at - 1].isLetterOrDigit()) continue  // not at a word start
        if (digits.indices.all { keys[start + it].first == digits[it] })
            return at..keys[start + digits.length - 1].second
    }
    return null
}

/** Contacts whose name or number matches the typed text (as upstream's suggestion list),
 *  and, for digits, whose name the digits spell on the keypad. */
private fun suggestions(input: String, account: Account?): List<Suggestion> {
    if (input.length < 2 || account == null) return emptyList()
    val normalized = Utils.unaccent(input)
    val numeric = input.filter { it.isDigit() || it == '+' }
    val e164 = if (numeric.isNotEmpty()) Utils.e164Uri("tel:$numeric", account.countryCode).substring(4) else ""
    val onlyDigits = input.all { it in '0'..'9' }
    return BaresipService.contacts.flatMap { contact ->
        val uris = contact.uris().filter { !Utils.uriMatch(it.uri, account.aor) }
        val name = contact.name()
        val textAt = Utils.unaccent(name).indexOf(normalized, ignoreCase = true)
        val nameMatch = if (textAt >= 0 && Utils.unaccent(name).length == name.length)
                textAt until textAt + normalized.length
            else if (onlyDigits) keypadMatch(name, input)
            else null
        uris.filter { u ->
            nameMatch != null || textAt >= 0 ||
                (u.uri.startsWith("tel:") && numeric.isNotEmpty() &&
                    (u.uri.substring(4).contains(numeric) || (e164 != "" && u.uri.substring(4).contains(e164)))) ||
                (u.uri.startsWith("sip:") && Utils.uriUserPart(u.uri).contains(normalized, ignoreCase = true))
        }.map { Suggestion(name, it.uri, it.label, nameMatch) }
    }.take(20)
}

/** Number, contact matches, keypad and call buttons: the Keypad tab ([inTab]) and the
 *  dialer for "Add call" both draw this. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DialerBody(ctx: Context, viewModel: ViewModel, inTab: Boolean, modifier: Modifier = Modifier) {
    val dialer = viewModel.dialerState
    val selectedAor by viewModel.selectedAor.collectAsState()
    val account = Account.ofAor(selectedAor)
    var keyboardMode by rememberSaveable { mutableStateOf(false) }
    val number = dialer.callUri.value
    val enabled = dialer.callButtonsEnabled.value && dialer.callUriEnabled.value
    val matches = remember(number, selectedAor) { suggestions(number, account) }
    val keyboard = LocalSoftwareKeyboardController.current

    fun setNumber(value: String) {
        dialer.callUri.value = value
        dialer.redialUri = ""
        account?.resumeUri = value
    }

    fun place(video: Boolean, conference: Boolean = false) {
        if (!enabled || checkLockedAndToast(ctx)) return
        val wasEmpty = dialer.callUri.value.isBlank()
        // makeCall() reads showCallConferenceButton to tell a conference call from a plain one.
        dialer.showCallConferenceButton.value = conference
        dialer.showSuggestions.value = false
        keyboard?.hide()
        callClick(ctx, viewModel, dialer, video)
        if (wasEmpty)  // callClick only filled in the last number: restore the default
            dialer.showCallConferenceButton.value = account != null && account.conferenceCalls && !account.isMobile
    }

    Column(
        modifier = modifier.fillMaxSize().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Contact matches fill the space above the number.
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            LazyColumn(reverseLayout = true, modifier = Modifier.fillMaxWidth()) {
                items(matches, key = { "${it.uri}:${it.label}" }) { s ->
                    ListItem(
                        modifier = Modifier.clickable {
                            if (account != null) {
                                val friendly = Utils.friendlyUri(ctx, s.uri, account, unique = true)
                                dialer.callUri.value = friendly
                                dialer.redialUri = s.uri
                                account.resumeUri = friendly
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { PeerAvatar(s.uri, 40.dp) },
                        headlineContent = {
                            val highlight = MaterialTheme.colorScheme.primary
                            Text(
                                s.match?.let { m ->
                                    buildAnnotatedString {
                                        append(s.name)
                                        addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = highlight),
                                            m.first, m.last + 1)
                                    }
                                } ?: AnnotatedString(s.name),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = {
                            Text(
                                listOf(s.label, s.uri.substringAfter(":")).filter { it.isNotEmpty() }.joinToString(" · "),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }

        if (keyboardMode) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = number,
                onValueChange = ::setNumber,
                singleLine = true,
                enabled = dialer.callUriEnabled.value,
                label = { Text(stringResource(R.string.m3_enter_number)) },
                textStyle = MaterialTheme.typography.headlineSmall,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(onGo = { place(video = false) }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus)
            )
        }
        else {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // In the Keypad tab the conference call sits here (the dialer for
                // "Add call" has it in its top bar).
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (inTab && account != null && account.conferenceCalls && !account.isMobile)
                        IconButton(onClick = { place(video = false, conference = true) }, enabled = enabled) {
                            Icon(Icons.Filled.AddIcCall, stringResource(R.string.m3_conference_call),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                }
                Text(
                    text = number.ifEmpty { stringResource(R.string.m3_enter_number) },
                    style = if (number.isEmpty()) MaterialTheme.typography.bodyLarge
                            else if (number.length > 13) MaterialTheme.typography.headlineMedium
                            else MaterialTheme.typography.displaySmall,
                    color = if (number.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (number.isNotEmpty())
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = { setNumber(number.dropLast(1)) },
                                    onLongClick = { setNumber("") }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.m3_backspace),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                }
            }
            Spacer(Modifier.height(16.dp))
            Dialpad(
                onKey = { if (dialer.callUriEnabled.value) setNumber(number + it) },
                onLongKey = { key ->
                    if (key == '0' && dialer.callUriEnabled.value) { setNumber("$number+"); true } else false
                },
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp)
                .then(if (inTab) Modifier else Modifier.navigationBarsPadding())
                .padding(bottom = if (inTab) 16.dp else 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                if (account != null && !account.isMobile)
                    FilledTonalIconButton(onClick = { place(video = true) }, enabled = enabled,
                        modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Outlined.Videocam, stringResource(R.string.video_call))
                    }
            }
            Surface(
                onClick = { place(video = false) },
                enabled = enabled,
                shape = CircleShape,
                color = if (enabled) CallGreen else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(width = 96.dp, height = 72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Call, stringResource(R.string.call), Modifier.size(32.dp))
                }
            }
            FilledTonalIconButton(onClick = { keyboardMode = !keyboardMode }, modifier = Modifier.size(56.dp)) {
                if (keyboardMode) Icon(Icons.Filled.Dialpad, stringResource(R.string.m3_use_keypad))
                else Icon(Icons.Outlined.Keyboard, stringResource(R.string.m3_use_keyboard))
            }
        }
    }
}

/** Full-screen dialer for "Add call": the account is the one in the call, so no picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneDialer(ctx: Context, viewModel: ViewModel, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val selectedAor by viewModel.selectedAor.collectAsState()
    val account = Account.ofAor(selectedAor)
    val dialer = viewModel.dialerState
    val enabled = dialer.callButtonsEnabled.value && dialer.callUriEnabled.value

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.m3_back))
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (account != null) {
                            StatusDot(selectedAor)
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            account?.text() ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (account != null && account.conferenceCalls && !account.isMobile)
                        IconButton(
                            onClick = {
                                if (checkLockedAndToast(ctx)) return@IconButton
                                // makeCall() reads this to tell a conference call from a plain one.
                                dialer.showCallConferenceButton.value = true
                                callClick(ctx, viewModel, dialer, false)
                            },
                            enabled = enabled && dialer.callUri.value.isNotBlank()
                        ) {
                            Icon(Icons.Filled.AddIcCall, stringResource(R.string.m3_conference_call))
                        }
                }
            )
        }
    ) { padding ->
        DialerBody(ctx, viewModel, inTab = false, modifier = Modifier.padding(padding))
    }
}
