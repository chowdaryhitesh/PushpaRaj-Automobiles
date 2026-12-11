package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.UserRole
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    workshopName: String,
    onFinished: () -> Unit
) {
    LaunchedEffect(Unit) {
        delay(950)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_launcher_badge_1796963512112),
                contentDescription = "PushpaRaj Automobiles emblem",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .border(1.5.dp, PureWhite.copy(alpha = 0.2f), RoundedCornerShape(26.dp))
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = workshopName,
                style = MaterialTheme.typography.headlineMedium,
                color = PureWhite,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Workshop Management System",
                style = MaterialTheme.typography.titleMedium,
                color = PureWhite.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Workshop Management Prototype",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
fun PinLoginScreen(
    workshopName: String,
    onPinEntered: (String) -> Boolean,
    onQuickSwitchRole: (UserRole) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun appendDigit(d: String) {
        if (pin.length >= 4) return
        errorMsg = null
        val updated = pin + d
        pin = updated
        if (updated.length == 4) {
            val ok = onPinEntered(updated)
            if (!ok) {
                errorMsg = "Invalid staff PIN. Try 1234 (Admin), 2345 (Receptionist), or 3456 (Mechanic)."
                pin = ""
            }
        }
    }

    Surface(
        color = CanvasBackground,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))
            Image(
                painter = painterResource(id = R.drawable.img_launcher_badge_1796963512112),
                contentDescription = "PushpaRaj Automobiles logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = workshopName,
                style = MaterialTheme.typography.headlineMedium,
                color = DeepNavy,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Enter your 4-digit staff PIN to continue",
                style = MaterialTheme.typography.bodyMedium,
                color = SlateSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            // 4-dot PIN display
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { idx ->
                    val filled = idx < pin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) DeepNavy else PureWhite)
                            .border(
                                width = 1.5.dp,
                                color = if (errorMsg != null) SoftRed else if (filled) DeepNavy else SlateMuted,
                                shape = CircleShape
                            )
                    )
                }
            }

            AnimatedVisibility(visible = errorMsg != null, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftRed,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp, start = 12.dp, end = 12.dp)
                )
            }

            Spacer(Modifier.height(24.dp))

            // iOS-style Numeric Keypad
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("CLR", "0", "DEL")
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 290.dp)
            ) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { key ->
                            Surface(
                                color = if (key == "CLR" || key == "DEL") Color.Transparent else PureWhite,
                                shape = CircleShape,
                                shadowElevation = if (key == "CLR" || key == "DEL") 0.dp else 1.5.dp,
                                border = if (key == "CLR" || key == "DEL") null else BorderStroke(1.dp, BorderHairline),
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        when (key) {
                                            "CLR" -> {
                                                pin = ""
                                                errorMsg = null
                                            }
                                            "DEL" -> {
                                                if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                            }
                                            else -> appendDigit(key)
                                        }
                                    }
                                    .testTag("pin_key_$key")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    when (key) {
                                        "DEL" -> Icon(
                                            Icons.AutoMirrored.Filled.Backspace,
                                            contentDescription = "Delete digit",
                                            tint = SlateSecondary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        "CLR" -> Text(
                                            text = "Clear",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateSecondary
                                        )
                                        else -> Text(
                                            text = key,
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeepNavy
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            // Quick Demo Role Switcher Card
            Surface(
                color = PureWhite,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Quick Demo Role Access",
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepNavy
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap any role to experience the client prototype immediately, or enter its PIN above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DemoRoleChip(
                            title = "Admin",
                            pin = "1234",
                            icon = Icons.Default.AdminPanelSettings,
                            onClick = { onQuickSwitchRole(UserRole.ADMIN) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_role_admin")
                        )
                        DemoRoleChip(
                            title = "Reception",
                            pin = "2345",
                            icon = Icons.Default.SupportAgent,
                            onClick = { onQuickSwitchRole(UserRole.RECEPTIONIST) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_role_receptionist")
                        )
                        DemoRoleChip(
                            title = "Mechanic",
                            pin = "3456",
                            icon = Icons.Default.Build,
                            onClick = { onQuickSwitchRole(UserRole.MECHANIC) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_role_mechanic")
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DemoRoleChip(
    title: String,
    pin: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SubtleSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = title, tint = DeepNavy, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, color = CharcoalText, fontWeight = FontWeight.SemiBold)
            Text("PIN $pin", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MutedSteelBlue)
        }
    }
}
