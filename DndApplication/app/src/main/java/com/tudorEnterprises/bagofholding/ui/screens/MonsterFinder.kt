package com.tudorEnterprises.bagofholding.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.dataModels.Monster
import com.tudorEnterprises.bagofholding.networking.GmHttp
import com.tudorEnterprises.bagofholding.objects.SrdMonster
import com.tudorEnterprises.bagofholding.objects.SrdMonsterRepository
import com.tudorEnterprises.bagofholding.objects.SrdMonsters
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors

/** The SRD monsters for the monster search (#134): empty until loaded (from the app's cache when offline). */
@Composable
internal fun rememberSrdMonsters(): List<SrdMonster> {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    var monsters by remember { mutableStateOf(emptyList<SrdMonster>()) }
    LaunchedEffect(Unit) {
        if (!inPreview) monsters = try { SrdMonsterRepository.load(context) } catch (ex: Exception) { emptyList() }
    }
    return monsters
}

/**
 * The one search field for monsters (#134): the GM's own monsters (and NPCs, where offered) and the SRD's, with a
 * "Mine only" filter that hides the SRD ones so homebrew is easy to find.
 */
@Composable
internal fun MonsterSearchBar(query: String, onQuery: (String) -> Unit, mineOnly: Boolean, onMineOnly: (Boolean) -> Unit, label: String = "Search monsters") {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { onQuery(it.take(60)) }, label = { Text(label) },
            singleLine = true, colors = appFieldColors(), modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AppChip(label = "Mine only", selected = mineOnly, onClick = { onMineOnly(!mineOnly) })
            MutedText(if (mineOnly) "Showing only monsters you made" else "Yours first, then the SRD's")
        }
    }
}

/** An SRD match: Add copies it into the GM's monsters, then adds it. */
@Composable
internal fun SrdMonsterRow(m: SrdMonster, copying: Boolean, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            BodyText(m.name)
            MutedText("SRD · " + m.line.ifBlank { "Monster" })
        }
        TextButton(onClick = onAdd, enabled = !copying) { Text(if (copying) "Adding…" else "Add", color = if (copying) AppColors.Muted else AppColors.Gold) }
    }
}

/** The note under the SRD matches, if there's one to show. */
internal fun srdSearchNote(query: String, mineOnly: Boolean, srdCount: Int, more: Boolean, srdLoaded: Boolean): String? = when {
    mineOnly -> null
    query.isBlank() -> if (srdLoaded) "Type a name to search the SRD monsters too." else null
    more -> "Showing the first ${SrdMonsters.SRD_LIMIT} SRD matches. Keep typing to narrow them."
    srdCount == 0 && !srdLoaded -> "SRD monsters aren't available offline until they've been loaded once."
    else -> null
}

/**
 * Copies an SRD monster into the GM's library, so a fight or encounter can use it (and the tracker shows its stat
 * block). Returns the saved monster, or a message to show.
 */
internal suspend fun copySrdMonster(context: Context, m: SrdMonster): Pair<Monster?, String?> {
    val copy = SrdMonsters.toLibraryMonster(m)
    val (id, failed) = GmHttp(context).saveMonster(copy)
    return if (failed != null || id <= 0) null to (failed ?: "Couldn't add ${m.name}. Try again.") else copy.copy(id = id) to null
}
