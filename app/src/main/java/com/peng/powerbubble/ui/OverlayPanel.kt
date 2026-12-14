package com.peng.powerbubble.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peng.powerbubble.R

enum class OverlayAction { LOCK, POWER_MENU, REBOOT, WAKE, SETTINGS, EXIT }

/**
 * 悬浮球 + 展开面板（Compose 版）。
 * 面板与球在同一个 Column 里，对应 WindowManager 的同一个窗口：
 * 拖动事件只改变窗口的 x/y，不会造成两个窗口错位。
 */
@Composable
fun OverlayPanel(
    expanded: Boolean,
    onToggle: () -> Unit,
    onAction: (OverlayAction) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (expanded) {
            Column(
                modifier = Modifier
                    // WRAP_CONTENT 的悬浮窗会把 Column 撑满可用宽度，必须显式限宽
                    .width(128.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF12141A))
                    .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(20.dp))
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OverlayRow(R.string.row_lock, OverlayAction.LOCK, onAction)
                OverlayRow(R.string.row_power_menu, OverlayAction.POWER_MENU, onAction)
                OverlayRow(R.string.row_reboot, OverlayAction.REBOOT, onAction)
                OverlayRow(R.string.row_wake, OverlayAction.WAKE, onAction)

                HorizontalDivider(
                    color = Color(0x44FFFFFF),
                    modifier = Modifier.padding(vertical = 6.dp)
                )

                OverlayRow(R.string.row_settings, OverlayAction.SETTINGS, onAction)
                OverlayRow(R.string.row_exit, OverlayAction.EXIT, onAction)
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color(0xFF121418))
                .border(1.dp, Color(0x88FFFFFF), CircleShape)
                .clickable(onClick = onToggle)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDrag = { change, amount ->
                            change.consume()
                            onDrag(amount.x, amount.y)
                        },
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PowerSettingsNew,
                contentDescription = stringResource(R.string.bubble_desc),
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun OverlayRow(
    labelRes: Int,
    action: OverlayAction,
    onAction: (OverlayAction) -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 112.dp, height = 46.dp)
            .padding(top = 2.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF262A33))
            .clickable { onAction(action) },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(labelRes),
            color = Color.White,
            fontSize = 14.sp
        )
    }
}
