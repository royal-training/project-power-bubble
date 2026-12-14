package com.peng.powerbubble.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.peng.powerbubble.R

/** 设置页里所有可点击项，动作逻辑留在 Activity。 */
enum class MainAction {
    OVERLAY, ACCESSIBILITY, ADMIN, BATTERY, NOTIFICATION,
    START, STOP, LOCK_TEST, POWER_MENU_TEST
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    statusText: String,
    onAction: (MainAction) -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = statusText,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            item { SectionTitle(stringResource(R.string.section_setup)) }
            item { FullButton(stringResource(R.string.btn_overlay)) { onAction(MainAction.OVERLAY) } }
            item { FullButton(stringResource(R.string.btn_accessibility)) { onAction(MainAction.ACCESSIBILITY) } }
            item { FullButton(stringResource(R.string.btn_admin)) { onAction(MainAction.ADMIN) } }
            item { FullButton(stringResource(R.string.btn_battery)) { onAction(MainAction.BATTERY) } }
            item { FullButton(stringResource(R.string.btn_notif)) { onAction(MainAction.NOTIFICATION) } }

            item { SectionTitle(stringResource(R.string.section_run)) }
            item { FullButton(stringResource(R.string.btn_start)) { onAction(MainAction.START) } }
            item { FullButton(stringResource(R.string.btn_stop)) { onAction(MainAction.STOP) } }

            item { SectionTitle(stringResource(R.string.section_test)) }
            item { FullButton(stringResource(R.string.btn_lock_test)) { onAction(MainAction.LOCK_TEST) } }
            item { FullButton(stringResource(R.string.btn_power_menu_test)) { onAction(MainAction.POWER_MENU_TEST) } }

            item { SectionTitle(stringResource(R.string.section_device_owner)) }
            item {
                Text(
                    text = stringResource(R.string.device_owner_cmd),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x12000000))
                        .padding(12.dp),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
            item {
                Text(
                    text = stringResource(R.string.device_owner_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(text = title, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun FullButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label)
    }
}
