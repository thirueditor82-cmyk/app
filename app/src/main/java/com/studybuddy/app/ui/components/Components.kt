package com.studybuddy.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.studybuddy.app.R
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme

/** Buttons and cards shrink slightly while pressed. */
fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(120), label = "pressScale")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** The Study Buddy logo: the graduate robot mascot. Small sizes sit on a white rounded tile. */
@Composable
fun LogoTile(size: Dp = 56.dp, modifier: Modifier = Modifier, tile: Boolean = true) {
    if (!tile) {
        Image(painterResource(R.drawable.logo_mascot), contentDescription = null, modifier = modifier.size(size), contentScale = ContentScale.Fit)
        return
    }
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(Color.White)
            .border(1.dp, SbTheme.colors.border, RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.logo_mascot), contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(size * 0.08f), contentScale = ContentScale.Fit,
        )
    }
}

/** White card with a thin border and 20dp corners (no heavy shadows). */
@Composable
fun SbCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = SbTheme.colors.surface,
    borderColor: Color = SbTheme.colors.border,
    padding: PaddingValues = PaddingValues(Sb.Space2),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val base = modifier.then(if (onClick != null) Modifier.pressScale(interaction) else Modifier)
    if (onClick != null) {
        Surface(
            onClick = onClick, modifier = base, shape = Sb.CardShape, color = color,
            border = BorderStroke(1.dp, borderColor), interactionSource = interaction,
        ) { Column(Modifier.padding(padding), content = content) }
    } else {
        Surface(modifier = base, shape = Sb.CardShape, color = color, border = BorderStroke(1.dp, borderColor)) {
            Column(Modifier.padding(padding), content = content)
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick, enabled = enabled, shape = Sb.ButtonShape,
        interactionSource = interaction,
        colors = ButtonDefaults.buttonColors(
            containerColor = SbTheme.colors.accent, contentColor = SbTheme.colors.onAccent,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier.heightIn(min = 52.dp).pressScale(interaction),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick, enabled = enabled, shape = Sb.ButtonShape,
        interactionSource = interaction,
        border = BorderStroke(1.dp, SbTheme.colors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SbTheme.colors.surface, contentColor = SbTheme.colors.text,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier.heightIn(min = 52.dp).pressScale(interaction),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SbTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = SbTheme.colors.accent) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = Sb.MinTouch)) {
        Text(text, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

/** Fully-rounded chip used for quick actions, filters and options. */
@Composable
fun PillChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: ImageVector? = null,
) {
    val c = SbTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, shape = Sb.PillShape, interactionSource = interaction,
        color = if (selected) c.accentTint else c.surface,
        border = BorderStroke(1.dp, if (selected) c.accent else c.border),
        modifier = modifier.heightIn(min = Sb.MinTouch).pressScale(interaction),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp), tint = if (selected) c.accentDark else c.textMuted)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text, style = MaterialTheme.typography.labelMedium,
                color = if (selected) c.accentDark else c.text, maxLines = 1,
            )
        }
    }
}

/** Three dots that pulse while Buddy is thinking. */
@Composable
fun TypingDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "dots")
    Row(modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(500, delayMillis = i * 160), RepeatMode.Reverse),
                label = "dot$i",
            )
            Box(
                Modifier.size(8.dp).graphicsLayer { this.alpha = alpha }
                    .clip(CircleShape).background(SbTheme.colors.accent),
            )
        }
    }
}

/** Small uppercase label above a group of settings. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelSmall, color = SbTheme.colors.textMuted,
        modifier = modifier.padding(start = 4.dp, top = Sb.Space3, bottom = Sb.Space1),
    )
}

/** A 52dp settings row: label on the left, value (or a custom trailing view) on the right. */
@Composable
fun SettingsRow(
    label: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    icon: ImageVector? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = SbTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Sb.RowHeight)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = Sb.Space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = c.textMuted, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)) }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(
                value, style = MaterialTheme.typography.bodyMedium, color = c.textMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (trailing != null) trailing()
        else if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = c.textMuted)
    }
}

@Composable
fun SettingsSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null) {
    val c = SbTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sb.RowHeight).clickable { onChange(!checked) }
            .padding(horizontal = Sb.Space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = c.text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
        }
        SbSwitch(checked, onChange)
    }
}

@Composable
fun SbSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = SbTheme.colors
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedTrackColor = c.accent, checkedThumbColor = Color.White,
            uncheckedTrackColor = c.divider, uncheckedThumbColor = c.surface, uncheckedBorderColor = c.border,
        ),
    )
}

@Composable
fun CardDivider() = HorizontalDivider(color = SbTheme.colors.divider, thickness = 1.dp)

/** Simple top bar: back arrow + Lora title (+ optional actions). */
@Composable
fun SbTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), tint = SbTheme.colors.text)
            }
        } else Spacer(Modifier.width(12.dp))
        Text(
            title, style = MaterialTheme.typography.headlineSmall, color = SbTheme.colors.text,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        actions()
    }
}

/** Friendly inline error card with an optional retry button. */
@Composable
fun ErrorCard(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = SbTheme.colors
    SbCard(modifier.fillMaxWidth(), color = c.mint, borderColor = c.mintBorder) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = c.text)
        if (onRetry != null) {
            Spacer(Modifier.height(8.dp))
            SbTextButton(stringResource(R.string.retry), onRetry)
        }
    }
}

/** Mint pill used for status (e.g. "Focus Guard on · 1h 20m left today"). */
@Composable
fun StatusPill(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = SbTheme.colors
    Surface(
        onClick = onClick, shape = Sb.PillShape, color = c.mint,
        border = BorderStroke(1.dp, c.mintBorder), modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = c.mintMuted, fontWeight = FontWeight.Medium)
        }
    }
}

/** Icon inside a soft tinted circle, used on tool cards and onboarding. */
@Composable
fun IconBadge(icon: ImageVector, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(SbTheme.colors.accentTint),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = SbTheme.colors.accentDark, modifier = Modifier.size(size * 0.5f)) }
}
