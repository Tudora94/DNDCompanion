package com.tudorEnterprises.bagofholding.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.Cinzel

/**
 * The canvas's "Delete …?" box: a gold Cinzel question, what deleting means, a red Delete and a quiet Cancel.
 */
@Composable
fun ConfirmDeleteDialog(title: String, hint: String, onConfirm: () -> Unit, onDismiss: () -> Unit, confirmText: String = "Delete") {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(AppColors.Card).border(1.dp, AppColors.Outline, shape)
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = AppColors.GoldLight)
            Text(hint, fontSize = 15.sp, lineHeight = 22.sp, color = AppColors.Muted)
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.DangerText),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Danger, contentColor = AppColors.OnDanger),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(confirmText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
                Text("Cancel", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted)
            }
        }
    }
}
