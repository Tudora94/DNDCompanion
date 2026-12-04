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
import androidx.compose.ui.tooling.preview.Preview
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.components.goldButtonColors

@Composable
fun JoinCampaignDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var roomCode by remember { mutableStateOf("") }


    AlertDialog(
        onDismissRequest = { onDismiss() },
        confirmButton = {
            Button(colors = goldButtonColors(), onClick = {
                onConfirm(roomCode)
                onDismiss()
            }
            ) {
                Text("Join")
            }
        },
        title = { Text("Join a campaign") },
        text = {
            Column(verticalArrangement = Arrangement.Center) {
                OutlinedTextField(value = roomCode,
                    onValueChange = { roomCode = it},
                    singleLine = true,
                    colors = appFieldColors(),
                    label = { Text("Room code") })
            }
        },
        dismissButton = {
            TextButton(onClick = {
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
    JoinCampaignDialog({}, {})
}