package com.studybuddy.app.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.core.notifications.Notifications
import com.studybuddy.app.focusguard.FocusPermissions
import com.studybuddy.app.focusguard.pin.NewPinPad
import com.studybuddy.app.parent.PairingPanel
import com.studybuddy.app.settings.Languages
import com.studybuddy.app.settings.LevelPicker
import com.studybuddy.app.settings.Levels
import com.studybuddy.app.ui.components.LogoTile
import com.studybuddy.app.ui.components.OnResume
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(onFinished: () -> Unit, vm: OnboardingViewModel = hiltViewModel()) {
    val step by vm.step.collectAsStateWithLifecycle()
    BackHandler(enabled = step != OnboardingStep.LANGUAGE) { vm.back() }

    Box(Modifier.fillMaxSize().background(SbTheme.colors.background).systemBarsPadding().imePadding()) {
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn(tween(Sb.MotionMs)) togetherWith fadeOut(tween(Sb.MotionMs)) },
            label = "onboarding",
        ) { s ->
            when (s) {
                OnboardingStep.INTRO -> {
                    val lang by vm.language.collectAsStateWithLifecycle()
                    IntroPages(languageName = Languages.find(lang).nativeName, onChangeLanguage = vm::back, onDone = vm::next)
                }
                OnboardingStep.LANGUAGE -> LanguageStep(vm)
                OnboardingStep.PROFILE -> ProfileStep(vm)
                OnboardingStep.PARENT_PAIR -> ParentPairStep(vm)
                OnboardingStep.PERM_USAGE -> PermissionStep(PermissionKind.USAGE, vm::next)
                OnboardingStep.PERM_OVERLAY -> PermissionStep(PermissionKind.OVERLAY, vm::next)
                OnboardingStep.PERM_NOTIFICATIONS -> PermissionStep(PermissionKind.NOTIFICATIONS, vm::next)
                OnboardingStep.SET_PIN -> PinStep { pin -> vm.setPinAndFinish(pin, onFinished) }
            }
        }
    }
}

private data class IntroPage(val icon: ImageVector, val title: Int, val body: Int)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IntroPages(languageName: String, onChangeLanguage: () -> Unit, onDone: () -> Unit) {
    val pages = listOf(
        IntroPage(Icons.Outlined.AutoAwesome, R.string.intro1_title, R.string.intro1_body),
        IntroPage(Icons.Outlined.Layers, R.string.intro2_title, R.string.intro2_body),
        IntroPage(Icons.Outlined.Shield, R.string.intro3_title, R.string.intro3_body),
    )
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(Sb.ScreenPadding)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LogoTile(36.dp)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = SbTheme.colors.text)
            Spacer(Modifier.weight(1f))
            SbTextButton("🌐 $languageName", onChangeLanguage)
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val p = pages[page]
            Column(
                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (page == 0) FullLogo() else Illustration(p.icon)
                Spacer(Modifier.height(40.dp))
                Text(
                    stringResource(p.title), style = MaterialTheme.typography.headlineMedium,
                    color = SbTheme.colors.text, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(p.body), style = MaterialTheme.typography.bodyLarge,
                    color = SbTheme.colors.textMuted, textAlign = TextAlign.Center,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(
                    Modifier.padding(4.dp).size(width = if (i == pager.currentPage) 20.dp else 8.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(if (i == pager.currentPage) SbTheme.colors.accent else SbTheme.colors.border),
                )
            }
        }
        val last = pager.currentPage == pages.lastIndex
        PrimaryButton(
            text = stringResource(if (last) R.string.get_started else R.string.next),
            onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The full Study Buddy logo (mascot + name) on a white card, so it reads in dark mode too. */
@Composable
private fun FullLogo() {
    Image(
        painterResource(R.drawable.logo_full), contentDescription = stringResource(R.string.app_name),
        modifier = Modifier.height(190.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).padding(18.dp),
        contentScale = ContentScale.Fit,
    )
}

/** Calm "illustration": an icon on layered soft circles. */
@Composable
private fun Illustration(icon: ImageVector) {
    val c = SbTheme.colors
    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(220.dp).clip(CircleShape).background(c.mint))
        Box(Modifier.size(150.dp).clip(CircleShape).background(c.accentTint))
        Box(Modifier.size(92.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.onAccent, modifier = Modifier.size(44.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 30.dp).size(18.dp).clip(CircleShape).background(c.accentTint))
        Box(Modifier.align(Alignment.BottomStart).padding(bottom = 36.dp, start = 24.dp).size(12.dp).clip(CircleShape).background(c.mintBorder))
    }
}

@Composable
private fun LanguageStep(vm: OnboardingViewModel) {
    val selected by vm.language.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Sb.ScreenPadding)) {
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.choose_language), style = MaterialTheme.typography.headlineMedium, color = SbTheme.colors.text)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.choose_language_body), style = MaterialTheme.typography.bodyMedium, color = SbTheme.colors.textMuted)
        Spacer(Modifier.height(24.dp))
        Languages.all.forEach { lang ->
            val isSel = lang.tag == selected
            SbCard(
                onClick = { vm.chooseLanguage(lang.tag) },
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                color = if (isSel) SbTheme.colors.accentTint else SbTheme.colors.surface,
                borderColor = if (isSel) SbTheme.colors.accent else SbTheme.colors.border,
                padding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            ) {
                Text(lang.nativeName, style = MaterialTheme.typography.headlineSmall, color = SbTheme.colors.text)
                if (lang.nativeName != lang.englishName) {
                    Text(lang.englishName, style = MaterialTheme.typography.bodyMedium, color = SbTheme.colors.textMuted)
                }
            }
        }
    }
}

/**
 * School students pair with a parent's phone before going on. There is no Skip: the Next button
 * only appears once a parent has typed the code (or when this build has no cloud to pair with).
 */
@Composable
private fun ParentPairStep(vm: OnboardingViewModel) {
    val name by vm.name.collectAsStateWithLifecycle()
    var paired by rememberSaveable { mutableStateOf(false) }
    val available = remember { vm.parentPairingAvailable }
    Column(Modifier.fillMaxSize().padding(Sb.ScreenPadding)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.size(72.dp).clip(CircleShape).background(SbTheme.colors.accentTint), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.FamilyRestroom, null, tint = SbTheme.colors.accent, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.pair_title), style = MaterialTheme.typography.headlineMedium,
                color = SbTheme.colors.text, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.pair_body), style = MaterialTheme.typography.bodyMedium,
                color = SbTheme.colors.textMuted, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            PairingPanel(studentName = name, onPaired = { paired = true })
        }
        PrimaryButton(
            stringResource(R.string.next), onClick = vm::next,
            enabled = paired || !available, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
    }
}

/** Last step: a parent creates the PIN that protects Focus Guard, then the app opens. */
@Composable
private fun PinStep(onSet: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Sb.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        Box(Modifier.size(72.dp).clip(CircleShape).background(SbTheme.colors.accentTint), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Lock, null, tint = SbTheme.colors.accent, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.onb_pin_title), style = MaterialTheme.typography.headlineMedium,
            color = SbTheme.colors.text, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.onb_pin_body), style = MaterialTheme.typography.bodyMedium,
            color = SbTheme.colors.textMuted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        NewPinPad(onSet)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileStep(vm: OnboardingViewModel) {
    val name by vm.name.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(Sb.ScreenPadding)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.about_you), style = MaterialTheme.typography.headlineMedium, color = SbTheme.colors.text)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.about_you_body), style = MaterialTheme.typography.bodyMedium, color = SbTheme.colors.textMuted)
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = name, onValueChange = vm::setName,
                label = { Text(stringResource(R.string.your_name)) },
                singleLine = true, shape = Sb.ButtonShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                colors = sbTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.your_level), style = MaterialTheme.typography.titleMedium, color = SbTheme.colors.text)
            Spacer(Modifier.height(12.dp))
            LevelPicker(level, vm::setLevel)
        }
        PrimaryButton(
            stringResource(R.string.next), onClick = { vm.saveProfile(); vm.next() },
            enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
    }
}

@Composable
fun sbTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SbTheme.colors.accent,
    unfocusedBorderColor = SbTheme.colors.border,
    focusedContainerColor = SbTheme.colors.surface,
    unfocusedContainerColor = SbTheme.colors.surface,
    focusedLabelColor = SbTheme.colors.accent,
    cursorColor = SbTheme.colors.accent,
)

enum class PermissionKind { USAGE, OVERLAY, NOTIFICATIONS }

/** One permission per screen, explained in simple words, with a button to the right settings page. */
@Composable
fun PermissionStep(kind: PermissionKind, onNext: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(false) }
    fun refresh() {
        granted = when (kind) {
            PermissionKind.USAGE -> FocusPermissions.hasUsageAccess(context)
            PermissionKind.OVERLAY -> FocusPermissions.canDrawOverlays(context)
            PermissionKind.NOTIFICATIONS -> Notifications.canPost(context)
        }
    }
    OnResume { refresh() }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    val (icon, title, body) = when (kind) {
        PermissionKind.USAGE -> Triple(Icons.Outlined.BarChart, R.string.perm_usage_title, R.string.perm_usage_body)
        PermissionKind.OVERLAY -> Triple(Icons.Outlined.Shield, R.string.perm_overlay_title, R.string.perm_overlay_body)
        PermissionKind.NOTIFICATIONS -> Triple(Icons.Outlined.Notifications, R.string.perm_notif_title, R.string.perm_notif_body)
    }
    Column(
        Modifier.fillMaxSize().padding(Sb.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(48.dp))
            Illustration(icon)
            Spacer(Modifier.height(32.dp))
            Text(stringResource(title), style = MaterialTheme.typography.headlineMedium, color = SbTheme.colors.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = SbTheme.colors.textMuted, textAlign = TextAlign.Center)
            if (granted) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = SbTheme.colors.accent)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.allowed), color = SbTheme.colors.accent, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (granted) {
            PrimaryButton(stringResource(R.string.next), onNext, Modifier.fillMaxWidth())
        } else {
            PrimaryButton(
                stringResource(R.string.open_settings),
                onClick = {
                    when (kind) {
                        PermissionKind.USAGE -> context.startActivity(FocusPermissions.usageAccessIntent())
                        PermissionKind.OVERLAY -> context.startActivity(FocusPermissions.overlayIntent(context))
                        PermissionKind.NOTIFICATIONS ->
                            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else context.startActivity(FocusPermissions.notificationSettingsIntent(context))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            SbTextButton(stringResource(R.string.skip_for_now), onNext, Modifier.padding(top = 4.dp))
        }
    }
}
