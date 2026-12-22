package com.tandem.mobile.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tandem.mobile.data.AuthDiagnostics

/**
 * The sign-in screen.
 *
 * <p>The brand block rises into place first and the form follows behind it, so the screen opens
 * with an identity rather than a bare text field. The whole surface is a single elevated panel so
 * the input area has a clear, contained home.
 */
@Composable
internal fun LoginScreenContent(state: AppState, vm: AppViewModel) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var registering by rememberSaveable { mutableStateOf(false) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var invitationCode by rememberSaveable { mutableStateOf("") }
    var brandVisible by remember { mutableStateOf(false) }
    var formVisible by remember { mutableStateOf(false) }
    val reduced = LocalTandemAppearance.current.reduceMotion
    val spacing = LocalTandemSpacing.current

    LaunchedEffect(Unit) {
        if (reduced) {
            brandVisible = true
            formVisible = true
        } else {
            brandVisible = true
            kotlinx.coroutines.delay(110)
            formVisible = true
        }
    }

    val brandProgress by animateFloatAsState(
        targetValue = if (brandVisible) 1f else 0f,
        animationSpec = tween(TandemMotion.SLOW, easing = TandemEaseOut),
        label = "brandIn"
    )
    val formProgress by animateFloatAsState(
        targetValue = if (formVisible) 1f else 0f,
        animationSpec = tween(TandemMotion.SLOW, delayMillis = 60, easing = TandemEaseOut),
        label = "formIn"
    )

    Box(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(spacing.pagePadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = brandProgress
                        translationY = (1f - brandProgress) * 30f
                    },
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    "TANDEM",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.2).sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Your productivity, together.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TandemPanel(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = formProgress
                        translationY = (1f - formProgress) * 34f
                    },
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .93f),
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        if (registering) "Create your account" else "Welcome back",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (registering) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Your name") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    if (registering) {
                        OutlinedTextField(
                            value = invitationCode,
                            onValueChange = { invitationCode = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Invitation code") },
                            supportingText = { Text("Ask your workspace admin for an invitation code. Password needs at least 12 characters.") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                    state.error?.let { error ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = .72f))
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline, null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                error,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (registering) {
                                vm.register(email, displayName, password, invitationCode)
                            } else {
                                val span = AuthDiagnostics.start("login_button")
                                AuthDiagnostics.complete(span)
                                vm.login(email, password)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        enabled = !state.authenticating && email.isNotBlank() && password.isNotBlank() &&
                            (!registering || (displayName.trim().length >= 2 && invitationCode.isNotBlank() && password.length >= 12)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (state.authenticating) {
                            CircularProgressIndicator(
                                Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(if (registering) "Create account" else "Sign in", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(
                        onClick = { registering = !registering },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (registering) "Already have an account? Sign in"
                            else "Have an invitation? Create an account"
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock, null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Connects securely to your TANDEM account",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

