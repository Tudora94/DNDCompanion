package com.tudorEnterprises.bagofholding.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.CardShape
import com.tudorEnterprises.bagofholding.ui.components.InitialTile
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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

/** One entry in the monster list: an NPC, one of the GM's monsters or an SRD monster, with its Add button. */
internal data class MonsterChoice(
    val key: String,
    val title: String,
    val detail: String,
    /** "NPC", "Yours" or "SRD". */
    val tag: String,
    val action: String = "Add",
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * The list of monsters to pick from (#134): one container holding a card per NPC or monster, like GM tools. It
 * scrolls inside itself, at most about half the screen tall, so the search and the rest of the form stay in view.
 */
@Composable
internal fun MonsterChoiceList(choices: List<MonsterChoice>, emptyText: String, footnote: String? = null) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp.coerceAtLeast(240.dp)
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(AppColors.Field).border(1.dp, AppColors.Border, CardShape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MONSTERS", style = HeadingStyle.copy(fontSize = 14.sp), color = AppColors.GoldLight, modifier = Modifier.weight(1f))
            MutedText(if (choices.size == 1) "1 found" else "${choices.size} found")
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (choices.isEmpty()) MutedText(emptyText, Modifier.padding(vertical = 8.dp))
            choices.forEach { c -> key(c.key) { MonsterChoiceCard(c) } }
        }
        footnote?.let { MutedText(it) }
    }
}

@Composable
private fun MonsterChoiceCard(c: MonsterChoice) {
    AppCard(Modifier.fillMaxWidth(), onClick = if (c.enabled) c.onClick else null, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InitialTile(c.title, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(c.title, color = AppColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                MutedText(c.detail)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(c.tag, color = if (c.tag == "SRD") AppColors.Muted else AppColors.GoldLight, fontSize = 12.sp)
                Text(c.action, color = if (c.enabled) AppColors.Gold else AppColors.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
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
