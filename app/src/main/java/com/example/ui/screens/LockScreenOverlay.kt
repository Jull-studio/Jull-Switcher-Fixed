package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.DeviceAuthStatus
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.ui.theme.NeuWarning

@Composable
fun LockScreenOverlay(
    authStatus: DeviceAuthStatus = DeviceAuthStatus.AVAILABLE,
    onUnlockClick: () -> Unit,
    onOpenDeviceSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val authAvailable = authStatus == DeviceAuthStatus.AVAILABLE
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase)
            .padding(24.dp)
            .testTag("app_lock_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .neuRaisedSurface(cornerRadius = 26.dp)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .neuSunkenSurface(cornerRadius = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (authAvailable) NeuAccent else NeuWarning,
                    modifier = Modifier.size(34.dp),
                )
            }

            Text(
                text = stringResource(R.string.lock_screen_title),
                style = MaterialTheme.typography.headlineMedium,
                color = NeuTextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(
                    if (authAvailable) R.string.lock_screen_subtitle else R.string.lock_screen_auth_unavailable_body,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (authAvailable) NeuTextSecondary else NeuWarning,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (authAvailable) {
                Button(
                    onClick = onUnlockClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeuAccent,
                        contentColor = NeuOnAccent,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("unlock_app_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.lock_unlock_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                Button(
                    onClick = onOpenDeviceSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeuAccent,
                        contentColor = NeuOnAccent,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("open_device_lock_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.lock_open_settings_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
