package com.tudorEnterprises.bagofholding.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle

/**
 * A form that slides up from the bottom: a title, the fields, then Cancel and the confirm button.
 * Forms use this; yes/no confirmations stay as dialogs (#176).
 *
 * A sheet with a confirm button doesn't close when it's swiped down or the screen behind it is tapped, so
 * scrolling back up a long form can't throw away what was entered (#218). Cancel and the back gesture close it.
 */
@Composable
fun FormSheet(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    dismissText: String = "Cancel",
    content: @Composable ColumnScope.() -> Unit,
) {
    LazyFormSheet(title, onDismiss, confirmText, onConfirm, confirmEnabled, dismissText) {
        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    }
}

/** [FormSheet] for longer forms whose fields are list items, such as rows of monsters. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LazyFormSheet(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String?,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    dismissText: String = "Cancel",
    content: LazyListScope.() -> Unit,
) {
    val keepOpen = confirmText != null
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !keepOpen || it != SheetValue.Hidden },
        ),
        containerColor = AppColors.Card,
    ) {
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(title, style = HeadingStyle.copy(fontSize = 20.sp, color = AppColors.Gold)) }
            content()
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SecondaryButton(dismissText, onClick = onDismiss, modifier = Modifier.weight(1f))
                    if (confirmText != null) {
                        PrimaryButton(confirmText, onClick = onConfirm, modifier = Modifier.weight(1f), enabled = confirmEnabled)
                    }
                }
            }
        }
    }
}
