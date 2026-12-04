package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.AppMetadata
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

@Composable
fun GetBottomAppBar() {
    DndApplicationTheme {
        val versionName = AppMetadata.versionName

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(color = AppColors.Background)
                .padding(top = 2.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "v$versionName",
                style = MaterialTheme.typography.labelSmall.copy(color = AppColors.Muted.copy(alpha = 0.6f)),
                textAlign = TextAlign.Right,
                modifier = Modifier.padding(end = 20.dp),
            )
        }
    }
}

@Composable
@Preview
private fun BottomAppPreview(){
    GetBottomAppBar()
}