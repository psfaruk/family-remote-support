package com.family.remote.support.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.R
import com.family.remote.support.ui.LocalWarningColor

/**
 * ui/components/Chips.kt — the chip family the redesign adds (Phase 3,
 * NEW_UI_DESIGN_SPEC §4): AppChip (the ≥48 dp selectable chip — FilterChip's
 * stock ~32 dp height broke the elders' touch-target budget, audit §5.24),
 * CountdownChip (the ONE countdown rendering — the "⏳ " glyph used to be
 * glued by hand at four call sites, audit §5.6), and the unread text chip
 * (status never color-alone — audit §5.23).
 */

/**
 * A selectable filter/choice chip with a ≥48 dp touch target and a
 * wrapped label — the replacement for raw FilterChip rows (which clipped
 * behind horizontalScroll and fell under the touch-target budget).
 */
@Composable
fun AppChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    )
}

/**
 * The ONE countdown chip: word + remaining time + glyph, tone by urgency.
 * Calm (tertiary attention tone) while there is room; warning amber
 * inside [urgentBelowMs]; error when ≤ 0. The time string comes from
 * [timeText] (the caller renders Fmt.mmss/hms with its own locale and
 * now-ticker — only rows that NEED a ticking chip recompose).
 */
@Composable
fun CountdownChip(
    timeText: String,
    label: String,
    remainingMillis: Long,
    modifier: Modifier = Modifier,
    urgentBelowMs: Long = 60_000L,
) {
    val warning = LocalWarningColor.current
    val (bg, fg) = when {
        remainingMillis <= 0L ->
            MaterialTheme.colorScheme.errorContainer to
                MaterialTheme.colorScheme.onErrorContainer
        remainingMillis < urgentBelowMs ->
            warning.copy(alpha = 0.16f) to warning
        else ->
            MaterialTheme.colorScheme.tertiaryContainer to
                MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(shape = CircleShape, color = bg, modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = if (remainingMillis <= 0L) "⌛" else "⏳",
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
            Text(
                text = "$label · $timeText",
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
        }
    }
}

/**
 * A tiny tonal "new" chip for an unread row — the text alternative to the
 * color-only dot (a11y: status is never color alone). tertiaryContainer
 * attention tone; the label is one short word (notif_new).
 */
@Composable
fun NewChip(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.notif_new),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
