package com.openappslabs.fiveg.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val DefaultTwoOptionHeight = 44.dp

typealias TwoOptionItem = ThreeOptionItem

@Composable
fun TwoOptionButton(
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    options: List<TwoOptionItem>,
    modifier: Modifier = Modifier,
    height: Dp = DefaultTwoOptionHeight,
    enabled: Boolean = true,
) {
    require(options.size == 2) { "TwoOptionButton requires exactly 2 options" }
    SegmentedOptionButton(
        selectedIndex = selectedIndex,
        onOptionSelected = onOptionSelected,
        options = options,
        modifier = modifier,
        height = height,
        enabled = enabled,
    )
}
