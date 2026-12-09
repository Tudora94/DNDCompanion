package com.tudorEnterprises.bagofholding.ui.components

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/*
 * Shared building blocks for every screen (#170), first made for the character creation wizard (#162):
 * plum cards with a thin border, gold for the main action and for what's selected, Cinzel headings.
 */

val CardShape = RoundedCornerShape(14.dp)
val ChipShape = RoundedCornerShape(50)

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    role: Role = Role.RadioButton,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(CardShape)
            .background(if (selected) AppColors.CardSelected else AppColors.Card)
            .border(if (selected) 2.dp else 1.dp, if (selected) AppColors.Gold else AppColors.Border, CardShape)
            .then(if (onClick != null) Modifier.clickable(role = role, onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
fun AppChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val color = when {
        selected -> AppColors.GoldLight
        enabled -> AppColors.Text
        else -> AppColors.Muted.copy(alpha = 0.5f)
    }
    Box(
        modifier = Modifier
            .clip(ChipShape)
            .background(if (selected) AppColors.CardSelected else AppColors.Card)
            .border(1.dp, if (selected) AppColors.Gold else AppColors.Border, ChipShape)
            .clickable(enabled = enabled || selected, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
        Text(title.uppercase(), style = LabelStyle, modifier = Modifier.weight(1f))
        if (trailing.isNotEmpty()) {
            Text(trailing, color = if (trailingDone) AppColors.Gold else AppColors.Muted, fontSize = 13.sp)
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
            AppChip(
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
fun BodyText(text: String, modifier: Modifier = Modifier, color: Color = AppColors.Text) {
    Text(text, color = color, fontSize = 14.sp, modifier = modifier)
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, color = AppColors.Muted, fontSize = 13.sp, modifier = modifier)
}

/** A label and value pair, e.g. "Saves   INT, WIS". */
@Composable
fun LabelledRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, color = AppColors.Muted, fontSize = 13.sp, modifier = Modifier.width(96.dp))
        Text(value.ifEmpty { "None" }, color = AppColors.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

/** A small stat tile: a big value over a small caption, with an optional [detail] line (e.g. the score under a modifier). */
@Composable
fun StatTile(value: String, caption: String, modifier: Modifier = Modifier, detail: String? = null) {
    Column(
        modifier = modifier
            .clip(CardShape)
            .background(AppColors.Card)
            .border(1.dp, AppColors.Border, CardShape)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(caption.uppercase(), style = LabelStyle.copy(fontSize = 11.sp, letterSpacing = 1.1.sp))
        Text(value, style = HeadingStyle.copy(fontSize = 20.sp), textAlign = TextAlign.Center)
        if (detail != null) Text(detail, color = AppColors.Muted, fontSize = 12.sp)
    }
}

/** A small read-only tag, e.g. a condition. [color] tints the text and border. */
@Composable
fun InfoChip(label: String, modifier: Modifier = Modifier, color: Color = AppColors.Warning) {
    Box(
        modifier = modifier
            .clip(ChipShape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.6f), ChipShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(label, color = color, fontSize = 13.sp)
    }
}

private val ButtonShape = RoundedCornerShape(14.dp)

/** Gold button colours, for a screen's main action. */
@Composable
fun goldButtonColors() = ButtonDefaults.buttonColors(
    containerColor = AppColors.Gold,
    contentColor = AppColors.OnGold,
    disabledContainerColor = AppColors.Gold.copy(alpha = 0.35f),
    disabledContentColor = AppColors.OnGold.copy(alpha = 0.6f),
)

/** The screen's main action: full width (unless [fill] is false), gold. Shows a spinner instead of the text while [loading]. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    fill: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = ButtonShape,
        colors = goldButtonColors(),
        modifier = modifier.fillWidth(fill).height(52.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(color = AppColors.OnGold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
            // One line: a second line would be cut off by the button's fixed height (#220).
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A secondary action: full width (unless [fill] is false), outlined in gold. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.dp, if (enabled) AppColors.Gold else AppColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.GoldLight, disabledContentColor = AppColors.Dim),
        modifier = modifier.fillWidth(fill).height(52.dp),
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Buttons fill their row's width by default. Pass `fill = false` for a button beside text in a Row: a filling button
 * is measured first and leaves a weighted column no room at all, so its text can't be seen (#220, #234).
 */
private fun Modifier.fillWidth(fill: Boolean): Modifier = if (fill) fillMaxWidth() else this

/** A screen's title in gold Cinzel, with an optional muted line under it. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            HeaderIconButton(CanvasIcons.Back, "Back", onBack)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = HeadingStyle.copy(fontSize = 24.sp, letterSpacing = 0.5.sp, color = AppColors.Gold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                MutedText(subtitle, Modifier.padding(top = 4.dp))
            }
        }
        actions()
    }
}

/** A round outlined icon button for screen headers: Back, Settings and the like. */
@Composable
fun HeaderIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // The canvas's header button: a 44dp rounded square with a thin outline.
    val shape = RoundedCornerShape(12.dp)
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(44.dp)
            .clip(shape)
            .border(1.dp, AppColors.Border, shape),
    ) {
        Icon(icon, contentDescription = contentDescription, tint = AppColors.Text, modifier = Modifier.size(20.dp))
    }
}

/** The canvas's gold "+" for screen headers: a 44dp rounded square. Adds an entry, an item and so on. */
@Composable
fun AddButton(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(44.dp)
            .clip(shape)
            .background(AppColors.Gold)
            .border(1.dp, AppColors.GoldLight, shape),
    ) {
        Icon(CanvasIcons.Plus, contentDescription = contentDescription, tint = AppColors.OnGold, modifier = Modifier.size(20.dp))
    }
}

/** The gear in a screen header that opens Settings. */
@Composable
fun SettingsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    HeaderIconButton(CanvasIcons.Gear, "Settings", onClick, modifier)
}

/** A big tappable card that leads somewhere: an icon, a title, a line of description and a chevron. */
@Composable
fun NavCard(
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    AppCard(modifier = modifier.fillMaxWidth(), onClick = onClick, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(AppColors.GoldDim),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = AppColors.Gold)
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = HeadingStyle.copy(fontSize = 18.sp))
                MutedText(description, Modifier.padding(top = 2.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AppColors.Muted)
        }
    }
}

/** One row of a list (a character, campaign or item): tap to open, with an optional delete button. */
@Composable
fun ListRowCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onDelete: (() -> Unit)? = null,
    deleteDescription: String = "Delete",
) {
    AppCard(modifier = modifier.fillMaxWidth(), onClick = onClick, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(title, color = AppColors.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (!subtitle.isNullOrBlank()) MutedText(subtitle, Modifier.padding(top = 2.dp))
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = deleteDescription, tint = AppColors.Muted)
                }
            } else {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = AppColors.Muted)
            }
        }
    }
}

/** A message in place of an empty list. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, AppColors.Border, CardShape)
            .padding(vertical = 28.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = AppColors.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

/** Colours for outlined text fields: dark well, plum outline, gold when focused. */
@Composable
fun appFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AppColors.Gold,
    unfocusedBorderColor = AppColors.Outline,
    focusedLabelColor = AppColors.Gold,
    unfocusedLabelColor = AppColors.Muted,
    cursorColor = AppColors.Gold,
    focusedTextColor = AppColors.Text,
    unfocusedTextColor = AppColors.Text,
    focusedContainerColor = AppColors.Field,
    unfocusedContainerColor = AppColors.Field,
    focusedPlaceholderColor = AppColors.Dim,
    unfocusedPlaceholderColor = AppColors.Dim,
)

/** A full-width outlined text field. [password] hides the text and asks for the password keyboard. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    labelAbove: Boolean = false,
) {
    if (labelAbove) {
        Column(modifier.fillMaxWidth()) {
            Text(label.uppercase(), style = LabelStyle, modifier = Modifier.padding(bottom = 6.dp))
            AppTextFieldBox(value, onValueChange, null, Modifier, password, keyboardType, singleLine)
        }
    } else {
        AppTextFieldBox(value, onValueChange, label, modifier, password, keyboardType, singleLine)
    }
}

@Composable
private fun AppTextFieldBox(
    value: String,
    onValueChange: (String) -> Unit,
    label: String?,
    modifier: Modifier,
    password: Boolean,
    keyboardType: KeyboardType,
    singleLine: Boolean,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let { { Text(it) } },
        singleLine = singleLine,
        shape = ButtonShape,
        colors = appFieldColors(),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        modifier = modifier.fillMaxWidth(),
    )
}

/** The app's on/off switch. */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = androidx.compose.material3.SwitchDefaults.colors(
            checkedThumbColor = AppColors.OnGold,
            checkedTrackColor = AppColors.Gold,
            uncheckedThumbColor = AppColors.Muted,
            uncheckedTrackColor = AppColors.Background,
            uncheckedBorderColor = AppColors.Outline,
        ),
        modifier = modifier,
    )
}

/** A label (and optional note) with a switch on the right. */
@Composable
fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, note: String = "") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = AppColors.Text, fontSize = 15.sp)
            if (note.isNotEmpty()) Text(note, color = AppColors.Muted, fontSize = 13.sp)
        }
        AppSwitch(checked, onCheckedChange)
    }
}
