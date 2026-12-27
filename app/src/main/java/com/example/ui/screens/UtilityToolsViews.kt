package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.DnsCheckResult
import com.example.network.NetworkToolsEngine
import com.example.network.NetworkToolsEngine.Companion.DataUnit
import com.example.ui.components.MonoText
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalStatusColors
import com.example.utils.SystemHelpers
import java.util.Locale

@Composable
fun DnsCheckerToolView(
    results: List<DnsCheckResult>,
    isRunning: Boolean,
    onCheckSystem: (String) -> Unit,
    onCheckAll: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    var domain by remember { mutableStateOf("example.com") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = domain,
                            onValueChange = { domain = it },
                            label = { Text(strings.dnsCheckDomainHint) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dns_checker_domain_input")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onCheckSystem(domain) },
                            enabled = !isRunning && domain.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dns_check_system_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.dnsCheckSystemBtn, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onCheckAll(domain) },
                            enabled = !isRunning && domain.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dns_check_all_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.dnsCheckAllProvidersBtn, maxLines = 1)
                        }
                    }
                    if (isRunning) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(strings.dnsTesting, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        items(results, key = { "${it.resolverName}_${it.resolverIp}" }) { item ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.resolverName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            MonoText(
                                text = item.resolverIp,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val timeColor = when {
                            item.error != null || item.responseTimeMs < 0 -> statusColors.error
                            item.responseTimeMs < 80 -> statusColors.success
                            item.responseTimeMs < 180 -> statusColors.warning
                            else -> statusColors.error
                        }
                        MonoText(
                            text = if (item.responseTimeMs >= 0) "${item.responseTimeMs} ms" else strings.dnsTimeout,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = timeColor
                        )
                    }
                    if (item.addresses.isEmpty()) {
                        Text(
                            text = strings.dnsNoRecords,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColors.error
                        )
                    } else {
                        MonoText(
                            text = item.addresses.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 4
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PasswordGeneratorView() {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val context = LocalContext.current

    var length by remember { mutableFloatStateOf(18f) }
    var upper by remember { mutableStateOf(true) }
    var lower by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(true) }
    var excludeAmbiguous by remember { mutableStateOf(true) }
    var seed by remember { mutableStateOf(0) }

    val (password, entropy) = remember(length.toInt(), upper, lower, digits, symbols, excludeAmbiguous, seed) {
        NetworkToolsEngine.generateSecurePassword(
            length = length.toInt(),
            includeUpper = upper,
            includeLower = lower,
            includeDigits = digits,
            includeSymbols = symbols,
            excludeAmbiguous = excludeAmbiguous
        )
    }

    val (strengthLabel, strengthColor, strengthProgress) = when {
        entropy >= 90 -> Triple(strings.passVeryStrong, statusColors.success, 1f)
        entropy >= 65 -> Triple(strings.passStrong, MaterialTheme.colorScheme.primary, 0.78f)
        entropy >= 45 -> Triple(strings.passMedium, statusColors.warning, 0.52f)
        else -> Triple(strings.passWeak, statusColors.error, 0.25f)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MonoText(
                                text = password,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 3,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    SystemHelpers.copyToClipboard(context, "Password", password, strings.copied)
                                },
                                modifier = Modifier.testTag("password_copy_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copy, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${strings.passEntropy}: ${entropy.toInt()} bit",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = strengthLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = strengthColor,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    LinearProgressIndicator(
                        progress = { strengthProgress },
                        color = strengthColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { seed++ },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("password_generate_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.passGenerate)
                        }
                        OutlinedButton(
                            onClick = { SystemHelpers.shareText(context, "Password", password) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = strings.share)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.passLength, style = MaterialTheme.typography.titleSmall)
                        MonoText(
                            text = "${length.toInt()}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = length,
                        onValueChange = { length = it },
                        valueRange = 8f..64f
                    )

                    OptionSwitchRow(strings.passUpper, upper) { upper = it }
                    OptionSwitchRow(strings.passLower, lower) { lower = it }
                    OptionSwitchRow(strings.passDigits, digits) { digits = it }
                    OptionSwitchRow(strings.passSymbols, symbols) { symbols = it }
                    OptionSwitchRow(strings.passExcludeAmbiguous, excludeAmbiguous) { excludeAmbiguous = it }
                }
            }
        }
    }
}

@Composable
private fun OptionSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DataConverterView() {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    var inputText by remember { mutableStateOf("1") }
    var fromUnit by remember { mutableStateOf(DataUnit.GB) }
    var useBinary by remember { mutableStateOf(true) }

    val parsedValue = inputText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val converted = remember(parsedValue, fromUnit, useBinary) {
        NetworkToolsEngine.convertDataSize(parsedValue, fromUnit, useBinary)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { if (it.length <= 14) inputText = it },
                            label = { Text(strings.convInputHint) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("converter_value_input")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DataUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = fromUnit == unit,
                                onClick = { fromUnit = unit },
                                label = { MonoText(unit.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (useBinary) strings.convBinaryLabel else strings.convDecimalLabel,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(checked = useBinary, onCheckedChange = { useBinary = it })
                    }
                }
            }
        }

        items(DataUnit.entries) { unit ->
            val value = converted[unit] ?: 0.0
            val formatted = if (value == 0.0) {
                "0"
            } else if (value >= 0.01 && value < 1_000_000_000) {
                String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
            } else {
                String.format(Locale.US, "%.4e", value)
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (unit == fromUnit) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    if (unit == fromUnit) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(unit.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        MonoText(
                            text = formatted,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    IconButton(
                        onClick = {
                            SystemHelpers.copyToClipboard(context, unit.label, "$formatted ${unit.label}", strings.copied)
                        }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copy, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
