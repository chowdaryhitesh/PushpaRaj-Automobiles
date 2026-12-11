package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.JobStatus
import com.example.data.UserRole
import com.example.ui.components.IosBottomNavBar
import com.example.ui.components.IosTopBar
import com.example.ui.components.NavTabItem
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.ActionResult
import com.example.viewmodel.WorkshopViewModel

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
fun AutoCareAppRoot(
    viewModel: WorkshopViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()

    var showSplash by remember { mutableStateOf(true) }
    var selectedTabId by remember { mutableStateOf("dashboard") }
    var jobsStatusFilter by remember { mutableStateOf<JobStatus?>(null) }
    var inventoryLowStockOnly by remember { mutableStateOf(false) }
    var inventoryInitialTab by remember { mutableIntStateOf(0) }
    val overlayStack = remember { mutableStateListOf<OverlayRoute>() }

    val snackbarHostState = remember { SnackbarHostState() }
    var lastFeedbackWasError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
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

    // Reset tab & overlay stack cleanly whenever user role changes
    LaunchedEffect(currentUser?.role) {
        selectedTabId = "dashboard"
        jobsStatusFilter = null
        inventoryLowStockOnly = false
        inventoryInitialTab = 0
        overlayStack.clear()
    }

    if (showSplash) {
        SplashScreen(
            workshopName = state.settings.workshopName,
            onFinished = { showSplash = false }
        )
        return
    }

    val activeUser = currentUser
    if (activeUser == null) {
        PinLoginScreen(
            workshopName = state.settings.workshopName,
            onPinEntered = { pin -> viewModel.loginWithPin(pin) != null },
            onQuickSwitchRole = { role -> viewModel.switchToRole(role) }
        )
        return
    }

    val unreadCount = state.notifications.count { it.targetRole == activeUser.role && !it.isRead }
    val pendingPartsCount = state.partRequests.count { it.status == com.example.data.PartRequestStatus.REQUESTED }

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
                        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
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
                        onSwitchRoleClick = { role -> viewModel.switchToRole(role) }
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
                        onOpenNotifications = { pushOverlay(OverlayRoute.Notifications) },
                        onOpenInvoices = { pushOverlay(OverlayRoute.Invoices) },
                        onOpenCustomers = {
                            if (activeUser.role == UserRole.RECEPTIONIST) selectedTabId = "customers"
                            else pushOverlay(OverlayRoute.Customers)
                        },
                        onOpenSettings = { pushOverlay(OverlayRoute.Settings) },
                        onSwitchRole = { role -> viewModel.switchToRole(role) },
                        onResetDemo = { viewModel.resetDemoData() },
                        onLogout = { viewModel.logout() }
                    )
                }
            }
        }
    }
}
