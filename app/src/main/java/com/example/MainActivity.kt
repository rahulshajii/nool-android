package com.example

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.localization.AppLanguage
import com.example.core.localization.ProvideAppLanguage
import com.example.core.localization.appString
import com.example.core.notifications.ReminderScheduler
import com.example.data.preferences.UserPreferences
import com.example.ui.NoolViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.calendar.CalendarScreen
import com.example.ui.customers.CustomerDetailScreen
import com.example.ui.customers.CustomersScreen
import com.example.ui.home.HomeScreen
import com.example.ui.measurements.GarmentTemplatesScreen
import com.example.ui.measurements.MeasurementBookScreen
import com.example.ui.onboarding.AppLockGateScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.orders.NewOrderScreen
import com.example.ui.orders.OrderDetailScreen
import com.example.ui.orders.OrdersScreen
import com.example.ui.payments.ExpensesScreen
import com.example.ui.payments.PaymentsLedgerScreen
import com.example.ui.reports.ReportsScreen
import com.example.ui.settings.BackupRestoreScreen
import com.example.ui.settings.HelpScreen
import com.example.ui.settings.MoreScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.NoolTheme
import kotlinx.coroutines.launch

object NoolRoutes {
    const val HOME = "home"
    const val ORDERS = "orders"
    const val CUSTOMERS = "customers"
    const val CALENDAR = "calendar"
    const val MORE = "more"

    const val CUSTOMER_DETAIL = "customer_detail/{customerId}"
    const val MEASUREMENTS = "measurements?wearerId={wearerId}"
    const val TEMPLATES = "templates"
    const val NEW_ORDER = "new_order?customerId={customerId}"
    const val ORDER_DETAIL = "order_detail/{orderId}"
    const val PAYMENTS = "payments"
    const val EXPENSES = "expenses"
    const val REPORTS = "reports"
    const val BACKUP = "backup"
    const val SETTINGS = "settings"
    const val HELP = "help"

    fun customerDetail(customerId: String) = "customer_detail/$customerId"
    fun measurements(wearerId: String? = null) =
        if (wearerId != null) "measurements?wearerId=$wearerId" else "measurements"
    fun newOrder(customerId: String? = null) =
        if (customerId != null) "new_order?customerId=$customerId" else "new_order"
    fun orderDetail(orderId: String) = "order_detail/$orderId"
}

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val topLevelTabs = listOf(
    TopLevelTab(NoolRoutes.HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TopLevelTab(NoolRoutes.ORDERS, R.string.nav_orders, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_orders"),
    TopLevelTab(NoolRoutes.CUSTOMERS, R.string.nav_customers, Icons.Filled.People, Icons.Outlined.People, "nav_customers"),
    TopLevelTab(NoolRoutes.CALENDAR, R.string.nav_calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, "nav_calendar"),
    TopLevelTab(NoolRoutes.MORE, R.string.nav_more, Icons.Filled.MoreHoriz, Icons.Outlined.MoreHoriz, "nav_more")
)

class MainActivity : ComponentActivity() {
    private val deepLinkOrderId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkOrderId.value = intent?.getStringExtra(ReminderScheduler.EXTRA_OPEN_ORDER_ID)

        setContent {
            val app = application as NoolApplication
            NoolAuthGateRoot(
                app = app,
                initialOrderDeepLink = deepLinkOrderId.value,
                onDeepLinkConsumed = { deepLinkOrderId.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(ReminderScheduler.EXTRA_OPEN_ORDER_ID)?.let {
            deepLinkOrderId.value = it
        }
    }
}

@Composable
private fun NoolAuthGateRoot(
    app: NoolApplication,
    initialOrderDeepLink: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val currentUser by app.authRepository.observeAuthState()
        .collectAsStateWithLifecycle(initialValue = app.authRepository.currentUser)
    val prefs by app.preferencesRepository.preferencesFlow
        .collectAsStateWithLifecycle(initialValue = UserPreferences())
    val isOnline by app.networkMonitor.isOnlineFlow
        .collectAsStateWithLifecycle(initialValue = app.networkMonitor.isOnline())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    ProvideAppLanguage(language = prefs.language) {
        NoolTheme(
            themeMode = prefs.themeMode,
            isMalayalam = prefs.language == AppLanguage.MALAYALAM
        ) {
            if (currentUser == null) {
                AuthScreen(
                    authRepository = app.authRepository,
                    isOnline = isOnline,
                    currentLanguage = prefs.language,
                    onLanguageSelected = { lang ->
                        scope.launch { app.preferencesRepository.setLanguage(lang) }
                    }
                )
            } else {
                val user = currentUser!!
                // Keying strictly by UID guarantees clean disposal of all previous Firestore listeners on account change
                key(user.uid) {
                    val viewModel: NoolViewModel = viewModel(
                        key = user.uid,
                        factory = NoolViewModel.factory(app, user)
                    )
                    NoolAuthenticatedRoot(
                        viewModel = viewModel,
                        initialOrderDeepLink = initialOrderDeepLink,
                        onDeepLinkConsumed = onDeepLinkConsumed,
                        onSignOut = {
                            scope.launch {
                                app.authRepository.signOutSafely(context) {
                                    app.reminderScheduler.cancelAllDeviceReminders()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun NoolAuthenticatedRoot(
    viewModel: NoolViewModel,
    initialOrderDeepLink: String?,
    onDeepLinkConsumed: () -> Unit,
    onSignOut: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var unlockedThisSession by rememberSaveable(viewModel.ownerUid) { mutableStateOf(false) }

    val unlockLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            unlockedThisSession = true
        }
    }

    val lockTitle = appString(R.string.app_lock_screen_title)
    val lockSubtitle = appString(R.string.app_tagline)

    when {
        prefs.appLockEnabled && !unlockedThisSession -> {
            AppLockGateScreen(
                onRequestUnlock = {
                    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    @Suppress("DEPRECATION")
                    val intent = km.createConfirmDeviceCredentialIntent(lockTitle, lockSubtitle)
                    if (intent != null) {
                        unlockLauncher.launch(intent)
                    } else {
                        unlockedThisSession = true
                    }
                }
            )
        }

        !prefs.onboardingCompleted -> {
            OnboardingScreen(
                currentLanguage = prefs.language,
                onLanguageSelected = { viewModel.setLanguage(it) },
                onComplete = { lang, name, workingDays ->
                    viewModel.completeOnboarding(lang, name, workingDays)
                }
            )
        }

        else -> {
            NoolMainShell(
                viewModel = viewModel,
                initialOrderDeepLink = initialOrderDeepLink,
                onDeepLinkConsumed = onDeepLinkConsumed,
                onSignOut = onSignOut
            )
        }
    }
}

@Composable
private fun NoolMainShell(
    viewModel: NoolViewModel,
    initialOrderDeepLink: String?,
    onDeepLinkConsumed: () -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showNavigationChrome = currentRoute in topLevelTabs.map { it.route }

    LaunchedEffect(initialOrderDeepLink) {
        if (!initialOrderDeepLink.isNullOrBlank()) {
            navController.navigate(NoolRoutes.orderDetail(initialOrderDeepLink))
            onDeepLinkConsumed()
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail && showNavigationChrome) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    topLevelTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = appString(tab.labelRes)
                                )
                            },
                            label = { Text(appString(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useNavRail && showNavigationChrome) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topLevelTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = appString(tab.labelRes)
                                        )
                                    },
                                    label = { Text(appString(tab.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = NoolRoutes.HOME,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable(NoolRoutes.HOME) {
                        HomeScreen(
                            viewModel = viewModel,
                            onNewOrder = { navController.navigate(NoolRoutes.newOrder()) },
                            onOpenOrdersWithFilter = { filter ->
                                viewModel.requestOrdersFilter(filter)
                                navigateTopLevel(NoolRoutes.ORDERS)
                            },
                            onOpenCustomers = { navigateTopLevel(NoolRoutes.CUSTOMERS) },
                            onOpenMeasurements = { navController.navigate(NoolRoutes.measurements()) },
                            onOpenOrderDetail = { id -> navController.navigate(NoolRoutes.orderDetail(id)) },
                            onOpenPayments = { navController.navigate(NoolRoutes.PAYMENTS) },
                            onOpenSyncBackup = { navController.navigate(NoolRoutes.BACKUP) },
                            onVoiceOrderParsed = { parsed ->
                                viewModel.setPendingVoiceOrder(parsed)
                                navController.navigate(NoolRoutes.newOrder())
                            }
                        )
                    }

                    composable(NoolRoutes.ORDERS) {
                        OrdersScreen(
                            viewModel = viewModel,
                            onOrderClick = { id -> navController.navigate(NoolRoutes.orderDetail(id)) },
                            onNewOrder = { navController.navigate(NoolRoutes.newOrder()) }
                        )
                    }

                    composable(NoolRoutes.CUSTOMERS) {
                        CustomersScreen(
                            viewModel = viewModel,
                            onCustomerClick = { id -> navController.navigate(NoolRoutes.customerDetail(id)) }
                        )
                    }

                    composable(NoolRoutes.CALENDAR) {
                        CalendarScreen(
                            viewModel = viewModel,
                            onOpenOrder = { id -> navController.navigate(NoolRoutes.orderDetail(id)) }
                        )
                    }

                    composable(NoolRoutes.MORE) {
                        MoreScreen(
                            onOpenMeasurements = { navController.navigate(NoolRoutes.measurements()) },
                            onOpenTemplates = { navController.navigate(NoolRoutes.TEMPLATES) },
                            onOpenPayments = { navController.navigate(NoolRoutes.PAYMENTS) },
                            onOpenExpenses = { navController.navigate(NoolRoutes.EXPENSES) },
                            onOpenReports = { navController.navigate(NoolRoutes.REPORTS) },
                            onOpenBackup = { navController.navigate(NoolRoutes.BACKUP) },
                            onOpenSettings = { navController.navigate(NoolRoutes.SETTINGS) },
                            onOpenHelp = { navController.navigate(NoolRoutes.HELP) }
                        )
                    }

                    composable(
                        route = NoolRoutes.CUSTOMER_DETAIL,
                        arguments = listOf(navArgument("customerId") { type = NavType.StringType })
                    ) { backStack ->
                        val customerId = backStack.arguments?.getString("customerId") ?: return@composable
                        CustomerDetailScreen(
                            customerId = customerId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenMeasurementsForWearer = { wId ->
                                navController.navigate(NoolRoutes.measurements(wId))
                            },
                            onOpenOrder = { oId -> navController.navigate(NoolRoutes.orderDetail(oId)) },
                            onNewOrderForCustomer = { cId -> navController.navigate(NoolRoutes.newOrder(cId)) }
                        )
                    }

                    composable(
                        route = NoolRoutes.MEASUREMENTS,
                        arguments = listOf(
                            navArgument("wearerId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStack ->
                        MeasurementBookScreen(
                            initialWearerId = backStack.arguments?.getString("wearerId"),
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenTemplates = { navController.navigate(NoolRoutes.TEMPLATES) }
                        )
                    }

                    composable(NoolRoutes.TEMPLATES) {
                        GarmentTemplatesScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = NoolRoutes.NEW_ORDER,
                        arguments = listOf(
                            navArgument("customerId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStack ->
                        NewOrderScreen(
                            preselectedCustomerId = backStack.arguments?.getString("customerId"),
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOrderCreated = { createdId ->
                                navController.popBackStack()
                                navController.navigate(NoolRoutes.orderDetail(createdId))
                            }
                        )
                    }

                    composable(
                        route = NoolRoutes.ORDER_DETAIL,
                        arguments = listOf(navArgument("orderId") { type = NavType.StringType })
                    ) { backStack ->
                        val orderId = backStack.arguments?.getString("orderId") ?: return@composable
                        OrderDetailScreen(
                            orderId = orderId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenCustomer = { cId -> navController.navigate(NoolRoutes.customerDetail(cId)) }
                        )
                    }

                    composable(NoolRoutes.PAYMENTS) {
                        PaymentsLedgerScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenOrder = { id -> navController.navigate(NoolRoutes.orderDetail(id)) }
                        )
                    }

                    composable(NoolRoutes.EXPENSES) {
                        ExpensesScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NoolRoutes.REPORTS) {
                        ReportsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NoolRoutes.BACKUP) {
                        BackupRestoreScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NoolRoutes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onSignOut = onSignOut
                        )
                    }

                    composable(NoolRoutes.HELP) {
                        HelpScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}
