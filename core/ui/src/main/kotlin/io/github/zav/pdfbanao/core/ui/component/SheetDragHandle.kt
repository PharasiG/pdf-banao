package io.github.zav.pdfbanao.core.ui.component

import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * The bar at the top of every bottom sheet (`ModalBottomSheet(dragHandle = { SheetDragHandle() })`):
 * Material's own, but 48 dp wide instead of 32 dp. It is a tap target too (TalkBack: collapse or
 * close the sheet), and every tap target is at least 48 dp × 48 dp (PRD §8; found by the
 * accessibility checks in task 5.2).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetDragHandle(modifier: Modifier = Modifier) {
    BottomSheetDefaults.DragHandle(modifier = modifier, width = 48.dp)
}
