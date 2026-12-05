package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.tooling.preview.Preview
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/** Asks for the room code the GM shared, to put a character in their campaign. */
@Composable
fun JoinCampaignDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun close() {
        keyboardController?.hide()
        focusManager.clearFocus()
        onDismiss()
    }

    FormSheet(
        title = "Join a campaign",
        onDismiss = { close() },
        confirmText = "Join",
        onConfirm = {
            onConfirm(value.trim())
            close()
        },
        confirmEnabled = value.isNotBlank(),
    ) {
        AppTextField(value = value, onValueChange = { value = it }, label = "Room code")
    }
}

@Preview
@Composable
private fun JoinCampaignDialogPreview() {
    DndApplicationTheme { JoinCampaignDialog({}, {}) }
}
