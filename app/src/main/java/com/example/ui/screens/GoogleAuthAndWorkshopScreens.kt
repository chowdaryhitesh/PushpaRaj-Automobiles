package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.auth.attemptAutoSignIn
import com.example.auth.findActivity
import com.example.auth.onGoogleSignInClicked
import com.example.data.WorkshopSummary
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@Composable
fun GoogleAuthScreen(
    onSignedIn: (FirebaseUser) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Attempt silent Google Sign-In once for returning users
    LaunchedEffect(activity) {
        if (activity != null) {
            attemptAutoSignIn(activity = activity, onSignedIn = onSignedIn)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(DeepNavy),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DirectionsCar,
                    contentDescription = "PushpaRaj Automobiles",
                    tint = PureWhite,
                    modifier = Modifier.size(38.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "PushpaRaj Automobiles",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = DeepNavy,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Live Multi-Device Workshop Sync",
                style = MaterialTheme.typography.titleSmall,
                color = MutedSteelBlue,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(22.dp))

            SectionCard {
                Text(
                    text = "Connect Admin, Receptionist & Mechanic Phones",
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepNavy
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Sign in with Google to sync walk-in job cards, estimates, spare part requests, inventory stock, and GST invoices in real time across every workshop device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateSecondary
                )

                Spacer(Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SyncHighlightRow(Icons.Default.CloudDone, "Real-time cloud backup & instant multi-device sync")
                    SyncHighlightRow(Icons.Default.Group, "Share one Workshop Sync Code with all 3 roles")
                    SyncHighlightRow(Icons.Default.WifiOff, "Works smoothly during brief network drops")
                }

                if (errorMessage != null) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        color = SoftRedBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SoftRed.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SoftRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftRed
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = {
                        if (activity == null || isLoading) return@Button
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            onGoogleSignInClicked(
                                activity = activity,
                                onSignedIn = { user ->
                                    isLoading = false
                                    onSignedIn(user)
                                },
                                onCancelled = {
                                    isLoading = false
                                },
                                onError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                }
                            )
                        }
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = PureWhite,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Signing in...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Sign in with Google", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncHighlightRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MutedSteelBlue, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = CharcoalText)
    }
}

@Composable
fun WorkshopSetupScreen(
    userEmail: String?,
    userDisplayName: String,
    myWorkshops: List<WorkshopSummary>,
    isBusy: Boolean,
    errorMessage: String?,
    onSelectWorkshop: (String) -> Unit,
    onCreateWorkshop: (String) -> Unit,
    onJoinWorkshop: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var workshopName by remember { mutableStateOf("PushpaRaj Automobiles") }
    var joinCode by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Signed-in Header
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(DeepNavy),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = userDisplayName.take(1).uppercase(),
                            color = PureWhite,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(userDisplayName, style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                        if (!userEmail.isNullOrBlank()) {
                            Text(userEmail, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                        }
                    }
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("setup_sign_out_button")
                    ) {
                        Text("Sign Out", color = SoftRed)
                    }
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = SoftRedBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftRed.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SoftRed, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = SoftRed)
                    }
                }
            }

            // Existing Joined Workshops
            if (myWorkshops.isNotEmpty()) {
                SectionCard {
                    Text("Your Connected Workshops", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tap a workshop to open live multi-device sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    myWorkshops.forEach { ws ->
                        Surface(
                            color = SubtleSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BorderHairline),
                            onClick = { if (!isBusy) onSelectWorkshop(ws.workshopId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("select_workshop_${ws.workshopId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ws.workshopName, style = MaterialTheme.typography.titleSmall, color = DeepNavy)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        "Sync Code: ${ws.joinCode} • ${ws.memberCount} connected account(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateSecondary
                                    )
                                }
                                StatusPill("Open", PureWhite, DeepNavy)
                            }
                        }
                    }
                }
            }

            // Join Existing Workshop (Receptionist / Mechanic / Secondary Phone)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GroupAdd, contentDescription = null, tint = MutedSteelBlue, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Join Existing Workshop", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Receptionist or Mechanic? Enter the Workshop Sync Code from your Admin's More screen to sync live with the workshop.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateSecondary
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.uppercase().take(16) },
                    label = { Text("Workshop Sync Code (e.g. PRA-4821)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_code_input")
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onJoinWorkshop(joinCode) },
                    enabled = !isBusy && joinCode.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = MutedSteelBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("join_workshop_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PureWhite, strokeWidth = 2.dp)
                    } else {
                        Text("Join Workshop & Sync Live", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Create New Workshop (Admin / Owner First-Time Setup)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AddBusiness, contentDescription = null, tint = DeepNavy, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Create New Workshop", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Setting up for the first time? Create a cloud-synced workshop and share its Sync Code with your Receptionist and Mechanics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateSecondary
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = workshopName,
                    onValueChange = { workshopName = it.take(80) },
                    label = { Text("Workshop Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_workshop_name_input")
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onCreateWorkshop(workshopName) },
                    enabled = !isBusy && workshopName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("create_workshop_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PureWhite, strokeWidth = 2.dp)
                    } else {
                        Text("Create Cloud Workshop", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
