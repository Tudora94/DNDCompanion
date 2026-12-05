package com.tudorEnterprises.bagofholding.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.objects.DiceLogic
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.ui.navigation.PlayerBottomNav
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/** What's on the tray, kept for this run of the app so switching tabs doesn't clear it. One tray per character. */
private object DiceTray {
    var characterId by mutableStateOf<Int?>(null)
    var sides by mutableStateOf(20)
    var mode by mutableStateOf(DiceLogic.Mode.Normal)
    var modifier by mutableStateOf(0)
    var history by mutableStateOf(emptyList<DiceLogic.Roll>())

    fun forCharacter(id: Int) {
        if (characterId == id) return
        characterId = id
        sides = 20
        mode = DiceLogic.Mode.Normal
        modifier = 0
        history = emptyList()
    }
}

/**
 * The player's dice tray, as the design canvas has it: pick a die, Normal / Advantage / Disadvantage for a d20,
 * a modifier, and Roll. The last three rolls stay underneath. Rolls stay on the phone; nothing goes to the GM.
 */
@Composable
fun DiceScreen(navController: NavController, characterId: Int, characterName: String) {
    remember(characterId) { DiceTray.forCharacter(characterId); true }
    DndApplicationTheme {
        Scaffold(bottomBar = { PlayerBottomNav(navController, PlayerTab.Dice, characterId = characterId) }) { innerPadding ->
            DiceTrayView(
                characterName = characterName,
                sides = DiceTray.sides,
                mode = DiceTray.mode,
                modifierValue = DiceTray.modifier,
                history = DiceTray.history,
                modifier = Modifier.padding(innerPadding),
                onSides = { DiceTray.sides = it },
                onMode = { DiceTray.mode = it },
                onModifier = { DiceTray.modifier = it.coerceIn(-20, 30) },
                onRoll = {
                    DiceTray.history = DiceLogic.remember(DiceTray.history, DiceLogic.roll(DiceTray.sides, DiceTray.mode, DiceTray.modifier))
                },
            )
        }
    }
}

@Composable
internal fun DiceTrayView(
    characterName: String,
    sides: Int,
    mode: DiceLogic.Mode,
    modifierValue: Int,
    history: List<DiceLogic.Roll>,
    modifier: Modifier = Modifier,
    onSides: (Int) -> Unit,
    onMode: (DiceLogic.Mode) -> Unit,
    onModifier: (Int) -> Unit,
    onRoll: () -> Unit,
) {
    val last = history.firstOrNull()
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Dice Tray", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 1.3.sp, color = AppColors.GoldLight, modifier = Modifier.weight(1f))
            Text(characterName, fontSize = 13.sp, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        DieFace(last)

        // Normal / Advantage / Disadvantage.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Field).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DiceLogic.Mode.entries.forEach { m ->
                val on = m == mode
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (on) AppColors.CardSelected else Color.Transparent)
                        .semantics { selected = on }
                        .clickable(role = Role.Tab) { onMode(m) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(m.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) AppColors.GoldLight else AppColors.Muted)
                }
            }
        }

        // The dice, four to a row.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DiceLogic.SIDES.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { n ->
                        val on = n == sides
                        val shape = RoundedCornerShape(12.dp)
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(shape)
                                .background(if (on) AppColors.CardSelected else AppColors.Card)
                                .border(1.dp, if (on) AppColors.Gold else AppColors.Border, shape)
                                .semantics { selected = on }
                                .clickable(role = Role.RadioButton) { onSides(n) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("d$n", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (on) AppColors.GoldLight else AppColors.Text)
                        }
                    }
                    repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("MODIFIER", style = LabelStyle.copy(color = AppColors.Muted), modifier = Modifier.weight(1f))
            StepButton("−", "Lower modifier") { onModifier(modifierValue - 1) }
            Text(
                DiceLogic.signed(modifierValue), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = AppColors.Text,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(48.dp),
            )
            StepButton("+", "Raise modifier") { onModifier(modifierValue + 1) }
        }

        GoldAction("Roll d$sides", onRoll)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("RECENT", style = LabelStyle.copy(color = AppColors.Muted))
            if (history.isEmpty()) Text("Your rolls show here.", fontSize = 14.sp, color = AppColors.Dim)
            history.forEach { r ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(AppColors.Card).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(r.label, fontSize = 14.sp, color = AppColors.Muted, modifier = Modifier.weight(1f))
                    Text(r.total.toString(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                }
            }
        }
    }
}

/** The big d20 outline with the last total in it, gold, or candle on a natural 20 and ember on a natural 1. */
@Composable
private fun DieFace(last: DiceLogic.Roll?) {
    val ring = when (last?.crit) {
        DiceLogic.Crit.Natural20 -> AppColors.Hurt
        DiceLogic.Crit.Natural1 -> AppColors.Ember
        else -> AppColors.Gold
    }
    val die = remember(ring) { d20Outline(ring) }
    Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
        Image(rememberVectorPainter(die), contentDescription = null, modifier = Modifier.size(width = 182.dp, height = 190.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 18.dp).semantics(mergeDescendants = true) {
                contentDescription = if (last == null) "Nothing rolled yet" else "Rolled ${last.total}: ${last.breakdown}"
            },
        ) {
            Text(last?.total?.toString() ?: "–", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 54.sp, lineHeight = 56.sp, color = ring)
            Text(last?.breakdown ?: "Pick a die and roll", fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** The canvas's d20: a hexagon with the facets drawn in. */
private fun d20Outline(ring: Color): ImageVector =
    ImageVector.Builder("D20", 182.dp, 190.dp, 220f, 230f).apply {
        addPath(addPathNodes("M110 6 206 60v110l-96 54-96-54V60z"), fill = SolidColor(AppColors.Card), stroke = SolidColor(ring), strokeLineWidth = 3f, strokeLineJoin = StrokeJoin.Round)
        addPath(addPathNodes("M110 6 60 150h100z M14 60l46 90M206 60l-46 90M60 150l50 74 50-74"), stroke = SolidColor(AppColors.Border), strokeLineWidth = 1.5f, strokeLineJoin = StrokeJoin.Round)
    }.build()

@Composable
private fun StepButton(text: String, description: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AppColors.Outline),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = AppColors.Card, contentColor = AppColors.Text),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(44.dp).semantics { contentDescription = description },
    ) {
        Text(text, fontSize = 20.sp)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, widthDp = 390, heightDp = 772, name = "Dice tray")
@Composable
internal fun DiceTrayPreview() {
    DndApplicationTheme {
        DiceTrayView(
            characterName = "Thalia Brightwood",
            sides = 20,
            mode = DiceLogic.Mode.Normal,
            modifierValue = 7,
            history = listOf(
                DiceLogic.Roll(20, DiceLogic.Mode.Normal, 7, listOf(12), 12),
                DiceLogic.Roll(10, DiceLogic.Mode.Normal, 0, listOf(13), 13),
            ),
            onSides = {}, onMode = {}, onModifier = {}, onRoll = {},
        )
    }
}
