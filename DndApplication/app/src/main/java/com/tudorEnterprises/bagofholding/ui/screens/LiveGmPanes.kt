package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ConditionTags
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.CombatantState
import com.tudorEnterprises.bagofholding.dataModels.EncounterGold
import com.tudorEnterprises.bagofholding.dataModels.EncounterState
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.components.EmptyState
import com.tudorEnterprises.bagofholding.ui.components.PrimaryButton
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.Inter
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/*
 * The GM's Loot and Roll initiative screens and the player's turn order, as the design canvas lays them out
 * (#176 sections 5-7).
 */

private val CardShape14 = RoundedCornerShape(14.dp)
private val RowShape = RoundedCornerShape(12.dp)
private val PillShape = RoundedCornerShape(50)

/** A small rounded choice: a name under a loot item, or who gets coins. */
@Composable
private fun NamePill(name: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(34.dp).clip(PillShape).background(if (on) AppColors.Gold else AppColors.Background)
            .border(1.dp, if (on) AppColors.GoldLight else AppColors.Outline, PillShape)
            .clickable(role = Role.Checkbox, onClick = onClick).semantics { selected = on }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) AppColors.OnGold else AppColors.Text, maxLines = 1) }
}

/** A short first name for a pill: "Sir Aldric" → "Aldric", "Thalia Brightwood" → "Thalia". */
private fun pillName(name: String): String {
    val words = name.split(' ').filter { it.isNotBlank() }
    return if (words.size > 1 && words[0].lowercase() in setOf("sir", "dame", "lady", "lord", "brother", "sister", "mother", "father")) words[1] else words.firstOrNull() ?: name
}

// ---------- loot ----------

/**
 * Loot: the party's coins, then each unassigned item with a pill per player (and Everyone). Pills only choose;
 * "Hand out loot" shows who gets what and gives it all at once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GmLootPane(
    title: String,
    loot: List<SessionItem>,
    attendees: List<Attendee>,
    partyGold: Int,
    onCoins: (gold: Int, characterIds: List<Int>, toPartyFund: Boolean, fromEncounterId: Int?) -> Unit,
    onHandOut: (Map<Int, Int>) -> Unit,
    modifier: Modifier = Modifier,
    encounterGold: List<EncounterGold> = emptyList(),
    onSkipGold: (encounterId: Int) -> Unit = {},
) {
    var assigned by remember { mutableStateOf(mapOf<Int, Int>()) }
    var confirming by remember { mutableStateOf(false) }
    // Items handed out leave the list; forget choices for them.
    val live = assigned.filterKeys { id -> loot.any { it.id == id } }
    Column(modifier) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GmSessionHeader(title, "Tap a name to give an item to that player", dot = null)
            // A finished fight's prepared gold fills the coins card in, split between everyone at the table; nothing is
            // given until the GM taps Give (#222). Several fights' gold comes one at a time.
            val waiting = encounterGold.firstOrNull()
            key(waiting?.encounterId) { CoinsCard(attendees, partyGold, onCoins, waiting, onSkipGold) }
            if (loot.isEmpty()) EmptyState("No unassigned items. Create items from the campaign's inventory.")
            loot.forEach { item ->
                Column(
                    Modifier.fillMaxWidth().clip(CardShape14).background(AppColors.Card).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(LiveSessionLogic.lootTitle(item), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, modifier = Modifier.weight(1f))
                        Text(LiveSessionLogic.categoryLabel(item.category), fontSize = 12.sp, color = AppColors.Muted)
                    }
                    val meta = LiveSessionLogic.lootMeta(item)
                    if (meta.isNotEmpty()) Text(meta, fontSize = 12.sp, color = AppColors.Muted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val choice = live[item.id]
                        attendees.forEach { a ->
                            NamePill(pillName(a.name), choice == a.characterId) {
                                assigned = if (choice == a.characterId) live - item.id else live + (item.id to a.characterId)
                            }
                        }
                        if (attendees.size > 1) NamePill("Everyone", choice == LiveSessionLogic.EVERYONE) {
                            assigned = if (choice == LiveSessionLogic.EVERYONE) live - item.id else live + (item.id to LiveSessionLogic.EVERYONE)
                        }
                    }
                }
            }
            if (loot.isNotEmpty()) Text("Everyone gives each player at the table their own copy. Players see new items straight away, and they go in tonight's recap.", fontSize = 12.sp, color = AppColors.Dim)
        }
        if (loot.isNotEmpty()) {
            Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp)) {
                GoldAction(LiveSessionLogic.handOutLabel(live.size, loot.size), { confirming = true }, enabled = live.isNotEmpty())
            }
        }
    }
    if (confirming) {
        GmSheet("Hand out loot", onDismiss = { confirming = false }) {
            val rows = attendees.map { a ->
                a to loot.filter { live[it.id] == a.characterId || live[it.id] == LiveSessionLogic.EVERYONE }.map { LiveSessionLogic.lootTitle(it) }
            }
            rows.forEach { (a, gets) ->
                Row(
                    Modifier.fillMaxWidth().clip(RowShape).background(AppColors.Background).padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(pillName(a.name), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.GoldLight, modifier = Modifier.width(72.dp))
                    Text(gets.joinToString(", ").ifEmpty { "Nothing this time" }, fontSize = 14.sp, lineHeight = 20.sp, color = if (gets.isEmpty()) AppColors.Dim else AppColors.Text, modifier = Modifier.weight(1f))
                }
            }
            val left = loot.count { it.id !in live }
            if (left > 0) {
                Text(
                    "$left ${if (left == 1) "item stays" else "items stay"} in the loot for later.", fontSize = 13.sp, lineHeight = 18.sp, color = AppColors.Warning,
                    modifier = Modifier.fillMaxWidth().clip(RowShape).background(AppColors.Danger).padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            PrimaryButton("Give to players", onClick = { confirming = false; onHandOut(live); assigned = emptyMap() })
        }
    }
}

/** Coins: what's in the party fund, an amount, and who gets it (split evenly, or into the fund). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoinsCard(
    attendees: List<Attendee>,
    partyGold: Int,
    onGive: (gold: Int, characterIds: List<Int>, toPartyFund: Boolean, fromEncounterId: Int?) -> Unit,
    fromFight: EncounterGold? = null,
    onSkip: (encounterId: Int) -> Unit = {},
) {
    var text by remember { mutableStateOf(fromFight?.gold?.toString().orEmpty()) }
    var chosen by remember { mutableStateOf(if (fromFight != null) attendees.map { it.characterId }.toSet() else setOf()) }
    var toFund by remember { mutableStateOf(true) }
    val gold = text.toIntOrNull() ?: 0
    val everyone = attendees.isNotEmpty() && attendees.all { it.characterId in chosen }
    val names = attendees.filter { it.characterId in chosen }.map { it.name }
    Column(
        Modifier.fillMaxWidth().clip(CardShape14).background(AppColors.Card).border(1.dp, AppColors.Border, CardShape14).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("COINS", style = LabelStyle)
                Text("$partyGold gp", fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = AppColors.GoldLight)
                Text("In the party fund", fontSize = 12.sp, color = AppColors.Muted)
            }
            OutlineAction(
                "Split evenly", { chosen = if (everyone) emptySet() else attendees.map { it.characterId }.toSet(); if (!everyone) toFund = false },
                color = if (everyone) AppColors.OnGold else AppColors.GoldLight, border = AppColors.Gold, background = if (everyone) AppColors.Gold else AppColors.CardSelected,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() }.take(7) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = AppColors.Text),
                cursorBrush = SolidColor(AppColors.GoldLight),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.Field)
                    .border(1.dp, AppColors.Outline, RoundedCornerShape(10.dp)).semantics { contentDescription = "Gold pieces to give" },
                decorationBox = { inner ->
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text("Gold pieces", fontSize = 15.sp, color = AppColors.Dim)
                        inner()
                    }
                },
            )
            OutlineAction(
                "Give $gold gp",
                { onGive(gold, attendees.filter { it.characterId in chosen }.map { it.characterId }, toFund, fromFight?.encounterId); text = "" },
                color = AppColors.GoldLight, border = AppColors.Gold,
                enabled = gold in 1..1_000_000 && (chosen.isNotEmpty() || toFund),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            attendees.forEach { a ->
                val on = a.characterId in chosen
                NamePill(pillName(a.name), on) { chosen = if (on) chosen - a.characterId else chosen + a.characterId }
            }
            NamePill("Party fund", toFund) { toFund = !toFund }
        }
        Text(LiveSessionLogic.coinSplitText(gold, names, toFund), fontSize = 12.sp, color = AppColors.Muted)
        fromFight?.let { fight ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(LiveSessionLogic.encounterGoldLine(fight), fontSize = 13.sp, color = AppColors.GoldLight, modifier = Modifier.weight(1f))
                OutlineAction("Skip", { onSkip(fight.encounterId) }, color = AppColors.Muted, border = AppColors.Outline)
            }
        }
    }
}

// ---------- rolling initiative ----------

/**
 * Rolling initiative: players' rolls as they come in from their phones (the GM can type one in for someone
 * waiting), the monsters with average or rolled HP, rolling for them, and starting round 1.
 */
@Composable
internal fun GmInitiativePane(
    fight: EncounterState,
    rollHp: Boolean,
    subtitle: String,
    onRollHp: (Boolean) -> Unit,
    onSetInitiative: (CombatantState, Int) -> Unit,
    onRollForMonsters: () -> Unit,
    onBegin: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val all = fight.combatants.orEmpty()
    val players = all.filter { !it.isMonster }
    val monsters = all.filter { it.isMonster }
    val waiting = players.filter { it.initiative == null }
    val monstersRolled = monsters.all { it.initiative != null }
    Column(modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GmSessionHeader("Roll initiative", subtitle, dot = null) { CombatHeaderActions(onAdd = onAdd, onEnd = null) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PLAYERS · ${players.size - waiting.size} OF ${players.size} ROLLED", style = LabelStyle)
            players.forEach { c -> PlayerInitiativeRow(c) { onSetInitiative(c, it) } }
            if (monsters.isNotEmpty()) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("MONSTERS · HP", style = LabelStyle, modifier = Modifier.weight(1f))
                    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(AppColors.Field).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Average" to false, "Rolled" to true).forEach { (label, value) ->
                            val on = rollHp == value
                            Box(
                                Modifier.height(34.dp).clip(RoundedCornerShape(8.dp)).background(if (on) AppColors.CardSelected else Color.Transparent)
                                    .clickable(role = Role.RadioButton, onClick = { onRollHp(value) }).semantics { selected = on }.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) AppColors.GoldLight else AppColors.Text) }
                        }
                    }
                }
                monsters.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RowShape).background(AppColors.Card).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(c.realName ?: c.name, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                            val hurt = c.maxHp > 0 && c.hp in 1 until c.maxHp
                            Text(LiveSessionLogic.initiativeHpLine(c, rollHp), fontSize = 12.sp, lineHeight = 15.sp, color = if (hurt) AppColors.GoldLight else AppColors.Muted)
                        }
                        Text(LiveSessionLogic.initBonusText(c.initiativeBonus), fontSize = 12.sp, color = AppColors.Muted)
                        Text(
                            c.initiative?.toString() ?: "—", fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 20.sp,
                            color = if (c.initiative != null) AppColors.GoldLight else AppColors.Dim, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp),
                        )
                    }
                }
                OutlineAction(
                    if (monstersRolled) "Roll for monsters again" else "Roll for monsters", onRollForMonsters, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    color = AppColors.GoldLight, border = AppColors.Gold, fontSize = 15,
                )
            }
        }
        val start = when {
            !monstersRolled -> "Roll for the monsters first"
            waiting.isEmpty() -> "Start round 1"
            else -> "Start round 1 · ${waiting.joinToString(", ") { it.name.substringBefore(' ') }} ${if (waiting.size == 1) "goes" else "go"} last"
        }
        GoldAction(start, onBegin, enabled = monstersRolled)
    }
}

/** A player while rolling: their roll in big gold numbers, or a box for the GM to type one in. */
@Composable
private fun PlayerInitiativeRow(c: CombatantState, onSet: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RowShape).background(AppColors.Card).padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.name, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (c.initiative != null) "Rolled on their phone" else "Waiting for their roll…",
                fontSize = 12.sp, lineHeight = 15.sp, color = if (c.initiative != null) AppColors.Healthy else AppColors.GoldLight,
            )
        }
        val rolled = c.initiative
        if (rolled != null) {
            Text(rolled.toString(), fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, color = AppColors.GoldLight, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp))
        } else {
            var text by remember(c.id) { mutableStateOf("") }
            BasicTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = AppColors.GoldLight, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(AppColors.GoldLight),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { text.toIntOrNull()?.let(onSet) }),
                modifier = Modifier.size(width = 56.dp, height = 44.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.Field)
                    .border(1.dp, AppColors.Outline, RoundedCornerShape(10.dp)).semantics { contentDescription = "Initiative for ${c.name}" },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.Center) {
                        if (text.isEmpty()) Text("—", fontSize = 18.sp, color = AppColors.Dim)
                        inner()
                    }
                },
            )
            OutlineAction("Set", { text.toIntOrNull()?.let(onSet) }, enabled = text.toIntOrNull() != null)
        }
    }
}

// ---------- the player's turn order ----------

/** The player's view of a fight: a banner saying whose turn it is and when theirs comes, then the turn order with their own row tagged. */
@Composable
internal fun PlayerTurnOrder(encounter: EncounterState, characterId: Int, modifier: Modifier = Modifier, showTurnNote: Boolean = true) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LiveSessionLogic.playerTurnBanner(encounter, characterId)?.let { banner ->
            val (fill, edge) = when (banner.kind) {
                LiveSessionLogic.BannerKind.Mine -> AppColors.CardSelected to AppColors.Gold
                LiveSessionLogic.BannerKind.Next -> AppColors.Info to AppColors.InfoBright
                LiveSessionLogic.BannerKind.Other -> AppColors.Card to AppColors.Border
            }
            Column(
                Modifier.fillMaxWidth().clip(CardShape14).background(fill).border(1.dp, edge, CardShape14).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(banner.label.uppercase(), style = LabelStyle.copy(color = AppColors.Muted))
                Text(banner.title, fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = AppColors.GoldLight)
            }
        }
        encounter.combatants.orEmpty().forEach { c ->
            val isTurn = encounter.isFighting && c.id == encounter.currentCombatantId
            val out = c.isOut
            Row(
                Modifier.fillMaxWidth().clip(RowShape).background(if (isTurn) AppColors.CardSelected else AppColors.Card)
                    .border(1.dp, if (isTurn) AppColors.Gold else Color.Transparent, RowShape).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)).background(AppColors.Field), contentAlignment = Alignment.Center) {
                    Text(c.initiative?.toString() ?: "–", fontFamily = Cinzel, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = AppColors.GoldLight)
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            c.name, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = if (out) AppColors.Dim else AppColors.Text,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                            textDecoration = if (out) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                        )
                        if (c.characterId == characterId) {
                            Text("You", fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.OnGold,
                                modifier = Modifier.clip(PillShape).background(AppColors.Gold).padding(horizontal = 8.dp, vertical = 1.dp))
                        }
                    }
                    val status = LiveSessionLogic.playerRowStatus(c)
                    if (LiveSessionLogic.showsConditionTags(c)) {
                        ConditionTags(c.conditions, Modifier.padding(top = 4.dp), rounds = c.conditionRounds, color = if (c.isMonster) AppColors.Warning else AppColors.InfoText)
                    } else Text(
                        status, fontSize = 12.sp, lineHeight = 15.sp,
                        color = when {
                            status == "No conditions" || out -> AppColors.Dim
                            c.isMonster || status == "Down" -> AppColors.Warning
                            else -> AppColors.InfoText
                        },
                    )
                }
                Text(LiveSessionLogic.playerRowRight(c), fontSize = 13.sp, color = AppColors.Muted)
            }
        }
        if (encounter.isFighting && showTurnNote) {
            Spacer(Modifier.height(4.dp))
            Text("The GM moves to the next turn.", fontSize = 13.sp, color = AppColors.Dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}
