package com.example.ui.components

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.WarehouseLogEntry
import com.example.ui.theme.BorderDark
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AppViewModel

@Composable
fun AuditLogDialog(
    viewModel: AppViewModel,
    onDismissRequest: () -> Unit
) {
    val logs by viewModel.auditLogs.collectAsStateWithLifecycle()

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.History,
                        contentDescription = null,
                        tint = ChromePlatinum,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "DZIENNIK AUDYTU (${logs.size})",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                }
                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_audit_log_button")
                ) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Zamknij dziennik",
                        tint = TextSecondary
                    )
                }
            }
        },
        text = {
            if (logs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Brak zarejestrowanych zdarzeń w bieżącej sesji.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logs, key = { it.id.ifBlank { "${it.timestamp}_${it.type}_${it.message}" } }) { log ->
                        AuditLogRowItem(log = log)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismissRequest,
                colors = ButtonDefaults.buttonColors(
                    containerColor = com.example.ui.theme.ButtonPrimaryBg,
                    contentColor = com.example.ui.theme.ButtonPrimaryText
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("audit_log_ok_button")
            ) {
                Text(
                    text = "ZAMKNIJ",
                    color = com.example.ui.theme.ButtonPrimaryText,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
        }
    )
}

@Composable
fun AuditLogRowItem(log: WarehouseLogEntry) {
    val isError = log.type.contains("ERR", ignoreCase = true) || log.type.contains("FAIL", ignoreCase = true)
    val accent = when {
        isError -> MicroStatusError
        log.type.contains("PRINT", ignoreCase = true) || log.type.contains("ZEBRA", ignoreCase = true) -> com.example.ui.theme.SteelAccent
        log.type.contains("SCAN", ignoreCase = true) || log.type.contains("SYNC", ignoreCase = true) -> com.example.ui.theme.SteelSuccess
        else -> com.example.ui.theme.SteelViolet
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDarkElevated.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
            .border(1.dp, if (isError) MicroStatusError.copy(alpha = 0.45f) else BorderDark, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = log.type.ifBlank { "ZDARZENIE" },
                color = accent,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${log.timestamp} • ${log.user}",
                color = TextSecondary,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = log.message,
            color = TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (log.details.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = log.details,
                color = TextSecondary,
                fontSize = 10.5.sp
            )
        }
    }
}
