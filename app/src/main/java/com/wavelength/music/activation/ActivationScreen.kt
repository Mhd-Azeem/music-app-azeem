package com.wavelength.music.activation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import com.wavelength.music.ui.components.glowBounceHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date

@Composable
fun ActivationScreen(
    onBack: () -> Unit,
    onAdminClick: () -> Unit = {},
    viewModel: ActivationViewModel = hiltViewModel()
) {
    val activation by viewModel.activation.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var email by remember(activation.email) { mutableStateOf(activation.email) }
    var selectedTab by remember { mutableIntStateOf(1) }
    val hasSession = activation.email.isNotBlank()

    LaunchedEffect(Unit) { viewModel.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Email Activation") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onAdminClick) { Text("Admin") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!hasSession) {
                Text("AzMusic", style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.align(Alignment.CenterHorizontally))
                Text("Your music. Your world.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally))
                val switchTo: (Int) -> Unit = { next ->
                    if (!isLoading && next != selectedTab) {
                        selectedTab = next
                        viewModel.clearMessage()
                    }
                }
                Box(Modifier.fillMaxWidth().padding(top = 24.dp)
                    .pointerInput(selectedTab, isLoading) {
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragCancel = { drag = 0f },
                            onDragEnd = {
                                if (shouldSwitchActivationCard(drag, 48.dp.toPx(), isLoading)) switchTo(1 - selectedTab)
                            }
                        ) { change, amount -> change.consume(); drag += amount }
                    }) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                            .rotate(-6f).clickable(enabled = !isLoading) { switchTo(1 - selectedTab) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Text(if (selectedTab == 1) "Register ↗" else "Login ↗",
                            modifier = Modifier.padding(16.dp))
                        Box(Modifier.height(120.dp))
                    }
                    AnimatedContent(
                        targetState = selectedTab,
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                        transitionSpec = {
                            val direction = if (targetState == 0) 1 else -1
                            (slideInHorizontally(tween(320)) { direction * it / 2 } + fadeIn(tween(320)))
                                .togetherWith(slideOutHorizontally(tween(240)) { -direction * it / 2 } + fadeOut(tween(240)))
                        },
                        label = "Activation card"
                    ) { tab ->
                        Card(Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(if (tab == 1) "Login" else "Register", style = MaterialTheme.typography.headlineMedium)
                                Text(if (tab == 1) "Welcome back. Your music is waiting." else "Request access to your music.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val valid = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
                                OutlinedTextField(
                                    value = email, onValueChange = { email = it },
                                    modifier = Modifier.fillMaxWidth(), enabled = !isLoading,
                                    label = { Text("Gmail address") }, singleLine = true,
                                    isError = email.isNotBlank() && !valid,
                                    supportingText = { if (email.isNotBlank() && !valid) Text("Enter a valid email address") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                                )
                                Button(onClick = {
                                    if (tab == 0) viewModel.requestActivation(email.trim())
                                    else viewModel.loginExisting(email.trim())
                                }, enabled = !isLoading && valid && tab == selectedTab, modifier = Modifier.fillMaxWidth()) {
                                    if (isLoading) ActivationGlowBounce() else Text(if (tab == 0) "Request access" else "Continue")
                                }
                            }
                        }
                    }
                }
                Text("← Swipe cards to switch →", modifier = Modifier.align(Alignment.CenterHorizontally),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { switchTo(1) }, enabled = !isLoading && selectedTab != 1) { Text("Login") }
                    TextButton(onClick = { switchTo(0) }, enabled = !isLoading && selectedTab != 0) { Text("Register") }
                }
            } else {
                Text(
                    text = statusTitle(activation.status),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(activation.email, style = MaterialTheme.typography.bodyLarge)
                Text(
                    "This email stays logged in on this device until you tap Log out.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = statusDescription(activation, viewModel.getRemainingDays()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                activation.expirationDate?.let { expiration ->
                    Text(
                        text = "Expires: ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(expiration))}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                when (activation.status) {
                    ActivationStatus.PENDING, ActivationStatus.ACTIVE -> {
                        Button(
                            onClick = viewModel::refresh,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoading) ActivationGlowBounce() else Text("Refresh status")
                        }
                    }

                    ActivationStatus.NOT_ACTIVATED,
                    ActivationStatus.EXPIRED,
                    ActivationStatus.REJECTED,
                    ActivationStatus.REVOKED -> {
                        Button(
                            onClick = { viewModel.requestActivation(activation.email) },
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoading) ActivationGlowBounce() else Text("Request Access Again")
                        }
                    }
                }

                OutlinedButton(
                    onClick = viewModel::logout,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Log out")
                }
            }

            message?.let {
                Text(it, color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = viewModel::clearMessage) { Text("Dismiss") }
            }
        }
    }
}

private fun statusTitle(status: ActivationStatus): String = when (status) {
    ActivationStatus.NOT_ACTIVATED -> "Not activated"
    ActivationStatus.PENDING -> "Pending approval"
    ActivationStatus.ACTIVE -> "Email activated"
    ActivationStatus.EXPIRED -> "Activation expired"
    ActivationStatus.REJECTED -> "Activation rejected"
    ActivationStatus.REVOKED -> "Activation revoked"
}

private fun statusDescription(record: ActivationRecord, remainingDays: Long): String = when (record.status) {
    ActivationStatus.NOT_ACTIVATED -> "This email has not been activated."
    ActivationStatus.PENDING -> "Your access request is being reviewed."
    ActivationStatus.ACTIVE -> if (record.expirationDate == null) {
        "Lifetime access is active."
    } else {
        "Access is active. Expires in $remainingDays day${if (remainingDays == 1L) "" else "s"}."
    }
    ActivationStatus.EXPIRED -> "Your email activation has expired. Request access again to restore online music."
    ActivationStatus.REJECTED -> "Your access request was not approved."
    ActivationStatus.REVOKED -> "This activation has been deactivated."
}

internal fun shouldSwitchActivationCard(drag: Float, threshold: Float, busy: Boolean): Boolean =
    !busy && threshold > 0f && kotlin.math.abs(drag) >= threshold

@Composable
private fun ActivationGlowBounce() {
    val transition = rememberInfiniteTransition(label = "Activation glow")
    val phase by transition.animateFloat(0f, 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "Phase")
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(72.dp, 26.dp).semantics {
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }) {
        repeat(3) { index ->
            val lift = glowBounceHeight(phase, index)
            val center = Offset(size.width / 2 + (index - 1) * 17.dp.toPx(), size.height * .7f - lift * 9.dp.toPx())
            val radius = 3.5.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .6f), color.copy(alpha = 0f)),
                center = center, radius = radius * 2.4f), radius = radius * 2.4f, center = center)
            drawCircle(color, radius, center)
        }
    }
}
