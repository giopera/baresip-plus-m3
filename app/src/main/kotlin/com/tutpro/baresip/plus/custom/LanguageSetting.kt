// baresip+ M3: the language of the app, as a row of upstream's settings screen.
package com.tutpro.baresip.plus.custom

import android.app.LocaleConfig
import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tutpro.baresip.plus.R
import java.util.Locale

/** Language of the app, or the one of the phone. Applied and stored by Android at once, without
 *  the save button. Android has this since version 13; before that the row isn't shown. */
@Composable
fun LanguageSetting() {
    if (Build.VERSION.SDK_INT >= 33) LanguageRow()
}

@RequiresApi(33)
@Composable
private fun LanguageRow() {
    val ctx = LocalContext.current
    val manager = remember(ctx) { ctx.getSystemService(LocaleManager::class.java) }
    // From res/xml/locales_config.xml, which the language page of Android's settings also uses.
    val languages = remember(ctx) {
        val list = LocaleConfig(ctx).supportedLocales ?: LocaleList.getEmptyLocaleList()
        List(list.size()) { list[it] }.sortedBy { it.ownName().lowercase(it) }
    }
    // Choosing one recreates the activity, so this is read again.
    val chosen = manager.applicationLocales.let { if (it.isEmpty) null else it[0] }
    // Android's settings may add a region, as in it-CH.
    val selected = chosen?.let { c -> languages.find { it == c } ?: languages.find { it.language == c.language } }
    val system = stringResource(R.string.m3_language_system)
    var open by remember { mutableStateOf(false) }

    fun choose(language: Locale?) {
        open = false
        manager.applicationLocales = if (language == null) LocaleList.getEmptyLocaleList() else LocaleList(language)
    }

    Box(contentAlignment = Alignment.CenterEnd) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.DropdownList) { open = true }
                .heightIn(min = 48.dp).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.m3_language), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text((selected ?: chosen)?.ownName() ?: system)
            Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(36.dp))
        }
        Box {
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
                Choice(system, chosen == null) { choose(null) }
                languages.forEach { Choice(it.ownName(), it == selected) { choose(it) } }
            }
        }
    }
}

/** A language in its own words, so that it can be found whatever the app shows now. */
private fun Locale.ownName() = getDisplayName(this).replaceFirstChar { it.titlecase(this) }
