package com.empowerswr.luksave.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.empowerswr.luksave.EmpowerViewModel
import com.empowerswr.luksave.Notification
import com.empowerswr.luksave.PushNotificationStyle

@Composable
fun PushNotificationHost(
    viewModel: EmpowerViewModel,
    modifier: Modifier = Modifier
) {
    val notifications by viewModel.notifications
    val current = notifications.firstOrNull()

    current?.let { notification ->
        PushNotificationSnackbar(
            notification = notification,
            onDismiss = { viewModel.removeNotification(notification) },
            modifier = modifier
        )
    }
}

@Composable
fun PushNotificationSnackbar(
    notification: Notification,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = PushNotificationStyle.HORIZONTAL_PADDING_DP.dp,
                    vertical = PushNotificationStyle.VERTICAL_PADDING_DP.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (notification.title.isNotBlank()) {
                Text(
                    text = notification.title,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontSize = PushNotificationStyle.TITLE_SP.sp,
                    lineHeight = PushNotificationStyle.TITLE_LINE_HEIGHT_SP.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (notification.body.isNotBlank()) {
                Text(
                    text = notification.body,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontSize = PushNotificationStyle.BODY_SP.sp,
                    lineHeight = PushNotificationStyle.BODY_LINE_HEIGHT_SP.sp
                )
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    text = "Dismiss",
                    fontSize = PushNotificationStyle.ACTION_SP.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
