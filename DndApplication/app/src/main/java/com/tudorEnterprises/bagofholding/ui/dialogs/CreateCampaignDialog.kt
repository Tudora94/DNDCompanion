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

/** Asks for a name for a new campaign. */
@Composable
fun CreateCampaignDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun close() {
        keyboardController?.hide()
        focusManager.clearFocus()
        onDismiss()
    }

    FormSheet(
        title = "New campaign",
        onDismiss = { close() },
        confirmText = "Create",
        onConfirm = {
            onConfirm(value.trim())
            close()
        },
        confirmEnabled = value.isNotBlank(),
    ) {
        AppTextField(value = value, onValueChange = { value = it }, label = "Campaign name")
    }
}

@Preview
@Composable
private fun CreateCampaignDialogPreview() {
    DndApplicationTheme { CreateCampaignDialog({}, {}) }
}
