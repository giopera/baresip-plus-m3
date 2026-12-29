// baresip+ M3: the Contacts tab's menu, with what upstream keeps in its own contacts screen:
// which contacts to use, what a tap on call does, import, export and delete all. Contact mode,
// import and export run upstream's code, through a slot in its ContactsScreen.
package com.tutpro.baresip.plus.custom

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tutpro.baresip.plus.BaresipService
import com.tutpro.baresip.plus.Config
import com.tutpro.baresip.plus.Contact
import com.tutpro.baresip.plus.ContactsScreen
import com.tutpro.baresip.plus.R
import com.tutpro.baresip.plus.checkLockedAndToast
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Hands the menu upstream's own code from ContactsScreen, which draws only its dialogs then:
 *  choosing a contact mode (by position: baresip, Android, both), import and export. */
internal typealias ContactsMenuSlot = @Composable (
    setMode: (Int) -> Unit,
    importer: ActivityResultLauncher<Array<String>>,
    exporter: ActivityResultLauncher<String>
) -> Unit

@Composable
internal fun ContactsMenu(ctx: Context, navController: NavController) =
    ContactsScreen(navController) { setMode, importer, exporter -> Menu(ctx, setMode, importer, exporter) }

@Composable
private fun Menu(
    ctx: Context,
    setMode: (Int) -> Unit,
    importer: ActivityResultLauncher<Array<String>>,
    exporter: ActivityResultLauncher<String>
) {
    var open by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val own = BaresipService.baresipContacts.value
    // In "Android" mode the app's own contacts aren't loaded: importing or deleting then would
    // overwrite the stored ones.
    val ownLoaded = BaresipService.contactsMode != "android"

    Box {
        IconButton(onClick = { if (!checkLockedAndToast(ctx)) open = true }) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.m3_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            MenuTitle(stringResource(R.string.contact_mode))
            listOf("baresip" to "baresip", "android" to "Android", "both" to stringResource(R.string.both))
                .forEachIndexed { index, (mode, label) ->
                    Choice(label, BaresipService.contactsMode == mode) {
                        open = false
                        setMode(index)
                    }
                }
            HorizontalDivider()
            MenuTitle(stringResource(R.string.call_action))
            listOf("call" to R.string.call, "dial" to R.string.show_call).forEach { (action, label) ->
                Choice(stringResource(label), BaresipService.contactAction == action) {
                    open = false
                    BaresipService.contactAction = action
                    Config.replaceVariable("contact_action", action)
                    Config.save()
                }
            }
            HorizontalDivider()
            MenuItem(Icons.Outlined.FileDownload, stringResource(R.string.import_contacts), enabled = ownLoaded) {
                open = false
                importer.launch(arrayOf("text/vcard", "text/x-vcard"))
            }
            MenuItem(Icons.Outlined.FileUpload, stringResource(R.string.export_contacts), enabled = ownLoaded && own.isNotEmpty()) {
                open = false
                exporter.launch("contacts_${SimpleDateFormat("yyyy_MM_dd_HH_mm", Locale.US).format(Date())}.vcf")
            }
            MenuItem(Icons.Outlined.DeleteSweep, stringResource(R.string.m3_delete_all_contacts), enabled = ownLoaded && own.isNotEmpty()) {
                open = false
                confirmDelete = true
            }
        }
    }

    if (confirmDelete)
        ConfirmDelete(stringResource(R.string.contacts_delete_question), onDismiss = { confirmDelete = false }) {
            // Only the app's own contacts, as upstream.
            own.forEach { File(BaresipService.filesPath, "${it.id}.png").delete() }
            BaresipService.baresipContacts.value = listOf()
            Contact.saveBaresipContacts()
            Contact.contactsUpdate()
        }
}

@Composable
private fun MenuTitle(text: String) =
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp))

@Composable
internal fun Choice(text: String, selected: Boolean, onClick: () -> Unit) =
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { RadioButton(selected = selected, onClick = null) },
        onClick = onClick
    )
