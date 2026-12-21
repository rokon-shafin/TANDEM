package com.tandem.mobile.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/**
 * Bottom-sheet popup used for every editor and confirmation in the phone client.
 *
 * <p>It deliberately keeps the same shape as the Material alert dialog it replaces
 * (title / text / confirmButton / dismissButton) so existing call sites keep their
 * exact actions and callbacks; only the container changed. The sheet itself is the
 * Material 3 modal bottom sheet with a drag handle, so it can be swiped down to
 * dismiss, and its content rises on the snappy spring from [tandemSheetSpring]
 * (about 340 ms) unless the user asked for reduced motion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TandemPopup(
    onDismissRequest: () -> Unit,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduced = LocalTandemAppearance.current.reduceMotion
    val haptics = LocalHapticFeedback.current
    var entered by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) {
        entered = true
        if (!reduced) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val rise by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = if (reduced) spring(dampingRatio = 1f, stiffness = 10_000f) else tandemSheetSpring(),
        label = "sheetContentRise"
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .graphicsLayer {
                    alpha = rise
                    translationY = (1f - rise) * 28f
                    scaleX = 0.985f + rise * 0.015f
                    scaleY = 0.985f + rise * 0.015f
                }
        ) {
            if (title != null) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.titleLarge
                ) { title() }
                Spacer(Modifier.height(10.dp))
            }
            if (text != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) { text() }
                Spacer(Modifier.height(14.dp))
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (dismissButton != null) {
                    dismissButton()
                    Spacer(Modifier.padding(horizontal = 4.dp))
                }
                confirmButton()
            }
        }
    }
}

/** A short haptic tap for completions, honouring the reduce-motion setting. */
@Composable
internal fun rememberTandemHaptic(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val reduced = LocalTandemAppearance.current.reduceMotion
    return remember(haptics, reduced) {
        {
            if (!reduced) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}
