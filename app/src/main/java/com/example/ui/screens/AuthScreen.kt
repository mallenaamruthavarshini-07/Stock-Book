package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.UserEntity
import com.example.ui.components.BiButtonText
import com.example.ui.components.BiPair
import com.example.ui.components.BiPairText
import com.example.ui.components.BiText
import com.example.ui.components.PremiumCard
import com.example.ui.components.SantoorLoveEmblem
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.BrandLightOrange
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandPeach
import com.example.ui.theme.StockBookTheme
import com.example.ui.theme.TeluguFontFamily
import kotlinx.coroutines.delay

/**
 * Restored original magical & emotional Welcome screen:
 * 1. Telugu welcome greeting first ("స్వాగతం")
 * 2. Sequential letter-by-letter zoom-in, settle & zoom-out animation on "Welcome" below
 * 3. Glowing animated Santoor-style love emblem in the center
 * 4. "With lots of love, అమ్మ" / "With lots of love, Amma"
 * 5. Name + Personal PIN authentication ONLY (no email/password login or register UI)
 * 6. Mandatory stacked Telugu first + English below across all labels, buttons & dialogs
 */
@Composable
fun AuthScreen(
    savedUsers: List<UserEntity>,
    ambienceMode: AmbienceMode,
    busy: Boolean,
    errorPair: BiPair?,
    onContinueWithPin: (name: String, pin: String) -> Unit,
    onResetPin: (name: String, newPin: String) -> Unit,
    onSelectSavedUser: (String) -> Unit,
    onToggleTheme: () -> Unit,
    onClearError: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var nameFocused by remember { mutableStateOf(false) }
    var pinFocused by remember { mutableStateOf(false) }
    var showResetPinDialog by remember { mutableStateOf(false) }

    var headerVisible by remember { mutableStateOf(false) }
    var formVisible by remember { mutableStateOf(false) }

    val extras = StockBookTheme.extras
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        headerVisible = true
        delay(220)
        formVisible = true
    }

    DisposableEffect(Unit) {
        onDispose { keyboardController?.hide() }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = if (extras.isDark) BrandLightOrange else BrandOrange,
        unfocusedBorderColor = extras.cardBorder.copy(alpha = 0.7f),
        focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (extras.isDark) 0.92f else 0.96f),
        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (extras.isDark) 0.78f else 0.88f),
        focusedLabelColor = if (extras.isDark) BrandPeach else BrandDarkOrange,
        cursorColor = BrandOrange
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Theme toggle pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onToggleTheme,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, extras.cardBorder.copy(alpha = 0.7f))
                ) {
                    Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (extras.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = stringResource(R.string.common_toggle_theme),
                            tint = if (extras.isDark) BrandPeach else BrandDarkOrange,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // 1. Telugu Welcome First + Sequential Letter-by-Letter "Welcome"
            AnimatedVisibility(
                visible = headerVisible,
                enter = fadeIn(tween(700)) + slideInVertically(tween(700)) { -it / 4 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BiText(
                        resId = R.string.brand_title_display,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            shadow = Shadow(
                                color = (if (extras.isDark) BrandOrange else BrandLightOrange).copy(alpha = 0.45f),
                                offset = Offset(0f, 2f),
                                blurRadius = 12f
                            )
                        ),
                        color = if (extras.isDark) BrandPeach else BrandDarkOrange,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(2.dp))
                    BiText(
                        resId = R.string.welcome_sub_heading,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(10.dp))

                    // Telugu welcome message first
                    SequentialWelcomeWord(
                        isTelugu = true,
                        animated = ambienceMode != AmbienceMode.OFF
                    )
                    // English "Welcome" with sequential letter-by-letter animation immediately below
                    SequentialWelcomeWord(
                        isTelugu = false,
                        animated = ambienceMode != AmbienceMode.OFF
                    )

                    Spacer(Modifier.height(4.dp))

                    // Glowing Santoor-style love symbol in center
                    SantoorLoveEmblem(size = 148.dp, ambienceMode = ambienceMode)

                    Spacer(Modifier.height(4.dp))

                    // Emotional dedication directly below the emblem
                    Text(
                        text = "With lots of love, అమ్మ",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = TeluguFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp
                        ),
                        color = if (extras.isDark) BrandLightOrange else BrandDarkOrange,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "With lots of love, Amma",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // 2. Emotional rounded Name + Personal PIN Login Section ONLY
            AnimatedVisibility(
                visible = formVisible,
                enter = fadeIn(tween(650)) + slideInVertically(tween(650)) { it / 3 }
            ) {
                PremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = 20.dp,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (extras.isDark) 0.90f else 0.94f),
                    borderColor = (if (extras.isDark) BrandLightOrange else BrandOrange).copy(alpha = if (extras.isDark) 0.36f else 0.28f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (nameFocused) Modifier.shadow(12.dp, RoundedCornerShape(22.dp), ambientColor = BrandOrange, spotColor = BrandLightOrange)
                                else Modifier.shadow(4.dp, RoundedCornerShape(22.dp), ambientColor = BrandOrange.copy(alpha = 0.25f))
                            )
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; onClearError() },
                            label = { BiText(R.string.auth_your_name, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Person,
                                    null,
                                    tint = if (nameFocused) BrandOrange else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(22.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { nameFocused = it.isFocused }
                                .testTag("auth_name_input")
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (pinFocused) Modifier.shadow(12.dp, RoundedCornerShape(22.dp), ambientColor = BrandOrange, spotColor = BrandLightOrange)
                                else Modifier.shadow(4.dp, RoundedCornerShape(22.dp), ambientColor = BrandOrange.copy(alpha = 0.25f))
                            )
                    ) {
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { raw ->
                                if (raw.length <= 8 && raw.all { it.isDigit() }) {
                                    pin = raw
                                    onClearError()
                                }
                            },
                            label = { BiText(R.string.auth_personal_pin, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Pin,
                                    null,
                                    tint = if (pinFocused) BrandOrange else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPin = !showPin }) {
                                    Icon(
                                        if (showPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = stringResource(R.string.common_toggle_pin)
                                    )
                                }
                            },
                            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            shape = RoundedCornerShape(22.dp),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { pinFocused = it.isFocused }
                                .testTag("auth_pin_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showResetPinDialog = true; onClearError() }) {
                            BiText(
                                R.string.auth_forgot_pin,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (extras.isDark) BrandLightOrange else BrandDarkOrange,
                                horizontalAlignment = Alignment.End
                            )
                        }
                    }

                    if (errorPair != null) {
                        Spacer(Modifier.height(4.dp))
                        BiPairText(
                            telugu = errorPair.te,
                            english = errorPair.en,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    GlowingContinueButton(
                        busy = busy,
                        animated = ambienceMode != AmbienceMode.OFF,
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            onContinueWithPin(name, pin)
                        },
                        modifier = Modifier.testTag("auth_submit_button")
                    )
                }
            }

            if (savedUsers.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                    BiText(
                        R.string.auth_saved_accounts,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    savedUsers.forEach { saved ->
                        Surface(
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                onSelectSavedUser(saved.id)
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, extras.cardBorder.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(BrandOrange.copy(alpha = 0.16f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.Favorite, null, tint = extras.orange, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = saved.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = extras.darkOrange, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showResetPinDialog) {
        var resetName by remember { mutableStateOf(name) }
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                showResetPinDialog = false
            },
            title = { BiText(R.string.auth_reset_pin_title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BiText(R.string.auth_reset_pin_body, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                    OutlinedTextField(
                        value = resetName,
                        onValueChange = { resetName = it },
                        label = { BiText(R.string.auth_your_name, style = MaterialTheme.typography.labelMedium) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { raw -> if (raw.length <= 8 && raw.all { it.isDigit() }) newPin = raw },
                        label = { BiText(R.string.auth_new_pin, style = MaterialTheme.typography.labelMedium) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        onResetPin(resetName, newPin)
                        showResetPinDialog = false
                    }
                ) { BiButtonText(R.string.auth_reset_pin_action, color = MaterialTheme.colorScheme.onPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showResetPinDialog = false }) {
                    BiButtonText(R.string.action_cancel)
                }
            }
        )
    }
}

@Composable
private fun SequentialWelcomeWord(
    isTelugu: Boolean,
    animated: Boolean
) {
    val units = remember(isTelugu) {
        if (isTelugu) listOf("స్వా", "గ", "తం")
        else listOf("W", "e", "l", "c", "o", "m", "e")
    }
    val extras = StockBookTheme.extras
    val transition = rememberInfiniteTransition(label = if (isTelugu) "welcome_te" else "welcome_en")
    val wave by transition.animateFloat(
        initialValue = -1f,
        targetValue = units.size + 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "welcome_wave"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(if (isTelugu) 6.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        units.forEachIndexed { idx, cluster ->
            val distance = kotlin.math.abs(wave - idx)
            val emphasis = if (animated) (1f - (distance / 1.35f)).coerceIn(0f, 1f) else 0f
            val scale = 1f + 0.30f * emphasis
            val letterColor = if (emphasis > 0.35f) {
                if (extras.isDark) BrandPeach else BrandOrange
            } else {
                if (isTelugu) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = cluster,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = if (isTelugu) TeluguFontFamily else MaterialTheme.typography.displaySmall.fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isTelugu) 28.sp else 24.sp,
                    shadow = if (emphasis > 0.25f) Shadow(
                        color = BrandLightOrange.copy(alpha = 0.65f * emphasis),
                        offset = Offset(0f, 0f),
                        blurRadius = 16f
                    ) else null
                ),
                color = letterColor,
                modifier = Modifier.scale(scale)
            )
        }
    }
}

@Composable
private fun GlowingContinueButton(
    busy: Boolean,
    animated: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = StockBookTheme.extras
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "continue_press_scale"
    )

    val glowTransition = rememberInfiniteTransition(label = "continue_glow")
    val glowAlpha by glowTransition.animateFloat(
        initialValue = 0.32f,
        targetValue = 0.68f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "continue_glow_alpha"
    )

    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .scale(pressScale)
            .shadow(
                elevation = if (animated) 14.dp else 8.dp,
                shape = shape,
                ambientColor = BrandOrange.copy(alpha = if (animated) glowAlpha else 0.4f),
                spotColor = BrandDarkOrange.copy(alpha = if (animated) glowAlpha else 0.45f)
            )
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        if (extras.isDark) BrandOrange else BrandLightOrange,
                        BrandOrange,
                        BrandDarkOrange
                    )
                )
            )
            .border(
                BorderStroke(1.dp, BrandPeach.copy(alpha = if (animated) 0.65f else 0.35f)),
                shape
            )
            .clickable(
                enabled = !busy,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .height(58.dp),
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BiButtonText(R.string.action_continue, color = Color.White)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}
