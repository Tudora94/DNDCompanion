package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.tooling.preview.Preview
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.components.goldButtonColors

@Composable
fun CreateCharacterDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var campaignName by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    AlertDialog(
        onDismissRequest = { onDismiss() },
        confirmButton = {
            Button(colors = goldButtonColors(), onClick = { onConfirm(campaignName)
                keyboardController?.hide()
                focusManager.clearFocus()
                onDismiss()}
            ) {
                Text("Create")
            }
        },
        title = { Text("New character") },
        text = {
            Column(verticalArrangement = Arrangement.Center) {
                OutlinedTextField(value = campaignName,
                    onValueChange = { campaignName = it},
                    singleLine = true,
                    colors = appFieldColors(),
                    label = { Text("Character name") })
            }
        },
        dismissButton = {
            TextButton(onClick = { keyboardController?.hide()
                focusManager.clearFocus()
                onDismiss()}
            ) {
                Text("Cancel")
            }
        }
    )
}

@Preview
@Composable
private fun GetCampaignDialog() {
    CreateCampaignDialog({}, {})
}