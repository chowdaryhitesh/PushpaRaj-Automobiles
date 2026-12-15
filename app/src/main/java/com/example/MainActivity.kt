package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutGoogle
import com.example.data.*
import com.example.ui.components.IosBottomNavBar
import com.example.ui.components.IosTopBar
import com.example.ui.components.NavTabItem
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.ActionResult
import com.example.viewmodel.CloudSyncStatus
import com.example.viewmodel.WorkshopViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private sealed interface OverlayRoute {
    data class JobDetail(val jobId: String) : OverlayRoute
    data object Notifications : OverlayRoute
    data object Invoices : OverlayRoute
    data object Customers : OverlayRoute
    data object Settings : OverlayRoute
    data object NewWalkInJob : OverlayRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AutoCareTheme {
                AutoCareAppRoot()
            }
        }
    }
}

@Composable
fun AutoCareAppRoot() {
    var showSplash by remember { mutableStateOf(true) }
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (showSplash) {
        SplashScreen(
            workshopName = "PushpaRaj Automobiles",
            onFinished = { showSplash = false }
        )
        return
    }

    val signedInUser = firebaseUser
    if (signedInUser == null) {
        GoogleAuthScreen(onSignedIn = { /* authStateFlow updates automatically */ })
        return
    }

    // Strict user-scoped isolation: tears down all state/listeners cleanly on account change or sign-out
    key(signedInUser.uid) {
        SignedInWorkshopHost(firebaseUser = signedInUser)
    }
}

@Composable
private fun SignedInWorkshopHost(firebaseUser: FirebaseUser) {
    val appContext = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val repository = remember(appContext) { FirestoreWorkshopRepository(appContext) }

    var profileReady by remember { mutableStateOf(false) }
    var activeWorkshopId by remember { mutableStateOf<String?>(null) }
    var myWorkshops by remember { mutableStateOf<List<WorkshopSummary>>(emptyList()) }
    var setupBusy by remember { mutableStateOf(false) }
    var setupError by remember { mutableStateOf<String?>(null) }

    // Ensure /users/{uid} exists on sign-in
    LaunchedEffect(firebaseUser.uid) {
        val result = repository.ensureUserProfile(firebaseUser)
        result.onSuccess { doc ->
            activeWorkshopId = doc.activeWorkshopId
        }.onFailure { err ->
            setupError = err.message ?: "Unable to load your profile from cloud."
        }
        profileReady = true
    }

    // Observe user's connected workshops in real time
    LaunchedEffect(firebaseUser.uid) {
        repository.observeMyWorkshops(firebaseUser.uid)
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, "workshops")
                setupError = err.message ?: "Unable to fetch connected workshops."
            }
            .collect { workshops ->
                myWorkshops = workshops
            }
    }

    if (!profileReady) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CanvasBackground),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = DeepNavy)
                Spacer(Modifier.height(12.dp))
                Text("Connecting to PushpaRaj Cloud...", style = MaterialTheme.typography.bodyMedium, color = SlateSecondary)
            }
        }
        return
    }

    val chosenWorkshopId = activeWorkshopId
    if (chosenWorkshopId == null) {
        WorkshopSetupScreen(
            userEmail = firebaseUser.email,
            userDisplayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                ?: firebaseUser.email?.substringBefore("@")
                ?: "Workshop Staff",
            myWorkshops = myWorkshops,
            isBusy = setupBusy,
            errorMessage = setupError,
            onSelectWorkshop = { workshopId ->
                setupBusy = true
                setupError = null
                scope.launch {
                    repository.setActiveWorkshop(firebaseUser.uid, workshopId)
                    activeWorkshopId = workshopId
                    setupBusy = false
                }
            },
            onCreateWorkshop = { name ->
                setupBusy = true
                setupError = null
                scope.launch {
                    repository.createWorkshop(name)
                        .onSuccess { createdId ->
                            activeWorkshopId = createdId
                        }
                        .onFailure { err ->
                            setupError = err.message ?: "Could not create workshop."
                        }
                    setupBusy = false
                }
            },
            onJoinWorkshop = { code ->
                setupBusy = true
                setupError = null
                scope.launch {
                    repository.joinWorkshop(code)
                        .onSuccess { joinedId ->
                            activeWorkshopId = joinedId
                        }
                        .onFailure { err ->
                            setupError = err.message ?: "Could not join workshop."
                        }
                    setupBusy = false
                }
            },
            onSignOut = {
                scope.launch { signOutGoogle(appContext) }
            }
        )
        return
    }

    val vmKey = "${firebaseUser.uid}_$chosenWorkshopId"
    key(vmKey) {
        val workshopViewModel: WorkshopViewModel = viewModel(
            key = vmKey,
            factory = viewModelFactory {
                initializer {
                    WorkshopViewModel(
                        repository = repository,
                        currentUserId = firebaseUser.uid,
                        workshopId = chosenWorkshopId
                    )
                }
            }
        )

        WorkshopWorkspaceScreen(
            viewModel = workshopViewModel,
            googleEmail = firebaseUser.email,
            onSwitchWorkshop = {
                scope.launch {
                    repository.setActiveWorkshop(firebaseUser.uid, null)
                    activeWorkshopId = null
                }
            },
            onSignOutGoogle = {
                scope.launch { signOutGoogle(appContext) }
            }
        )
    }
}

@Composable
private fun WorkshopWorkspaceScreen(
    viewModel: WorkshopViewModel,
    googleEmail: String?,
    onSwitchWorkshop: () -> Unit,
    onSignOutGoogle: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val syncMeta by viewModel.syncMeta.collectAsStateWithLifecycle()
    val isLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()

    var selectedTabId by remember { mutableStateOf("dashboard") }
    var jobsStatusFilter by remember { mutableStateOf<JobStatus?>(null) }
    var inventoryLowStockOnly by remember { mutableStateOf(false) }
    var inventoryInitialTab by remember { mutableIntStateOf(0) }
    val overlayStack = remember { mutableStateListOf<OverlayRoute>() }

    val snackbarHostState = remember { SnackbarHostState() }
    var lastFeedbackWasError by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { result ->
            when (result) {
                is ActionResult.Success -> {
                    lastFeedbackWasError = false
                    snackbarHostState.showSnackbar(result.message, duration = SnackbarDuration.Short)
                }
                is ActionResult.Blocked -> {
                    lastFeedbackWasError = true
                    snackbarHostState.showSnackbar(result.reason, duration = SnackbarDuration.Long)
                }
            }
        }
    }

    LaunchedEffect(currentUser?.id) {
        selectedTabId = "dashboard"
        jobsStatusFilter = null
        inventoryLowStockOnly = false
        inventoryInitialTab = 0
        overlayStack.clear()
    }

    if (!isLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CanvasBackground),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = DeepNavy)
                Spacer(Modifier.height(12.dp))
                Text("Syncing workshop ${syncMeta.joinCode}...", style = MaterialTheme.typography.bodyMedium, color = SlateSecondary)
            }
        }
        return
    }

    val syncStatus = syncMeta.status
    if (syncStatus is CloudSyncStatus.Error) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CanvasBackground)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.CloudOff, contentDescription = null, tint = SoftRed, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("Unable to sync workshop ${syncMeta.joinCode}", style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                Spacer(Modifier.height(6.dp))
                Text(syncStatus.message, style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onSwitchWorkshop,
                    colors = ButtonDefaults.buttonColors(containerColor = DeepNavy)
                ) {
                    Text("Switch or Rejoin Workshop")
                }
            }
        }
        return
    }

    val activeUser = currentUser
    if (activeUser == null) {
        PinLoginScreen(
            workshopName = "${state.settings.workshopName} • ${syncMeta.joinCode}",
            staffAccounts = state.staff,
            onPinEntered = { pin -> viewModel.loginWithPin(pin) != null },
            onSelectStaff = { staff -> viewModel.switchToStaff(staff.id) }
        )
        return
    }

    val unreadCount = state.notifications.count { it.targetRole == activeUser.role && !it.isRead }
    val pendingPartsCount = state.partRequests.count { it.status == PartRequestStatus.REQUESTED }

    val navItems = remember(activeUser.role, unreadCount, pendingPartsCount) {
        when (activeUser.role) {
            UserRole.ADMIN -> listOf(
                NavTabItem("dashboard", "Dashboard", Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
                NavTabItem("jobs", "Jobs", Icons.Outlined.Assignment, Icons.Filled.Assignment),
                NavTabItem("inventory", "Inventory", Icons.Outlined.Inventory2, Icons.Filled.Inventory2, badgeCount = pendingPartsCount),
                NavTabItem("reports", "Reports", Icons.Outlined.BarChart, Icons.Filled.BarChart),
                NavTabItem("more", "More", Icons.Outlined.Menu, Icons.Filled.Menu, badgeCount = unreadCount)
            )
            UserRole.RECEPTIONIST -> listOf(
                NavTabItem("dashboard", "Dashboard", Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
                NavTabItem("new_job", "New Job", Icons.Outlined.AddBox, Icons.Filled.AddBox),
                NavTabItem("jobs", "Jobs", Icons.Outlined.Assignment, Icons.Filled.Assignment),
                NavTabItem("customers", "Customers", Icons.Outlined.PeopleOutline, Icons.Filled.People),
                NavTabItem("more", "More", Icons.Outlined.Menu, Icons.Filled.Menu, badgeCount = unreadCount)
            )
            UserRole.MECHANIC -> listOf(
                NavTabItem("dashboard", "Dashboard", Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
                NavTabItem("my_jobs", "My Jobs", Icons.Outlined.Build, Icons.Filled.Build),
                NavTabItem("parts", "Parts", Icons.Outlined.Inventory2, Icons.Filled.Inventory2),
                NavTabItem("history", "History", Icons.Outlined.History, Icons.Filled.History),
                NavTabItem("more", "More", Icons.Outlined.Menu, Icons.Filled.Menu, badgeCount = unreadCount)
            )
        }
    }

    fun pushOverlay(route: OverlayRoute) {
        overlayStack.add(route)
    }

    fun popOverlay() {
        if (overlayStack.isNotEmpty()) overlayStack.removeAt(overlayStack.lastIndex)
    }

    var localMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(localMessage) {
        val m = localMessage
        if (m != null) {
            lastFeedbackWasError = false
            snackbarHostState.showSnackbar(m, duration = SnackbarDuration.Short)
            localMessage = null
        }
    }

    val currentOverlay = overlayStack.lastOrNull()

    Scaffold(
        containerColor = CanvasBackground,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = if (lastFeedbackWasError) SoftRed else DeepNavy,
                    contentColor = PureWhite,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        bottomBar = {
            if (currentOverlay == null) {
                IosBottomNavBar(
                    items = navItems,
                    selectedId = selectedTabId,
                    onSelect = { tabId ->
                        selectedTabId = tabId
                        if (tabId != "jobs" && tabId != "my_jobs") jobsStatusFilter = null
                        if (tabId != "inventory") {
                            inventoryLowStockOnly = false
                            inventoryInitialTab = 0
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (currentOverlay == null) innerPadding.calculateBottomPadding() else 0.dp)
        ) {
            if (currentOverlay != null) {
                when (currentOverlay) {
                    is OverlayRoute.JobDetail -> JobDetailScreen(
                        jobId = currentOverlay.jobId,
                        state = state,
                        currentUser = activeUser,
                        viewModel = viewModel,
                        onBack = { popOverlay() },
                        onMessage = { localMessage = it }
                    )
                    OverlayRoute.Notifications -> NotificationsScreen(
                        state = state,
                        currentUser = activeUser,
                        viewModel = viewModel,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) },
                        onBack = { popOverlay() }
                    )
                    OverlayRoute.Invoices -> InvoicesListScreen(
                        state = state,
                        currentUser = activeUser,
                        viewModel = viewModel,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) },
                        onBack = { popOverlay() },
                        onMessage = { localMessage = it }
                    )
                    OverlayRoute.Customers -> {
                        BackHandler { popOverlay() }
                        Column(Modifier.fillMaxSize()) {
                            IosTopBar(title = "Customers & Vehicles", onBack = { popOverlay() })
                            Box(Modifier.weight(1f)) {
                                CustomersScreen(
                                    state = state,
                                    onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) }
                                )
                            }
                        }
                    }
                    OverlayRoute.Settings -> SettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        onBack = { popOverlay() }
                    )
                    OverlayRoute.NewWalkInJob -> {
                        BackHandler { popOverlay() }
                        WalkInNewJobScreen(
                            state = state,
                            viewModel = viewModel,
                            onOpenJob = { jid ->
                                popOverlay()
                                pushOverlay(OverlayRoute.JobDetail(jid))
                            },
                            onMessage = { localMessage = it }
                        )
                    }
                }
            } else {
                when (selectedTabId) {
                    "dashboard" -> RoleDashboardScreen(
                        state = state,
                        currentUser = activeUser,
                        viewModel = viewModel,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) },
                        onOpenJobsFiltered = { status ->
                            jobsStatusFilter = status
                            selectedTabId = if (activeUser.role == UserRole.MECHANIC) "my_jobs" else "jobs"
                        },
                        onOpenNewJob = {
                            if (activeUser.role == UserRole.RECEPTIONIST) selectedTabId = "new_job"
                            else pushOverlay(OverlayRoute.NewWalkInJob)
                        },
                        onOpenInventoryLowStock = {
                            inventoryLowStockOnly = true
                            inventoryInitialTab = 0
                            selectedTabId = "inventory"
                        },
                        onOpenPartRequests = {
                            inventoryLowStockOnly = false
                            inventoryInitialTab = 1
                            selectedTabId = "inventory"
                        },
                        onOpenNotifications = { pushOverlay(OverlayRoute.Notifications) },
                        onOpenInvoices = { pushOverlay(OverlayRoute.Invoices) },
                        onSwitchStaffClick = { staffId -> viewModel.switchToStaff(staffId) }
                    )

                    "new_job" -> WalkInNewJobScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) },
                        onMessage = { localMessage = it }
                    )

                    "jobs", "my_jobs" -> JobsListScreen(
                        state = state,
                        currentUser = activeUser,
                        viewModel = viewModel,
                        initialStatusFilter = jobsStatusFilter,
                        historyOnly = false,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) },
                        onCreateNewJob = if (activeUser.role == UserRole.RECEPTIONIST) {
                            { selectedTabId = "new_job" }
                        } else if (activeUser.role == UserRole.ADMIN) {
                            { pushOverlay(OverlayRoute.NewWalkInJob) }
                        } else null
                    )

                    "history" -> JobsListScreen(
                        state = state,
                        currentUser = activeUser,
                        viewModel = viewModel,
                        initialStatusFilter = null,
                        historyOnly = true,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) }
                    )

                    "inventory", "parts" -> InventoryScreen(
                        state = state,
                        currentUser = activeUser,
                        viewModel = viewModel,
                        initialLowStockOnly = inventoryLowStockOnly,
                        initialTabIndex = inventoryInitialTab
                    )

                    "customers" -> CustomersScreen(
                        state = state,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) }
                    )

                    "reports" -> ReportsScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenJob = { jid -> pushOverlay(OverlayRoute.JobDetail(jid)) }
                    )

                    "more" -> MoreMenuScreen(
                        state = state,
                        currentUser = activeUser,
                        syncMeta = syncMeta,
                        googleEmail = googleEmail,
                        onOpenNotifications = { pushOverlay(OverlayRoute.Notifications) },
                        onOpenInvoices = { pushOverlay(OverlayRoute.Invoices) },
                        onOpenCustomers = {
                            if (activeUser.role == UserRole.RECEPTIONIST) selectedTabId = "customers"
                            else pushOverlay(OverlayRoute.Customers)
                        },
                        onOpenSettings = { pushOverlay(OverlayRoute.Settings) },
                        onSwitchStaff = { staffId -> viewModel.switchToStaff(staffId) },
                        onSwitchWorkshop = onSwitchWorkshop,
                        onResetDemo = { viewModel.resetDemoData() },
                        onLogout = { viewModel.logout() },
                        onSignOutGoogle = onSignOutGoogle,
                        onMessage = { localMessage = it }
                    )
                }
            }
        }
    }
}
