package com.family.remote.support.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.R

/**
 * ui/components/InfoSheet.kt — the "technical details" bottom sheet
 * (Phase 3, NEW_UI_DESIGN_SPEC §4/§5): diag-log tails, coordinates,
 * engine stats are HONEST but developer-grade; they now live behind one
 * quiet "technical information" expander instead of scaring the elders
 * on the main path (audit §5.17).
 *
 * [trigger] is the row/button that opens the sheet; [title] its heading;
 * [details] the blocks rendered inside (monospace-safe; the caller owns
 * layout). The sheet is dismiss-on-outside-tap + the standard drag handle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(
    title: String,
    details: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open = rememberOpenState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        TextButton(
            onClick = { open.value = true },
            modifier = Modifier.padding(vertical = 2.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null, // the label carries meaning
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(R.string.cmn_technical))
        }
    }
    if (open.value) {
        ModalBottomSheet(onDismissRequest = { open.value = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                details()
            }
        }
    }
}

/** A remember-saveable open flag for the sheet (survives config changes). */
@Composable
private fun rememberOpenState(): androidx.compose.runtime.MutableState<Boolean> {
    return androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
}
