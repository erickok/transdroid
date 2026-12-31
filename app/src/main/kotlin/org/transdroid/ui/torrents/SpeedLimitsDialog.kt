/*
 * Copyright 2010-2026 Eric Kok et al.
 *
 * Transdroid is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Transdroid is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Transdroid. If not, see <https://www.gnu.org/licenses/>.
 */
package org.transdroid.ui.torrents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.transdroid.R
import org.transdroid.protocol.SpeedLimits
import org.transdroid.ui.theme.LocalStatusColors
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private const val KIB = 1024L
private const val MIB = 1024L * 1024
private const val BACKSPACE = '<'

// Display only: values are typed and parsed with '.', but shown like the app's other numbers
// (formatBytes uses the default locale too), e.g. "1,5 MB/s" in Dutch
private fun decimalSeparator(): Char = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator

/**
 * One limit as typed on the keypad: [text] in KB/s or MB/s (binary, like the rest of the app),
 * or [unlimited]. Keys follow design/mockups/transdroid-m3-speed-limits-keypad.html.
 */
internal data class LimitInput(val text: String, val megabytes: Boolean, val unlimited: Boolean) {

    /** Typing a key into an unlimited field starts a new value; 0 or nothing counts as no limit. */
    fun press(key: Char): LimitInput = when (key) {
        BACKSPACE -> if (unlimited) copy(text = "", unlimited = false) else copy(text = text.dropLast(1))
        '.' -> {
            val base = if (unlimited) "0" else text
            copy(text = if ('.' in base) base else base.ifEmpty { "0" } + ".", unlimited = false)
        }
        else -> {
            val base = if (unlimited || text == "0") "" else text
            copy(text = if (base.count { it.isDigit() } < MAX_DIGITS) base + key else base, unlimited = false)
        }
    }

    val bytesPerSecond: Long?
        get() {
            if (unlimited) return null
            val value = text.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
            return (value * if (megabytes) MIB else KIB).roundToLong().coerceAtLeast(1)
        }

    companion object {
        private const val MAX_DIGITS = 6

        /** Shows whole or one-decimal MB/s where that's exact, KB/s otherwise; MB/s for a new value. */
        fun from(bytesPerSecond: Long?): LimitInput = when {
            bytesPerSecond == null -> LimitInput("", megabytes = true, unlimited = true)
            // Within 1 KiB of a tenth of a MiB counts as MB, so servers counting 1000-byte kB (Transmission) still read back 1.5 MB/s
            (bytesPerSecond * 10 + MIB / 2) / MIB >= 10 && abs((bytesPerSecond * 10 + MIB / 2) / MIB * MIB / 10 - bytesPerSecond) < KIB -> {
                val tenths = (bytesPerSecond * 10 + MIB / 2) / MIB
                LimitInput(if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}", megabytes = true, unlimited = false)
            }
            else -> LimitInput("${(bytesPerSecond + KIB / 2) / KIB}", megabytes = false, unlimited = false)
        }
    }
}

/**
 * Edits the server's global download and upload limits; shows a spinner while [limits] loads.
 * Follows design/mockups/transdroid-m3-speed-limits-keypad.html.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedLimitsDialog(limits: SpeedLimits?, serverName: String?, onDismiss: () -> Unit, onConfirm: (SpeedLimits) -> Unit) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 14.dp)) {
                DialogHeader(serverName)
                if (limits == null) {
                    Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    LimitsEditor(limits, onDismiss, onConfirm)
                }
            }
        }
    }
}

@Composable
private fun DialogHeader(serverName: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 14.dp)) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(13.dp))
        Column {
            Text(stringResource(R.string.speed_limits_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (serverName != null) {
                Text(
                    stringResource(R.string.speed_limits_subtitle, serverName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LimitsEditor(limits: SpeedLimits, onDismiss: () -> Unit, onConfirm: (SpeedLimits) -> Unit) {
    var download by remember(limits) { mutableStateOf(LimitInput.from(limits.downloadBytesPerSecond)) }
    var upload by remember(limits) { mutableStateOf(LimitInput.from(limits.uploadBytesPerSecond)) }
    var editingDownload by remember { mutableStateOf(true) }
    val active = if (editingDownload) download else upload
    val update: (LimitInput) -> Unit = { if (editingDownload) download = it else upload = it }
    val statusColors = LocalStatusColors.current

    ValueTile(
        icon = Icons.Rounded.ArrowDownward,
        iconColor = statusColors.downloading,
        iconBackground = statusColors.downloadingTrack,
        label = stringResource(R.string.speed_limits_download),
        input = download,
        active = editingDownload,
        onClick = { editingDownload = true },
    )
    ValueTile(
        icon = Icons.Rounded.ArrowUpward,
        iconColor = statusColors.seeding,
        iconBackground = MaterialTheme.colorScheme.primaryContainer,
        label = stringResource(R.string.speed_limits_upload),
        input = upload,
        active = !editingDownload,
        onClick = { editingDownload = false },
    )
    val activeBytes = active.bytesPerSecond
    Text(
        if (activeBytes == null) stringResource(R.string.speed_limits_no_limit)
        else stringResource(R.string.speed_limits_approx, ((activeBytes + KIB / 2) / KIB).toString()),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp),
    )

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 14.dp)) {
        UnitSwitch(megabytes = active.megabytes, onSelect = { update(active.copy(megabytes = it)) }, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        FilterChip(
            selected = active.unlimited,
            onClick = { update(active.copy(unlimited = !active.unlimited)) },
            label = { Text(stringResource(R.string.speed_limits_unlimited)) },
            leadingIcon = { Icon(Icons.Rounded.AllInclusive, contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) },
            shape = RoundedCornerShape(24.dp),
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
            modifier = Modifier.height(48.dp),
        )
    }

    Keypad(onKey = { update(active.press(it)) })

    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.details_cancel)) }
        Spacer(Modifier.width(8.dp))
        Button(onClick = { onConfirm(SpeedLimits(download.bytesPerSecond, upload.bytesPerSecond)) }) {
            Text(stringResource(R.string.speed_limits_set))
        }
    }
}

/** A limit with its value; the active one is outlined and gets the keypad's input. */
@Composable
private fun ValueTile(
    icon: ImageVector,
    iconColor: Color,
    iconBackground: Color,
    label: String,
    input: LimitInput,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (active) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(2.dp, if (active) MaterialTheme.colorScheme.primary else Color.Transparent),
        modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp),
    ) {
        Row(Modifier.padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(iconBackground), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val unlimited = stringResource(R.string.speed_limits_unlimited)
            val unit = stringResource(if (input.megabytes) R.string.speed_limits_unit_mb else R.string.speed_limits_unit_kb)
            Text(
                buildAnnotatedString {
                    if (input.unlimited) {
                        append(unlimited)
                    } else {
                        append(input.text.ifEmpty { "0" }.replace('.', decimalSeparator()))
                        withStyle(SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                            append(" $unit")
                        }
                    }
                },
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun UnitSwitch(megabytes: Boolean, onSelect: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf(false to R.string.speed_limits_unit_kb, true to R.string.speed_limits_unit_mb).forEach { (mb, label) ->
            val selected = mb == megabytes
            Surface(
                selected = selected,
                onClick = { onSelect(mb) },
                shape = RoundedCornerShape(50),
                // tertiaryContainer is the theme's selection pill (the mockups' --sel-bg)
                color = if (selected) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent,
                contentColor = if (selected) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).height(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun Keypad(onKey: (Char) -> Unit) {
    val decimal = stringResource(R.string.speed_limits_decimal)
    val backspace = stringResource(R.string.speed_limits_backspace)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("123", "456", "789", ".0$BACKSPACE").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val utility = !key.isDigit()
                    Surface(
                        onClick = { onKey(key) },
                        shape = RoundedCornerShape(18.dp),
                        color = if (utility) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (utility) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).height(54.dp).semantics {
                            when (key) {
                                '.' -> contentDescription = decimal
                                BACKSPACE -> contentDescription = backspace
                            }
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (key == BACKSPACE) Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null)
                            else Text(if (key == '.') decimalSeparator().toString() else key.toString(), fontSize = 23.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
