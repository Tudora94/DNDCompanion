package com.tudorEnterprises.bagofholding.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.constants.STANDARD_CONDITIONS
import com.tudorEnterprises.bagofholding.objects.RulesText
import com.tudorEnterprises.bagofholding.objects.SrdCondition
import com.tudorEnterprises.bagofholding.objects.SrdConditionRepository
import com.tudorEnterprises.bagofholding.objects.SrdConditions
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle

private val TagShape = RoundedCornerShape(50)

/**
 * Conditions as small tags; tapping one opens its rules text (#137). [rounds] adds the rounds left in a fight,
 * e.g. "Prone (2)". Nothing when there are none.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConditionTags(conditions: List<String>?, modifier: Modifier = Modifier, rounds: Map<String, Int>? = null, color: Color = AppColors.Warning) {
    val list = conditions.orEmpty().filter { it.isNotBlank() }
    if (list.isEmpty()) return
    var open by remember { mutableStateOf<String?>(null) }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEach { c ->
            val left = rounds.orEmpty().entries.firstOrNull { it.key.equals(c, ignoreCase = true) }?.value ?: 0
            ConditionTag(if (left > 0) "$c ($left)" else c, color) { open = c }
        }
    }
    open?.let { ConditionRulesSheet(listOf(it), onDismiss = { open = null }) }
}

/** One tappable condition tag. */
@Composable
fun ConditionTag(label: String, color: Color = AppColors.Warning, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 32.dp).clip(TagShape).background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.6f), TagShape)
            .clickable(role = Role.Button, onClickLabel = "Read the rules", onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** "What do conditions do?": opens the rules text of every standard condition, under condition pickers (#137). */
@Composable
fun ConditionRulesLink(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Text(
        "What do conditions do?", color = AppColors.GoldLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { open = true }.padding(vertical = 8.dp, horizontal = 2.dp),
    )
    if (open) ConditionRulesSheet(STANDARD_CONDITIONS, onDismiss = { open = false })
}

/** The SRD rules text of each of [names], loaded with [SrdConditionRepository] (cached for offline use). */
@Composable
fun ConditionRulesSheet(names: List<String>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val all by produceState<List<SrdCondition>?>(null) { value = SrdConditionRepository.load(context) }
    LazyFormSheet(
        title = if (names.size == 1) names[0].substringBefore('(').trim() else "Conditions",
        onDismiss = onDismiss, confirmText = null, onConfirm = {}, dismissText = "Close",
    ) {
        val loaded = all
        when {
            loaded == null -> item { MutedText("Loading the rules…") }
            loaded.isEmpty() -> item { MutedText("Couldn't load the rules text. It needs the internet once; after that it works offline.") }
            else -> {
                names.forEach { name ->
                    item(key = name) { ConditionRules(name, SrdConditions.find(loaded, name), showName = names.size > 1) }
                }
                item { Text("Rules text from the SRD 5.2.1 (CC-BY-4.0).", color = AppColors.Dim, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun ConditionRules(name: String, condition: SrdCondition?, showName: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showName) Text(condition?.name ?: name, style = HeadingStyle.copy(fontSize = 17.sp, color = AppColors.GoldLight))
        if (condition == null || condition.description.isBlank()) {
            MutedText("$name isn't one of the SRD's conditions, so there's no rules text for it. Your GM decides what it does.")
        } else {
            RulesText.paragraphs(condition.description).forEach { Text(annotated(it), color = AppColors.Text, fontSize = 14.sp, lineHeight = 20.sp) }
        }
    }
}

/** A paragraph of [RulesText] runs, bold where the SRD has `**bold**`. */
fun annotated(runs: List<RulesText.Run>): AnnotatedString = buildAnnotatedString {
    runs.forEach { r -> if (r.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = AppColors.GoldLight)) { append(r.text) } else append(r.text) }
}
