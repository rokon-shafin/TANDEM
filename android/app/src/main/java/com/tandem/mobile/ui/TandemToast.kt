package com.tandem.mobile.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

/**
 * The kind of feedback a toast carries.
 *
 * <p>The tone decides the icon, the accent colour and how long the toast stays on screen.
 */
internal enum class ToastTone {
    /** Something worked. */
    Success,

    /** Something needs attention but the action still completed. */
    Warning,

    /** Something failed. */
    Error,

    /** Neutral information. */
    Info
}

/**
 * A single message shown over the interface.
 *
 * @param id identifies the toast so a newer message replaces the older one rather than stacking.
 */
internal data class ToastMessage(
    val id: Long,
    val text: String,
    val tone: ToastTone = ToastTone.Info,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

/** How long each tone stays on screen. Errors linger; successes move on quickly. */
private fun ToastTone.durationMillis(): Long = when (this) {
    ToastTone.Success -> 2600
    ToastTone.Info -> 2800
    ToastTone.Warning -> 3600
    ToastTone.Error -> 4600
}

/**
 * The host for the app's toast messages.
 *
 * <p>It renders above the content, inside the safe area, and slides in from the bottom edge so it
 * never covers the navigation bar. Messages replace one another rather than stacking up, which
 * keeps the screen readable when several requests finish at once.
 */
@Composable
internal fun ToastHost(
    message: ToastMessage?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = LocalTandemAppearance.current.reduceMotion

    Box(modifier.fillMaxWidth().zIndex(10f), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = message != null,
            enter = if (reduced) fadeIn(tween(TandemMotion.FAST)) else TandemMotion.toastEnter(),
            exit = if (reduced) fadeOut(tween(TandemMotion.FAST)) else TandemMotion.toastExit()
        ) {
            val current = message ?: return@AnimatedVisibility
            LaunchedEffect(current.id) {
                delay(current.tone.durationMillis())
                onDismiss()
            }
            TandemToast(current, onDismiss)
        }
    }
}

/** The toast surface itself. */
@Composable
private fun TandemToast(message: ToastMessage, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tokens = rememberTandemSurfaceTokens()
    // Status colours by meaning: teal success/info, amber warning, red error only.
    val accent = when (message.tone) {
        ToastTone.Success -> tokens.infoText
        ToastTone.Warning -> tokens.amberText
        ToastTone.Error -> scheme.error
        ToastTone.Info -> tokens.infoText
    }
    val icon: ImageVector = when (message.tone) {
        ToastTone.Success -> Icons.Default.CheckCircle
        ToastTone.Warning -> Icons.Default.Warning
        ToastTone.Error -> Icons.Default.Error
        ToastTone.Info -> Icons.Default.Info
    }
    val shape = RoundedCornerShape(22.dp)

    Row(
        Modifier
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(
                // A vertical gradient gives the toast a slight lift off the page.
                Brush.verticalGradient(
                    listOf(
                        scheme.surfaceContainerHighest.copy(alpha = .98f),
                        scheme.surfaceContainerHigh.copy(alpha = .98f)
                    )
                )
            )
            .border(1.dp, accent.copy(alpha = .28f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            message.text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface
        )
        if (message.actionLabel != null && message.onAction != null) {
            Spacer(Modifier.width(10.dp))
            androidx.compose.material3.TextButton(onClick = {
                message.onAction.invoke()
                onDismiss()
            }) {
                Text(message.actionLabel, color = accent, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.width(4.dp))
        androidx.compose.material3.TextButton(onClick = onDismiss) {
            Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}
