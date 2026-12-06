package com.tudorEnterprises.bagofholding.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import com.tudorEnterprises.bagofholding.ui.theme.LabelStyle

/** A dashed outline, for "create new" cards and counts of hidden things. */
fun Modifier.dashedBorder(color: Color, radius: Dp = 14.dp, width: Dp = 1.5.dp): Modifier = drawBehind {
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = width.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
    )
}

/** The first letter of a name on a gold-tinted square, standing in for a portrait. */
@Composable
fun InitialTile(name: String, modifier: Modifier = Modifier, size: Dp = 60.dp) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(AppColors.GoldDim)
            .border(1.dp, AppColors.Gold.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            style = HeadingStyle.copy(fontSize = (size.value * 0.45f).sp, color = AppColors.GoldLight),
        )
    }
}

/** A small round initial, for party members on a campaign card. */
@Composable
fun InitialDot(name: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(AppColors.CardRaised)
            .border(1.dp, AppColors.Border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.trim().firstOrNull()?.uppercase() ?: "?", color = AppColors.Text, fontSize = 12.sp)
    }
}

/** A dashed "+ Create new …" card at the end of a list. */
@Composable
fun DashedAddCard(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .dashedBorder(AppColors.Gold.copy(alpha = 0.7f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = AppColors.GoldLight)
        Text(text, color = AppColors.GoldLight, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

/** A steel-blue card for things to share with other people: invite codes, joining a campaign. */
@Composable
fun InfoCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(AppColors.Info)
            .border(1.dp, AppColors.InfoBorder, CardShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

/** A green "a session is live" card. */
@Composable
fun LiveCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(AppColors.Live)
            .border(1.dp, AppColors.LiveBright, CardShape)
            .padding(16.dp),
        content = content,
    )
}

enum class TagStyle { Gold, Info, Live, Muted, Note, Danger }

/** A small rounded tag such as "Live", "Shared by GM" or "My note". */
@Composable
fun Tag(text: String, style: TagStyle = TagStyle.Muted, modifier: Modifier = Modifier, outlined: Boolean = true) {
    val (fill, edge, ink) = when (style) {
        TagStyle.Gold -> Triple(AppColors.GoldDim, AppColors.Gold, AppColors.GoldLight)
        TagStyle.Info -> Triple(AppColors.Info, AppColors.InfoBorder, AppColors.InfoText)
        TagStyle.Live -> Triple(AppColors.Live, AppColors.LiveBright, AppColors.LiveText)
        TagStyle.Muted -> Triple(AppColors.CardRaised, AppColors.Border, AppColors.Muted)
        TagStyle.Note -> Triple(AppColors.CardRaised, AppColors.Border, AppColors.GoldLight)
        TagStyle.Danger -> Triple(AppColors.Danger, AppColors.DangerText, AppColors.OnDanger)
    }
    Box(
        modifier
            .clip(ChipShape)
            .background(fill)
            .then(if (outlined) Modifier.border(1.dp, edge, ChipShape) else Modifier)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        // The canvas draws its journal tags without an outline, smaller and bolder.
        Text(
            text, color = ink, fontSize = if (outlined) 12.sp else 11.sp, fontWeight = if (outlined) null else FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A square shortcut on the campaign screen: an icon over a label. */
@Composable
fun ShortcutTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(CardShape)
            .background(AppColors.Card)
            .border(1.dp, AppColors.Border, CardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = AppColors.Gold)
        Text(
            label.uppercase(),
            style = LabelStyle.copy(color = AppColors.Text),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220)
@Composable
private fun CardPartsPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                InitialTile("Mira")
                InitialDot("Bram")
                Tag("Live", TagStyle.Live)
                Tag("Shared by GM", TagStyle.Info)
            }
            DashedAddCard("Create new character", onClick = {})
            InfoCard { BodyText("Join a campaign") }
        }
    }
}
