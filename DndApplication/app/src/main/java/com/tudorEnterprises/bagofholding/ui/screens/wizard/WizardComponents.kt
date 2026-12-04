package com.tudorEnterprises.bagofholding.ui.screens.wizard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The look of the character creation wizard, from the design (#162): dark plum, gold accents and serif small-caps
 * headings. Kept here, not in the app theme, until the restyle task brings the rest of the app across.
 */
object WizardColors {
    val Background = Color(0xFF17111C)
    val Card = Color(0xFF241A2B)
    val CardSelected = Color(0xFF2E2133)
    val Border = Color(0xFF3B2D43)
    val Gold = Color(0xFFD9AE5B)
    val OnGold = Color(0xFF1E1508)
    val Text = Color(0xFFF2E9F4)
    val Muted = Color(0xFFB09DB7)
    val Warning = Color(0xFFF0A36B)
}

/** Serif small caps for headings (a stand-in for the design's Cinzel until the restyle adds the font). */
val WizardHeading = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = WizardColors.Text)

private val CardShape = RoundedCornerShape(12.dp)
private val ChipShape = RoundedCornerShape(50)

@Composable
fun WizardCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(CardShape)
            .background(if (selected) WizardColors.CardSelected else WizardColors.Card)
            .border(if (selected) 2.dp else 1.dp, if (selected) WizardColors.Gold else WizardColors.Border, CardShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.RadioButton, onClick = onClick) else Modifier)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
fun WizardChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val color = when {
        selected -> WizardColors.OnGold
        enabled -> WizardColors.Text
        else -> WizardColors.Muted.copy(alpha = 0.5f)
    }
    Box(
        modifier = Modifier
            .clip(ChipShape)
            .background(if (selected) WizardColors.Gold else WizardColors.Card)
            .border(1.dp, if (selected) WizardColors.Gold else WizardColors.Border, ChipShape)
            .clickable(enabled = enabled || selected, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, color = color, fontSize = 14.sp)
    }
}

/** A section heading in small caps, with a "2 of 2" count or a note on the right. */
@Composable
fun SectionHeader(title: String, trailing: String = "", trailingDone: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title.uppercase(), style = WizardHeading.copy(fontSize = 13.sp, color = WizardColors.Muted), modifier = Modifier.weight(1f))
        if (trailing.isNotEmpty()) {
            Text(trailing, color = if (trailingDone) WizardColors.Gold else WizardColors.Muted, fontSize = 13.sp)
        }
    }
}

/** A row of chips for picking [count] of [options] (key to label). Once [count] are picked, the rest are disabled. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipPicker(
    title: String,
    options: List<Pair<String, String>>,
    picked: List<String>,
    count: Int,
    unavailable: Set<String> = emptySet(),
    onChange: (List<String>) -> Unit,
) {
    val done = picked.size >= count
    SectionHeader(title, if (count == 1) (if (done) "Chosen" else "Choose 1") else "${picked.size} of $count", done)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            val selected = key in picked
            WizardChip(
                label = label,
                selected = selected,
                enabled = key !in unavailable && (!done || count == 1),
                onClick = { onChange(com.tudorEnterprises.bagofholding.wizard.WizardLogic.toggle(picked, key, count)) },
            )
        }
    }
}

/** A grid of option cards, [columns] to a row. */
@Composable
fun <T> CardGrid(items: List<T>, columns: Int, card: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { item -> card(item, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun StepProgress(current: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        repeat(total) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i <= current) WizardColors.Gold else WizardColors.Border)
            )
        }
    }
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, color: Color = WizardColors.Text) {
    Text(text, color = color, fontSize = 14.sp, modifier = modifier)
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, color = WizardColors.Muted, fontSize = 13.sp, modifier = modifier)
}

/** A label and value pair, e.g. "Saves   INT, WIS". */
@Composable
fun LabelledRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = WizardColors.Muted, fontSize = 13.sp, modifier = Modifier.width(96.dp))
        Text(value.ifEmpty { "None" }, color = WizardColors.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

/** A small stat tile for the review: a big value over a small caption. */
@Composable
fun StatTile(value: String, caption: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(CardShape)
            .background(WizardColors.Card)
            .border(1.dp, WizardColors.Border, CardShape)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = WizardHeading.copy(fontSize = 18.sp), textAlign = TextAlign.Center)
        Text(caption.uppercase(), color = WizardColors.Muted, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}
