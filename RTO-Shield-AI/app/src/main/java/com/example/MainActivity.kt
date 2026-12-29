package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.configureAppCheck
import com.example.data.AiAnalyticsRepository
import com.example.data.MerchantRepository
import com.example.domain.engine.ReportExporter
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOut
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GovernanceScreen
import com.example.ui.screens.IntegrationsBillingScreen
import com.example.ui.screens.OrderDetailScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.theme.RtoShieldTheme
import com.example.ui.viewmodel.RtoShieldViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_OVERVIEW = "overview"
private const val ROUTE_ORDERS = "orders"
private const val ROUTE_ANALYTICS = "analytics"
private const val ROUTE_HUB = "hub"
private const val ROUTE_SECURITY = "security"
private const val ROUTE_ORDER_DETAIL = "order_detail/{orderId}"

private data class TopTab(
    val route: String,
    val title: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check before setContent or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge and compose root auth-gated UI
        enableEdgeToEdge()
        setContent {
            RtoShieldTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedMerchantShell(
                currentUserId = user.uid,
                currentUserEmail = user.email.orEmpty(),
                currentUserName = user.displayName
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatedMerchantShell(
    currentUserId: String,
    currentUserEmail: String,
    currentUserName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: RtoShieldViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                RtoShieldViewModel(
                    repository = MerchantRepository(db),
                    aiRepository = AiAnalyticsRepository(),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                    currentUserName = currentUserName
                )
            }
        }
    )

    val profileState by viewModel.merchantProfileState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val filteredOrders by viewModel.filteredOrders.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val invoicesState by viewModel.invoicesState.collectAsStateWithLifecycle()
    val ticketsState by viewModel.ticketsState.collectAsStateWithLifecycle()
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val aiSummaryState by viewModel.aiSummaryState.collectAsStateWithLifecycle()
    val deepAuditLoading by viewModel.deepAuditLoading.collectAsStateWithLifecycle()
    val lastDeepAudit by viewModel.lastDeepAudit.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val orders = (ordersState as? UiState.Success)?.data ?: emptyList()
    val auditLogs = (auditLogsState as? UiState.Success)?.data ?: emptyList()
    val invoices = (invoicesState as? UiState.Success)?.data ?: emptyList()
    val tickets = (ticketsState as? UiState.Success)?.data ?: emptyList()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                viewModel.importCsvOrders(content)
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            ReportExporter.writeCsvToUri(context, uri, orders)
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            ReportExporter.writePdfToUri(context, uri, profile, metrics, orders)
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_OVERVIEW
    val isDetailRoute = currentRoute.startsWith("order_detail/")

    val tabs = remember {
        listOf(
            TopTab(ROUTE_OVERVIEW, "Overview", Icons.Filled.Dashboard),
            TopTab(ROUTE_ORDERS, "Orders", Icons.Filled.Inventory2),
            TopTab(ROUTE_ANALYTICS, "Analytics", Icons.Filled.Analytics),
            TopTab(ROUTE_HUB, "Hub", Icons.Filled.Hub),
            TopTab(ROUTE_SECURITY, "Security", Icons.Filled.Security)
        )
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isDetailRoute) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail && !isDetailRoute) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.title) },
                                label = { Text(tab.title, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                                    selectedTextColor = MaterialTheme.colorScheme.secondary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail && !isDetailRoute) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.title) },
                                label = { Text(tab.title) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (ordersState is UiState.Loading && orders.isEmpty()) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else if (ordersState is UiState.Error) {
                        Text(
                            text = (ordersState as UiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp)
                        )
                    } else {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_OVERVIEW
                        ) {
                            composable(ROUTE_OVERVIEW) {
                                DashboardScreen(
                                    profile = profile,
                                    orders = orders,
                                    metrics = metrics,
                                    aiState = aiSummaryState,
                                    isBusy = isBusy,
                                    onGenerateAiBrief = { viewModel.generateAiExecutiveBrief() },
                                    onLoadSyntheticOrders = { viewModel.loadSyntheticPilotOrders() },
                                    onImportCsvClick = {
                                        csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
                                    },
                                    onOrderClick = { orderId ->
                                        viewModel.clearLastDeepAudit()
                                        navController.navigate("order_detail/$orderId")
                                    },
                                    onViewAllOrders = { navigateTab(ROUTE_ORDERS) }
                                )
                            }

                            composable(ROUTE_ORDERS) {
                                OrdersScreen(
                                    orders = filteredOrders,
                                    searchQuery = searchQuery,
                                    selectedFilter = selectedFilter,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onFilterChange = viewModel::setSelectedFilter,
                                    onImportCsvClick = {
                                        csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
                                    },
                                    onCreateOrder = viewModel::createManualOrder,
                                    onOrderClick = { orderId ->
                                        viewModel.clearLastDeepAudit()
                                        navController.navigate("order_detail/$orderId")
                                    }
                                )
                            }

                            composable(ROUTE_ORDER_DETAIL) { entry ->
                                val orderId = entry.arguments?.getString("orderId").orEmpty()
                                val order = orders.firstOrNull { it.id == orderId }
                                OrderDetailScreen(
                                    order = order,
                                    incentivePct = profile?.codConversionIncentivePct ?: 5L,
                                    deepAuditLoading = deepAuditLoading,
                                    lastDeepAudit = lastDeepAudit,
                                    onBack = { navController.popBackStack() },
                                    onRunDeepAudit = viewModel::runDeepOrderAudit,
                                    onSendVerification = viewModel::sendCustomerVerification,
                                    onMarkVerification = viewModel::markVerificationStatus,
                                    onCorrectAddress = viewModel::correctOrderAddress,
                                    onConvertCodToPrepaid = viewModel::convertCodToPrepaid,
                                    onUpdateStatus = viewModel::updateOrderStatus,
                                    onDeleteOrder = viewModel::deleteOrder
                                )
                            }

                            composable(ROUTE_ANALYTICS) {
                                AnalyticsScreen(
                                    orders = orders,
                                    metrics = metrics,
                                    onExportCsvReport = {
                                        csvExportLauncher.launch("rto_shield_report.csv")
                                    },
                                    onExportPdfReport = {
                                        pdfExportLauncher.launch("rto_shield_executive_report.pdf")
                                    }
                                )
                            }

                            composable(ROUTE_HUB) {
                                IntegrationsBillingScreen(
                                    profile = profile,
                                    invoices = invoices,
                                    isBusy = isBusy,
                                    onSyncShopifySandbox = { viewModel.syncShopifySandbox() },
                                    onSyncWooSandbox = { viewModel.syncWooSandbox() },
                                    onSelectPlan = { tier, cycle, cancel ->
                                        viewModel.changeSubscriptionPlan(tier, cycle, cancel)
                                    }
                                )
                            }

                            composable(ROUTE_SECURITY) {
                                GovernanceScreen(
                                    profile = profile,
                                    auditLogs = auditLogs,
                                    tickets = tickets,
                                    isBusy = isBusy,
                                    onSaveSettings = viewModel::updateSettings,
                                    onCreateTicket = viewModel::submitSupportTicket,
                                    onResolveTicket = viewModel::resolveTicket,
                                    onWipeOrders = viewModel::wipeAllOrders,
                                    onSignOut = {
                                        signOut(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
