package com.openappslabs.fiveg.ui.screens.settingsscreen.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.openappslabs.fiveg.R
import com.openappslabs.fiveg.ui.components.IconBox
import com.openappslabs.fiveg.ui.components.ThreeOptionButton
import com.openappslabs.fiveg.ui.components.ThreeOptionItem
import com.openappslabs.fiveg.ui.components.TwoOptionButton
import com.openappslabs.fiveg.ui.components.TwoOptionItem

@Composable
fun SettingsItemBase(
    icon: Painter,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsRowHeaderContent(
            icon = icon,
            title = title,
            subtitle = subtitle,
            iconColor = iconColor,
            titleColor = titleColor,
        )

        trailing()
    }
}

@Composable
fun SettingsItemArrow(
    icon: Painter,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    statusDotColor: Color? = null,
    showArrow: Boolean = true,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current

    SettingsItemBase(
        modifier = if (enabled) {
            Modifier.clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        } else {
            Modifier
        },
        icon = icon,
        title = title,
        subtitle = subtitle,
        iconColor = iconColor,
    ) {
        if (statusDotColor != null) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(statusDotColor)
            )
            if (showArrow) {
                Spacer(modifier = Modifier.width(10.dp))
            }
        }
        if (showArrow) {
            Icon(
                painter = painterResource(id = R.drawable.chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun SettingsItemSwitch(
    icon: Painter,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    val haptics = LocalHapticFeedback.current
    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
        checkedTrackColor = MaterialTheme.colorScheme.primary,
        checkedIconColor = MaterialTheme.colorScheme.primary,
        uncheckedThumbColor = MaterialTheme.colorScheme.outline,
        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )

    SettingsItemBase(icon = icon, title = title, subtitle = subtitle) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Switch(
                modifier = Modifier
                    .wrapContentSize()
                    .scale(0.95f),
                checked = checked,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(it)
                },
                colors = switchColors,
                thumbContent = {
                    Icon(
                        painter = painterResource(id = if (checked) R.drawable.check else R.drawable.close),
                        contentDescription = null,
                        tint = if (checked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        }
    }
}

@Composable
fun SettingsItemTwoOption(
    icon: Painter,
    title: String,
    selectedIndex: Int,
    options: List<TwoOptionItem>,
    onOptionSelected: (Int) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    SettingsOptionContainer(
        icon = icon,
        title = title,
        subtitle = subtitle,
    ) {
        TwoOptionButton(
            selectedIndex = selectedIndex,
            onOptionSelected = onOptionSelected,
            options = options,
            enabled = enabled,
        )
    }
}

@Composable
fun SettingsItemThreeOption(
    icon: Painter,
    title: String,
    selectedIndex: Int,
    options: List<ThreeOptionItem>,
    onOptionSelected: (Int) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    SettingsOptionContainer(
        icon = icon,
        title = title,
        subtitle = subtitle,
    ) {
        ThreeOptionButton(
            selectedIndex = selectedIndex,
            onOptionSelected = onOptionSelected,
            options = options,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsOptionContainer(
    icon: Painter,
    title: String,
    subtitle: String?,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsRowHeaderContent(
                icon = icon,
                title = title,
                subtitle = subtitle,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        content()
    }
}

@Composable
private fun RowScope.SettingsRowHeaderContent(
    icon: Painter,
    title: String,
    subtitle: String?,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    IconBox(
        painter = icon,
        tint = iconColor,
    )

    Spacer(modifier = Modifier.width(16.dp))

    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = titleColor,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
