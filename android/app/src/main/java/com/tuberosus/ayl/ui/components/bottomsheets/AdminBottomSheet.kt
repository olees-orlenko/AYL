package com.tuberosus.ayl.ui.components.bottomsheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminBottomSheet(
    onDismiss: () -> Unit,
    canDismiss: Boolean = true,
    content: (@Composable () -> Unit)?
) {
    ModalBottomSheet(
        modifier = Modifier
            .safeDrawingPadding(),
        onDismissRequest = { if (canDismiss) onDismiss() },
        sheetGesturesEnabled = canDismiss,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = canDismiss,
            shouldDismissOnClickOutside = canDismiss,
        ),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
        ) {
            content?.invoke()
        }
    }
}