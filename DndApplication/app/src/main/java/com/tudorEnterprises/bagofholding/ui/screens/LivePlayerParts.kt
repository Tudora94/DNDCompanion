package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ConditionRulesLink
import com.tudorEnterprises.bagofholding.ui.components.ConditionTags
import com.tudorEnterprises.bagofholding.objects.DiceLogic
import com.tudorEnterprises.bagofholding.ui.components.RollModeRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.dataModels.Attendee
import com.tudorEnterprises.bagofholding.dataModels.RollRequestState
import com.tudorEnterprises.bagofholding.dataModels.RollResultState
import com.tudorEnterprises.bagofholding.dataModels.SessionItem
import com.tudorEnterprises.bagofholding.objects.LiveSessionLogic
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle
import kotlin.random.Random

// The player's live session page, as the design canvas draws it.

private val Card16 = RoundedCornerShape(16.dp)
private val Round14 = RoundedCornerShape(14.dp)
private val Round12 = RoundedCornerShape(12.dp)
private val Round10 = RoundedCornerShape(10.dp)

/** A rounded card with a coloured fill and edge. */
@Composable
private fun LiveBlock(fill: Color, edge: Color?, modifier: Modifier = Modifier, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(Card16).background(fill)
            .then(if (edge != null) Modifier.border(1.dp, edge, Card16) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/** The small spaced capitals over each part of the page: "HIT POINTS", "THE PARTY". */
@Composable
internal fun LiveLabel(text: String, color: Color = AppColors.Muted, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = LabelStyle.copy(color = color), modifier = modifier)
}

/** The gold note at the top of the page while the app can't reach the server. */
@Composable
internal fun ReconnectingNote(text: String) {
    Column(
        Modifier.fillMaxWidth().clip(Round12).background(AppColors.GoldDim).border(1.dp, AppColors.GoldLight, Round12).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Reconnecting…", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
        Text(text, fontSize = 13.sp, color = AppColors.Muted)
    }
}

/** A 52dp outlined button, the canvas's size for buttons on this page. */
@Composable
private fun LiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AppColors.GoldLight,
    edge: Color = AppColors.Gold,
    fill: Color = Color.Transparent,
    height: Dp = 52.dp,
    shape: RoundedCornerShape = Round12,
    enabled: Boolean = true,
    description: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        border = BorderStroke(1.dp, if (enabled) edge else AppColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = fill, contentColor = color, disabledContainerColor = AppColors.Card, disabledContentColor = AppColors.Dim),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = modifier.height(height).then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/** The GM asked this character for a roll: type what real dice showed or roll here, then send. The player never sees the DC. */
@Composable
internal fun RollRequestCard(request: RollRequestState, mine: RollResultState, onSend: (Int) -> Unit, onOk: () -> Unit) {
    LiveBlock(AppColors.CardSelected, AppColors.Gold) {
        LiveLabel("The GM asks for a roll", AppColors.GoldLight)
        Text(LiveSessionLogic.rollName(request.kind, request.ability), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = AppColors.Text)
        val total = mine.total
        if (total == null) {
            val bonus = LiveSessionLogic.signed(mine.bonus).replace(" ", "")
            val what = LiveSessionLogic.abilityName(request.ability) + if (request.kind == 2) " save" else ""
            Text("d20 + your $what ($bonus). Use real dice or roll here.", fontSize = 14.sp, color = AppColors.Muted)
            // A fresh box for each request, so last time's total isn't left in it.
            key(request.id) { RollAndSend(mine.bonus, onSend) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    buildAnnotatedString {
                        append("You sent ")
                        withStyle(SpanStyle(fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AppColors.GoldLight)) { append(total.toString()) }
                        append(". The GM has it.")
                    },
                    fontSize = 14.sp, color = AppColors.Text, modifier = Modifier.weight(1f),
                )
                LiveButton("OK", onOk, color = AppColors.Text, edge = AppColors.Outline, height = 40.dp, shape = Round10)
            }
        }
    }
}

/** The GM called a short rest (#135): Hit Dice left, and Spend Hit Dice (which opens the short rest sheet). */
@Composable
internal fun ShortRestPromptCard(me: Attendee, onSpend: () -> Unit) {
    val left = (me.level - me.hitDiceSpent).coerceIn(0, me.level)
    LiveBlock(AppColors.CardSelected, AppColors.Gold) {
        LiveLabel("Short rest", AppColors.GoldLight)
        Text(
            when {
                left == 0 -> "You have no Hit Dice left. A long rest gives them back."
                me.maxHp > 0 && me.currentHp >= me.maxHp -> "You're at full HP. Hit Dice left: $left of ${me.level} (d${me.hitDie})."
                else -> "Spend Hit Dice to heal: roll d${me.hitDie} for each and enter the total. You have $left of ${me.level} left."
            },
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.Text,
        )
        if (left > 0 && (me.maxHp == 0 || me.currentHp < me.maxHp)) {
            LiveButton("Spend Hit Dice", onSpend, color = AppColors.GoldLight, edge = AppColors.Gold, height = 44.dp, shape = Round10)
        }
    }
}

/** Total field, "Roll d20+4" and Send on one row; [bonus] is added when rolling here. */
@Composable
private fun RollAndSend(bonus: Int, onSend: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    var rolled by remember { mutableStateOf<DiceLogic.Roll?>(null) }
    var mode by remember { mutableStateOf(DiceLogic.Mode.Normal) }
    val total = text.toIntOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RollModeRow(mode, { mode = it }, height = 36.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() || it == '-' }.take(3); rolled = null },
                singleLine = true,
                textStyle = TextStyle(fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = AppColors.GoldLight, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(AppColors.GoldLight),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).height(52.dp).clip(Round12).background(AppColors.Field)
                    .border(1.dp, AppColors.Outline, Round12).semantics { contentDescription = "Your total" },
                decorationBox = { inner ->
                    Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        if (text.isEmpty()) Text("Total", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = AppColors.Dim)
                        inner()
                    }
                },
            )
            LiveButton("Roll d20" + if (bonus != 0) LiveSessionLogic.signed(bonus).replace(" ", "") else "", {
                val r = DiceLogic.d20(mode, bonus)
                rolled = r
                text = r.total.toString()
            })
            LiveButton(
                "Send", { total?.let(onSend) },
                enabled = total != null, color = AppColors.OnGold, edge = AppColors.GoldLight, fill = AppColors.Gold,
            )
        }
        rolled?.let { Text(it.summary + ".", fontSize = 13.sp, color = AppColors.Muted) }
    }
}

/** At 0 HP: death saves until they're stable, dead, or healed. Type what real dice showed, or roll here. */
@Composable
internal fun DeathSaveCard(me: Attendee, lastRoll: Int?, onRoll: (Int) -> Unit) {
    val down = LiveSessionLogic.downState(me.deathSuccesses, me.deathFailures)
    LiveBlock(AppColors.Danger, AppColors.Warning) {
        LiveLabel(
            when (down) {
                LiveSessionLogic.DownState.DEAD -> "You have died"
                LiveSessionLogic.DownState.STABLE -> "Stable"
                LiveSessionLogic.DownState.DYING -> "You're down"
            },
            AppColors.Warning,
        )
        Text(
            when (down) {
                LiveSessionLogic.DownState.DEAD -> "Talk to your GM about what happens next."
                LiveSessionLogic.DownState.STABLE -> "You're stable at 0 HP. Any healing brings you back up."
                LiveSessionLogic.DownState.DYING -> "Roll a death save on your turn: 10 or higher is a success. Any healing brings you back up."
            },
            fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.OnDanger,
        )
        Row(Modifier.semantics(mergeDescendants = true) {
            contentDescription = "${me.deathSuccesses} successes, ${me.deathFailures} failures"
        }) {
            SavePips("Successes", me.deathSuccesses, AppColors.Healthy, Modifier.weight(1f))
            SavePips("Failures", me.deathFailures, AppColors.Warning, Modifier.weight(1f))
        }
        lastRoll?.let { Text(LiveSessionLogic.deathSaveText(it), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.OnDanger) }
        if (down == LiveSessionLogic.DownState.DYING) {
            var text by remember { mutableStateOf("") }
            val typed = text.toIntOrNull()?.takeIf { it in 1..20 }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(2) },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = AppColors.OnDanger, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(AppColors.OnDanger),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp).height(52.dp).clip(Round14).background(AppColors.Field)
                        .border(1.dp, AppColors.Warning, Round14).semantics { contentDescription = "Your d20" },
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (text.isEmpty()) Text("d20", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = AppColors.Dim)
                            inner()
                        }
                    },
                )
                // Once something is typed the button sends it, and only a 1 to 20 can be sent.
                if (text.isNotEmpty()) {
                    LiveButton(
                        if (typed != null) "Send $typed" else "Type 1 to 20", { typed?.let { onRoll(it); text = "" } }, Modifier.weight(1f),
                        enabled = typed != null, color = AppColors.OnDanger, edge = AppColors.Warning, fill = AppColors.Danger, shape = Round14,
                    )
                } else {
                    LiveButton("Roll death save", { onRoll(Random.nextInt(1, 21)) }, Modifier.weight(1f), color = AppColors.OnDanger, edge = AppColors.Warning, fill = AppColors.Danger, shape = Round14)
                }
            }
        }
    }
}

@Composable
private fun SavePips(label: String, count: Int, colour: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 12.sp, color = AppColors.OnDanger)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { i ->
                Box(Modifier.size(22.dp).clip(CircleShape).background(if (i < count) colour else Color.Transparent).border(2.dp, colour, CircleShape))
            }
        }
    }
}

/** The player's own character: name, HP with − and +, and the conditions they can switch on and off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MyCharacterCard(
    me: Attendee,
    conditionRounds: Map<String, Int>,
    onHp: (Int) -> Unit,
    onCondition: (String, Boolean) -> Unit,
) {
    LiveBlock(AppColors.Card, AppColors.Border, gap = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LetterSquare(me.name, 44.dp, 20)
            Column(Modifier.weight(1f)) {
                Text(me.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
                Text(
                    listOf("Level ${me.level} ${me.className.orEmpty()}".trim(), "AC ${me.armorClass}").joinToString(" · "),
                    fontSize = 13.sp, color = AppColors.Muted,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LiveLabel("Hit points")
            val colour = hpColor(me.currentHp, me.maxHp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HpSquare("−", "Lose 1 hit point", AppColors.Warning) { onHp(-1) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    Text(me.currentHp.toString(), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = colour)
                    Text(" / ${me.maxHp}", fontSize = 18.sp, color = AppColors.Dim, modifier = Modifier.padding(bottom = 6.dp))
                }
                HpSquare("+", "Gain 1 hit point", AppColors.Healthy) { onHp(1) }
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(AppColors.Field)) {
                Box(Modifier.fillMaxWidth(LiveSessionLogic.hpFraction(me.currentHp, me.maxHp)).fillMaxHeight().background(colour))
            }
            if (me.tempHp > 0) Text("+${me.tempHp} temporary", fontSize = 13.sp, color = AppColors.InfoText, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LiveLabel("Conditions")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val current = me.conditions.orEmpty()
                STANDARD_CONDITIONS.forEach { c ->
                    val on = current.any { it.equals(c, ignoreCase = true) }
                    val left = conditionRounds.entries.firstOrNull { it.key.equals(c, ignoreCase = true) }?.value ?: 0
                    ConditionToggle(if (on && left > 0) "$c ($left)" else c, on) { onCondition(c, !on) }
                }
            }
            ConditionRulesLink()
        }
    }
}

/** A 52dp square "−" or "+" beside the HP. */
@Composable
private fun HpSquare(symbol: String, description: String, colour: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(Round14).background(AppColors.Background).border(1.dp, AppColors.Border, Round14)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 26.sp, color = colour)
    }
}

/** A condition the player can switch on or off; blue while it's on. */
@Composable
private fun ConditionToggle(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.heightIn(min = 36.dp).clip(shape).background(if (on) AppColors.Info else Color.Transparent)
            .border(1.dp, if (on) AppColors.InfoBright else AppColors.Border, shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { stateDescription = if (on) "On" else "Off" }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) AppColors.InfoText else AppColors.Muted)
    }
}

/** The first letter of a name on a raised square, standing in for a portrait. */
@Composable
private fun LetterSquare(name: String, size: Dp, fontSize: Int) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(if (size >= 44.dp) 12.dp else 10.dp)).background(AppColors.CardRaised),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.trim().firstOrNull()?.uppercase() ?: "?", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = fontSize.sp, color = AppColors.GoldLight)
    }
}

/** Someone else at the table: their initial, name, conditions (or how they're doing at 0 HP) and HP. */
@Composable
internal fun PartyRow(attendee: Attendee) {
    val (status, statusColour) = when {
        attendee.isDown -> when (LiveSessionLogic.downState(attendee.deathSuccesses, attendee.deathFailures)) {
            LiveSessionLogic.DownState.DEAD -> "Dead" to AppColors.Warning
            LiveSessionLogic.DownState.STABLE -> "Down · stable" to AppColors.Warning
            LiveSessionLogic.DownState.DYING -> "Down · making death saves" to AppColors.Warning
        }
        !attendee.conditions.isNullOrEmpty() -> attendee.conditions.joinToString(", ") to AppColors.Warning
        !attendee.online -> "Offline · catches up when back" to AppColors.Dim
        else -> "No conditions" to AppColors.Dim
    }
    Row(
        Modifier.fillMaxWidth().clip(Round12).background(AppColors.Card).padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LetterSquare(attendee.name, 36.dp, 16)
        Column(Modifier.weight(1f)) {
            Text(attendee.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!attendee.isDown && !attendee.conditions.isNullOrEmpty()) {
                ConditionTags(attendee.conditions, Modifier.padding(top = 4.dp))
            } else {
                Text(status, fontSize = 12.sp, color = statusColour, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            "${attendee.currentHp} / ${attendee.maxHp}" + if (attendee.tempHp > 0) " +${attendee.tempHp}" else "",
            fontSize = 13.sp, color = AppColors.Muted, maxLines = 1,
        )
    }
}

/** One of the player's items: tap to open it; Use when it has charges or is a consumable; Give to someone at the table. */
@Composable
internal fun HeldItemRow(item: SessionItem, canGive: Boolean, onOpen: () -> Unit, onUse: () -> Unit, onGive: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Round12).background(AppColors.Card).padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            Modifier.weight(1f).heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onOpen).padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Text)
            Text(
                listOf(ItemType.fromValue(item.itemType).label, LiveSessionLogic.itemBadge(item)).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 12.sp, color = AppColors.Muted,
            )
        }
        if (LiveSessionLogic.canUse(item)) {
            LiveButton("Use", onUse, height = 40.dp, shape = Round10, description = "Use ${item.name}")
        }
        if (canGive) {
            LiveButton("Give", onGive, color = AppColors.Text, edge = AppColors.Border, height = 40.dp, shape = Round10, description = "Give ${item.name} to another player")
        }
    }
}

/** "Secret revealed · Lantern of the Drowned": what the GM just showed or handed over, one at a time. */
@Composable
internal fun NoticeCard(kind: String, title: String, body: String, onGotIt: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AppColors.Card).border(1.dp, AppColors.Gold, RoundedCornerShape(20.dp))
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            kind.uppercase(),
            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = AppColors.InfoText,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(AppColors.Info).border(1.dp, AppColors.InfoBright, RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
        Text(title, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = AppColors.GoldLight)
        if (body.isNotBlank()) Text(body, fontSize = 15.sp, lineHeight = 23.sp, color = AppColors.Text)
        LiveButton("Got it", onGotIt, Modifier.fillMaxWidth(), color = AppColors.OnGold, edge = AppColors.GoldLight, fill = AppColors.Gold, shape = Round14)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Live session · player parts")
@Composable
internal fun LivePlayerPartsPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ReconnectingNote("What you see may be out of date.")
            MyCharacterCard(Attendee(2, 6, "Thalia Brightwood", "Wizard", 7, 38, 52, 0, 13, listOf("Blessed")), emptyMap(), {}, { _, _ -> })
            PartyRow(Attendee(1, 7, "Sir Aldric Vane", "Paladin", 7, 61, 68, 0, 18, listOf("Blessed")))
            HeldItemRow(SessionItem(1, "Potion of Healing", itemType = 0), canGive = true, onOpen = {}, onUse = {}, onGive = {})
            NoticeCard("Secret revealed", "Lantern of the Drowned", "Whoever carries it hears the drowned priest whisper at night.") {}
        }
    }
}
