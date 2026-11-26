package com.family.remote.support.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.family.remote.support.R

/**
 * ui/components/SecureQrPlate.kt — the ONE sanctioned hard-color exception
 * (Phase 3, NEW_UI_DESIGN_SPEC §2/§4).
 *
 * A QR code is a machine-read artifact: its data modules need the maximum
 * contrast a scanner will accept, so the plate is always white with black
 * modules regardless of theme. PairScreen used to hand-roll this with raw
 * Color.Black/Color.White hex values (audit §5.10); the exception now
 * lives HERE, documented, bordered and padded through theme tokens, and
 * sized by fillMaxWidth().aspectRatio(1f) — never a fixed dp.
 *
 * [content] renders the QR bitmap/Composable itself; the plate only owns
 * the surface, the border and the honest caption.
 */
@Composable
fun SecureQrPlate(
    modifier: Modifier = Modifier,
    captionRes: Int? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large, // feature 20
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(
            2.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            content()
            if (captionRes != null) {
                Text(
                    text = stringResource(captionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF1A1C1B), // the plate's own dark-on-white
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}
