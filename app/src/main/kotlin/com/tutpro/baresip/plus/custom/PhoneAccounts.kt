// baresip+ M3: account picker shared by the home screen and the dialer.
package com.tutpro.baresip.plus.custom

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tutpro.baresip.plus.Account
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.BaresipService.Companion.uas
import com.tutpro.baresip.plus.BaresipService.Companion.uasStatus
import com.tutpro.baresip.plus.R
import androidx.compose.ui.res.stringResource

/** The account's registration dot. These are upstream's own icons, which the service sets
 *  from the registration state: green registered, yellow registering, red failed, white
 *  not registering (and the colour-blind set when that option is on). */
@Composable
internal fun StatusDot(aor: String, modifier: Modifier = Modifier, size: Dp = 14.dp) {
    val icon = uasStatus.value[aor] ?: R.drawable.circle_yellow
    Icon(ImageVector.vectorResource(icon), contentDescription = statusText(icon), tint = Color.Unspecified,
        modifier = modifier.size(size))
}

/** What the dot's colour means, for screen readers. */
@Composable
private fun statusText(icon: Int): String = stringResource(when (icon) {
    R.drawable.circle_green, R.drawable.circle_green_blind -> R.string.m3_status_registered
    R.drawable.circle_yellow, R.drawable.circle_yellow_blind -> R.string.m3_status_registering
    R.drawable.circle_red, R.drawable.circle_red_blind -> R.string.m3_status_failed
    else -> R.string.m3_status_off
})

/** The accounts upstream's spinner offers: SIM accounts only while the SIM is ready. */
internal fun selectableAccounts(): List<Account> =
    uas.value.filter { !it.account.isMobile || BaresipService.instance?.isSimReady() == true }
        .map { it.account }

/** The account [step] places after (or before, if negative) [aor], wrapping around:
 *  what upstream's swipe on the main screen picks, and here a swipe on the account pill. */
internal fun neighbourAccount(aor: String, step: Int): Account? {
    val accounts = selectableAccounts()
    if (accounts.size < 2) return null
    val pos = accounts.indexOfFirst { it.aor == aor }
    if (pos < 0) return accounts.first()
    return accounts[Math.floorMod(pos + step, accounts.size)]
}

/** The address under a nickname; nothing when the account has no nickname. */
internal fun Account.secondaryText(): String? =
    if (nickName != "") luri.removePrefix("sip:") else null

/** Drop-down list of accounts, each with its status dot; the selected one is checked. */
@Composable
internal fun AccountMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    selectedAor: String,
    onSelect: (Account) -> Unit,
    width: Dp
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.width(width)
    ) {
        selectableAccounts().forEach { account ->
            val selected = account.aor == selectedAor
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .semantics { this.selected = selected }
                    .clickable(role = Role.Button) {
                        onDismiss()
                        if (!selected) onSelect(account)
                    }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                StatusDot(account.aor, size = 18.dp)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        account.text(),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else null,
                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    account.secondaryText()?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (selected) {
                    Spacer(Modifier.width(12.dp))
                    Icon(Icons.Filled.Check, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
    }
}
