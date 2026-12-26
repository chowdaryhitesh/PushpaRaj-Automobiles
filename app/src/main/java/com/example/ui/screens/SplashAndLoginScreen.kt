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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.StaffAccount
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
                text = "Multi-Device Workshop Cloud",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.55f)
            )
        }
    }
}

@Composable
fun PinLoginScreen(
    workshopName: String,
    staffAccounts: List<StaffAccount>,
    onPinEntered: (String) -> Boolean,
    onSelectStaff: (StaffAccount) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val activeStaff = remember(staffAccounts) { staffAccounts.filter { it.active } }
    val managementStaff = remember(activeStaff) {
        activeStaff.filter { it.role == UserRole.ADMIN || it.role == UserRole.RECEPTIONIST }
    }
    val mechanicStaff = remember(activeStaff) {
        activeStaff.filter { it.role == UserRole.MECHANIC }
    }

    fun appendDigit(d: String) {
        if (pin.length >= 4) return
        errorMsg = null
        val updated = pin + d
        pin = updated
        if (updated.length == 4) {
            val ok = onPinEntered(updated)
            if (!ok) {
                errorMsg = "Invalid staff PIN. Enter any active staff PIN or tap a login card below."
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
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(6.dp))
                Image(
                    painter = painterResource(id = R.drawable.img_launcher_badge_1796963512112),
                    contentDescription = "PushpaRaj Automobiles logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                Spacer(Modifier.height(12.dp))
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

                Spacer(Modifier.height(20.dp))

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
                        modifier = Modifier.padding(top = 10.dp, start = 12.dp, end = 12.dp)
                    )
                }

                Spacer(Modifier.height(20.dp))

                // Numeric Keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("CLR", "0", "DEL")
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.widthIn(max = 280.dp)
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
                                        .size(68.dp)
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
                                                fontSize = 23.sp,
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

                Spacer(Modifier.height(22.dp))

                // Organized Staff Logins Card (1 Admin, 1 Receptionist, 3 Mechanics)
                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Workshop Staff Logins",
                            style = MaterialTheme.typography.titleSmall,
                            color = DeepNavy,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${activeStaff.count { it.role == UserRole.ADMIN }} Admin • ${activeStaff.count { it.role == UserRole.RECEPTIONIST }} Receptionist • ${mechanicStaff.size} Mechanics",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateSecondary
                        )

                        if (managementStaff.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "ADMIN & FRONT DESK",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                managementStaff.forEach { staff ->
                                    StaffLoginTile(
                                        staff = staff,
                                        onClick = { onSelectStaff(staff) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("quick_staff_${staff.id}")
                                    )
                                }
                            }
                        }

                        if (mechanicStaff.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "MECHANICS (${mechanicStaff.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            mechanicStaff.chunked(3).forEach { chunk ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    chunk.forEach { staff ->
                                        StaffLoginTile(
                                            staff = staff,
                                            onClick = { onSelectStaff(staff) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("quick_staff_${staff.id}")
                                        )
                                    }
                                    repeat(3 - chunk.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StaffLoginTile(
    staff: StaffAccount,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (staff.role) {
        UserRole.ADMIN -> Icons.Default.AdminPanelSettings
        UserRole.RECEPTIONIST -> Icons.Default.SupportAgent
        UserRole.MECHANIC -> Icons.Default.Build
    }
    val accentBg = when (staff.role) {
        UserRole.ADMIN -> MutedBlueSoft
        UserRole.RECEPTIONIST -> SoftTealBg
        UserRole.MECHANIC -> SubtleSurface
    }
    val iconTint = when (staff.role) {
        UserRole.ADMIN -> DeepNavy
        UserRole.RECEPTIONIST -> SoftTeal
        UserRole.MECHANIC -> MutedSteelBlue
    }

    Surface(
        color = accentBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = staff.name, tint = iconTint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = staff.name,
                style = MaterialTheme.typography.labelMedium,
                color = CharcoalText,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = staff.role.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MutedSteelBlue
            )
        }
    }
}
