package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountEntity
import com.example.data.UrlValidator
import com.example.data.WebAppEntity
import com.example.ui.theme.AccountColorPalette
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuDangerContainer
import com.example.ui.theme.NeuHighlight
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuOutline
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary

private val ColorNameResIds = listOf(
    R.string.color_name_blue,
    R.string.color_name_mint,
    R.string.color_name_amber,
    R.string.color_name_lavender,
    R.string.color_name_coral,
    R.string.color_name_cyan,
)

private val LabelPresetResIds = listOf(
    R.string.label_preset_kuliah,
    R.string.label_preset_proyek,
    R.string.label_preset_pribadi,
    R.string.label_preset_kerja,
)

@Composable
fun AppEditDialog(
    existing: WebAppEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, normalizedUrl: String) -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var url by remember(existing) { mutableStateOf(existing?.url.orEmpty()) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    var urlError by remember { mutableStateOf<Int?>(null) }
    var isSaving by remember(existing) { mutableStateOf(false) }

    val fieldColors = neuTextFieldColors()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NeuSurface,
        titleContentColor = NeuTextPrimary,
        textContentColor = NeuTextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    if (existing == null) R.string.dialog_app_add_title else R.string.dialog_app_edit_title,
                ),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text(stringResource(R.string.dialog_app_name_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_app_name_placeholder)) },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { res -> { Text(stringResource(res)) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_name_input"),
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = null
                    },
                    label = { Text(stringResource(R.string.dialog_app_url_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_app_url_placeholder)) },
                    singleLine = true,
                    isError = urlError != null,
                    supportingText = urlError?.let { res -> { Text(stringResource(res)) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_url_input"),
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dialog_cancel_button"),
            ) {
                Text(stringResource(R.string.action_cancel), color = NeuTextSecondary)
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    val trimmedName = name.trim()
                    val normalizedUrl = UrlValidator.normalizeAndValidate(url)
                    var valid = true
                    if (trimmedName.isEmpty()) {
                        nameError = R.string.error_app_name_empty
                        valid = false
                    }
                    if (normalizedUrl == null) {
                        urlError = R.string.error_app_url_invalid
                        valid = false
                    }
                    if (valid && normalizedUrl != null) {
                        isSaving = true
                        onSave(trimmedName, normalizedUrl)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dialog_save_app_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
    )
}

@Composable
fun AccountEditDialog(
    apps: List<WebAppEntity>,
    preselectedAppId: Long?,
    existing: AccountEntity?,
    defaultColorHex: String,
    onDismiss: () -> Unit,
    onSave: (appId: Long, displayName: String, label: String, colorHex: String) -> Unit,
) {
    val initialAppId = existing?.appId ?: preselectedAppId ?: apps.firstOrNull()?.id ?: -1L
    var selectedAppId by remember(existing, preselectedAppId) { mutableLongStateOf(initialAppId) }
    var displayName by remember(existing) { mutableStateOf(existing?.displayName.orEmpty()) }
    var label by remember(existing) { mutableStateOf(existing?.label.orEmpty()) }
    var selectedColorHex by remember(existing, defaultColorHex) {
        mutableStateOf((existing?.colorHex ?: defaultColorHex).uppercase())
    }
    var nameError by remember { mutableStateOf<Int?>(null) }
    var appError by remember { mutableStateOf<Int?>(null) }
    var isSaving by remember(existing) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NeuSurface,
        titleContentColor = NeuTextPrimary,
        textContentColor = NeuTextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    if (existing == null) R.string.dialog_account_add_title else R.string.dialog_account_edit_title,
                ),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (existing == null) {
                    Text(
                        text = stringResource(R.string.dialog_account_app_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuTextPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        apps.forEach { webApp ->
                            val selected = webApp.id == selectedAppId
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) NeuAccentContainer else NeuSurfaceSunken)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) NeuAccent else NeuOutline,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable {
                                        selectedAppId = webApp.id
                                        appError = null
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("select_app_chip_${webApp.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = NeuAccent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = webApp.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) NeuAccent else NeuTextSecondary,
                                )
                            }
                        }
                    }
                    if (appError != null) {
                        Text(
                            text = stringResource(appError!!),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeuDanger,
                        )
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it
                        nameError = null
                    },
                    label = { Text(stringResource(R.string.dialog_account_name_label)) },
                    placeholder = { Text(stringResource(R.string.dialog_account_name_placeholder)) },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { res -> { Text(stringResource(res)) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = neuTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_input"),
                )

                // Label akun (opsional) dengan saran cepat
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 20) label = it },
                    label = { Text(stringResource(R.string.dialog_account_label_title)) },
                    placeholder = { Text(stringResource(R.string.dialog_account_label_placeholder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = neuTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_label_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LabelPresetResIds.forEach { presetRes ->
                        val presetText = stringResource(presetRes)
                        val isPicked = label.equals(presetText, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isPicked) NeuAccentContainer else NeuSurfaceSunken)
                                .border(
                                    width = 1.dp,
                                    color = if (isPicked) NeuAccent else NeuOutline,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    label = if (isPicked) "" else presetText
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("label_preset_$presetText"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = presetText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isPicked) NeuAccent else NeuTextSecondary,
                            )
                        }
                    }
                }

                // Warna penanda akun (tampil di tab dan garis atas halaman)
                Text(
                    text = stringResource(R.string.dialog_account_color_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = NeuTextPrimary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountColorPalette.forEachIndexed { index, color ->
                        val hex = colorToHexUpper(color)
                        val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                        val nameDesc = stringResource(ColorNameResIds.getOrElse(index) { R.string.color_name_blue })
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) NeuTextPrimary else NeuSurfaceSunken,
                                    shape = CircleShape,
                                )
                                .clickable(role = Role.RadioButton) {
                                    selectedColorHex = hex
                                }
                                .semantics {
                                    selected = isSelected
                                    contentDescription = nameDesc
                                }
                                .testTag("color_swatch_$index"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = NeuOnAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // Explicit privacy assurance — never stores passwords.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuSunkenSurface(cornerRadius = 12.dp)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.dialog_account_privacy_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dialog_cancel_button"),
            ) {
                Text(stringResource(R.string.action_cancel), color = NeuTextSecondary)
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (isSaving) return@Button
                    val trimmed = displayName.trim()
                    var valid = true
                    if (existing == null && selectedAppId <= 0L) {
                        appError = R.string.error_account_app_required
                        valid = false
                    }
                    if (trimmed.isEmpty()) {
                        nameError = R.string.error_account_name_empty
                        valid = false
                    }
                    if (valid) {
                        isSaving = true
                        onSave(selectedAppId, trimmed, label.trim(), selectedColorHex)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("dialog_save_account_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
    )
}

@Composable
fun ConfirmDestructiveDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NeuSurface,
        titleContentColor = NeuTextPrimary,
        textContentColor = NeuTextSecondary,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NeuDangerContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = NeuDanger,
                    modifier = Modifier.size(26.dp),
                )
            }
        },
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(text = body, style = MaterialTheme.typography.bodyMedium, color = NeuTextSecondary)
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_dialog_cancel"),
            ) {
                Text(stringResource(R.string.action_cancel), color = NeuTextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuDanger,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_dialog_accept"),
            ) {
                Text(confirmLabel)
            }
        },
    )
}

private fun colorToHexUpper(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return String.format("#%06X", rgb)
}

@Composable
internal fun neuTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = NeuTextPrimary,
    unfocusedTextColor = NeuTextPrimary,
    focusedContainerColor = NeuSurfaceSunken,
    unfocusedContainerColor = NeuSurfaceSunken,
    focusedBorderColor = NeuAccent,
    unfocusedBorderColor = NeuHighlight,
    focusedLabelColor = NeuAccent,
    unfocusedLabelColor = NeuTextSecondary,
    cursorColor = NeuAccent,
    errorBorderColor = NeuDanger,
    errorLabelColor = NeuDanger,
    errorSupportingTextColor = NeuDanger,
    focusedPlaceholderColor = NeuTextMuted,
    unfocusedPlaceholderColor = NeuTextMuted,
)
