package com.smartexpense.pro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.smartexpense.pro.R
import com.smartexpense.pro.domain.Permission
import com.smartexpense.pro.domain.RolePermissions
import com.smartexpense.pro.ui.components.EmptyState
import com.smartexpense.pro.ui.navigation.Routes
import com.smartexpense.pro.ui.screens.admin.ApprovalsScreen
import com.smartexpense.pro.ui.screens.admin.AuditLogScreen
import com.smartexpense.pro.ui.screens.admin.UsersScreen
import com.smartexpense.pro.ui.screens.auth.LoginScreen
import com.smartexpense.pro.ui.screens.auth.SetupScreen
import com.smartexpense.pro.ui.screens.auth.SplashScreen
import com.smartexpense.pro.ui.screens.dashboard.CustomizeWidgetsScreen
import com.smartexpense.pro.ui.screens.dashboard.DashboardScreen
import com.smartexpense.pro.ui.screens.masters.BudgetsScreen
import com.smartexpense.pro.ui.screens.masters.CategoriesScreen
import com.smartexpense.pro.ui.screens.masters.PartiesScreen
import com.smartexpense.pro.ui.screens.masters.PaymentMethodsScreen
import com.smartexpense.pro.ui.screens.recurring.RecurringEditScreen
import com.smartexpense.pro.ui.screens.recurring.RecurringListScreen
import com.smartexpense.pro.ui.screens.reports.ReportsScreen
import com.smartexpense.pro.ui.screens.settings.MoreScreen
import com.smartexpense.pro.ui.screens.settings.SettingsScreen
import com.smartexpense.pro.ui.screens.transactions.OutstandingScreen
import com.smartexpense.pro.ui.screens.transactions.TransactionDetailScreen
import com.smartexpense.pro.ui.screens.transactions.TransactionEditScreen
import com.smartexpense.pro.ui.screens.transactions.TransactionListScreen
import com.smartexpense.pro.ui.screens.transactions.TrashScreen

private data class Tab(val route: String, val label: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab(Routes.DASHBOARD, R.string.tab_dashboard, Icons.Rounded.Home),
    Tab(Routes.TRANSACTIONS, R.string.tab_transactions, Icons.Rounded.ReceiptLong),
    Tab(Routes.REPORTS, R.string.tab_reports, Icons.Rounded.BarChart),
    Tab(Routes.MORE, R.string.tab_more, Icons.Rounded.GridView),
)

@Composable
fun AppRoot(appVm: AppViewModel) {
    if (appVm.securityReport.tampered) { TamperedScreen(); return }
    val rootWarned by appVm.rootWarningShown.collectAsStateWithLifecycle()
    if (appVm.securityReport.rooted && !rootWarned) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = appVm::dismissRootWarning,
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            title = { Text(stringResource(R.string.sec_root_warning_title)) },
            text = { Text(stringResource(R.string.sec_root_warning_msg)) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = appVm::dismissRootWarning) { Text(stringResource(R.string.i_understand)) } },
        )
    }
    val nav = rememberNavController()
    val window = currentWindowInfo()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val user by appVm.user.collectAsStateWithLifecycle()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(Unit) {
        appVm.messengerRef.messages.collect { m ->
            // Small vibration so the user feels that something saved (or failed)
            val fx = if (android.os.Build.VERSION.SDK_INT >= 30) {
                if (m.isError) android.view.HapticFeedbackConstants.REJECT else android.view.HapticFeedbackConstants.CONFIRM
            } else android.view.HapticFeedbackConstants.KEYBOARD_TAP
            view.performHapticFeedback(fx)
            snackbar.currentSnackbarData?.dismiss() // newest message shows at once
            snackbar.showSnackbar(FeedbackVisuals(m.text.resolve(context), m.isError))
        }
    }
    // Session guard: when the user signs out or auto-lock fires, go back to the PIN screen.
    LaunchedEffect(user, route) {
        if (user == null && route != null && route !in Routes.PUBLIC) {
            nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
        }
    }

    val onTab: (String) -> Unit = { r ->
        nav.navigate(r) {
            popUpTo(Routes.DASHBOARD) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val showTabs = route in Routes.TABS
    // Phones: bottom bar. Phone landscape, foldables and tablets: side rail (more room for content).
    val useRail = showTabs && !window.isCompact
    androidx.compose.runtime.CompositionLocalProvider(LocalWindowInfo provides window) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) { data -> FeedbackSnackbar(data) } },
        bottomBar = {
            if (showTabs && !useRail) Column {
                androidx.compose.material3.HorizontalDivider(color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { onTab(t.route) },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label), maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.labelMedium) },
                            colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
        // Sign-in screens paint their navy header under the status bar themselves
        val topPad = if (route == null || route in Routes.PUBLIC) 0.dp else padding.calculateTopPadding()
        val startPad = if (useRail) 0.dp else padding.calculateStartPadding(dir)
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding(), end = padding.calculateEndPadding(dir))) {
            if (useRail) {
                androidx.compose.material3.NavigationRail(
                    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLowest,
                    // Rail runs edge to edge: it handles the status bar / side cut-out itself
                    windowInsets = androidx.compose.foundation.layout.WindowInsets.systemBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
                        .only(androidx.compose.foundation.layout.WindowInsetsSides.Top + androidx.compose.foundation.layout.WindowInsetsSides.Start),
                    header = {
                        androidx.compose.material3.Surface(
                            color = com.smartexpense.pro.ui.theme.AppTheme.finance.heroContainer,
                            shape = androidx.compose.material3.MaterialTheme.shapes.medium,
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp).size(44.dp),
                        ) {
                            Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(24.dp))
                            }
                        }
                    },
                ) {
                    // Centre the items vertically on tall screens, like a tablet app
                    if (!window.isShort) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    tabs.forEach { t ->
                        androidx.compose.material3.NavigationRailItem(
                            selected = route == t.route,
                            onClick = { onTab(t.route) },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label), maxLines = 1, overflow = TextOverflow.Ellipsis, style = androidx.compose.material3.MaterialTheme.typography.labelMedium) },
                            colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                    if (!window.isShort) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                }
                androidx.compose.material3.VerticalDivider(color = androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant)
            }
            // Content: centred with a comfortable maximum width on tablets (no stretched rows/forms)
            Box(
                Modifier.weight(1f).fillMaxHeight().background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                    .padding(top = topPad, start = startPad)
                    // Tell inner screens these insets are already handled (no double gaps)
                    .consumeWindowInsets(androidx.compose.foundation.layout.PaddingValues(top = topPad, start = startPad, bottom = padding.calculateBottomPadding(), end = padding.calculateEndPadding(dir))),
                contentAlignment = androidx.compose.ui.Alignment.TopCenter,
            ) {
                Box(Modifier.fillMaxHeight().widthIn(max = maxContentWidth(route))) {
                    AppNavHost(nav, appVm)
                }
            }
        }
    }
    }
}

/** Shown instead of the whole app when the integrity or anti-debugging check fails. */
@Composable
private fun TamperedScreen() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = androidx.compose.material3.MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 16.dp))
        Text(stringResource(R.string.sec_tampered_title), style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.sec_tampered_msg), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** Renders [content] only when the signed-in role holds [permission]; UI gate on top of service-layer checks. */
@Composable
fun RequirePermission(appVm: AppViewModel, permission: Permission, content: @Composable () -> Unit) {
    val user by appVm.user.collectAsStateWithLifecycle()
    val u = user
    if (u != null && RolePermissions.has(u.role, permission)) content()
    else Column(Modifier.fillMaxSize()) { EmptyState(R.string.access_denied, icon = Icons.Rounded.Lock) }
}

@Composable
private fun AppNavHost(nav: NavHostController, appVm: AppViewModel) {
    val go: (String) -> Unit = { nav.navigate(it) }
    val back: () -> Unit = { nav.popBackStack() }
    val toMain: () -> Unit = { nav.navigate(Routes.DASHBOARD) { popUpTo(0) { inclusive = true } } }

    // Gentle movement between screens: tabs cross-fade, detail screens slide in slightly
    val tabRoutes = Routes.TABS
    NavHost(
        navController = nav, startDestination = Routes.SPLASH,
        enterTransition = {
            if (targetState.destination.route in tabRoutes) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180))
            else androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(260)) { it / 10 }
        },
        exitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)) },
        popEnterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) },
        popExitTransition = {
            if (initialState.destination.route in tabRoutes) androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))
            else androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)) + androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(240)) { it / 10 }
        },
    ) {
        composable(Routes.SPLASH) {
            SplashScreen(
                onSetup = { nav.navigate(Routes.SETUP) { popUpTo(0) { inclusive = true } } },
                onLogin = { nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
            )
        }
        composable(Routes.SETUP) { SetupScreen(onDone = toMain, onRestored = { nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }) }
        composable(Routes.LOGIN) { LoginScreen(onLoggedIn = toMain) }

        composable(Routes.DASHBOARD) { DashboardScreen(navigate = go) }
        composable(Routes.TRANSACTIONS) { TransactionListScreen(navigate = go) }
        composable(Routes.REPORTS) { RequirePermission(appVm, Permission.VIEW_REPORTS) { ReportsScreen() } }
        composable(Routes.MORE) { MoreScreen(navigate = go, onLogout = { appVm.logout() }) }

        composable(
            Routes.TX_EDIT,
            arguments = listOf(
                navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                navArgument("type") { type = NavType.StringType; defaultValue = "EXPENSE" },
            ),
        ) { RequirePermission(appVm, Permission.CREATE_TRANSACTION) { TransactionEditScreen(onBack = back) } }
        composable(Routes.TX_DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            TransactionDetailScreen(onBack = back, navigate = go)
        }
        composable(Routes.OUTSTANDING) { OutstandingScreen(onBack = back, navigate = go) }
        composable(Routes.TRASH) { TrashScreen(onBack = back) }
        composable(Routes.CUSTOMIZE) { CustomizeWidgetsScreen(onBack = back) }

        composable(Routes.CATEGORIES) { RequirePermission(appVm, Permission.MANAGE_MASTERS) { CategoriesScreen(onBack = back) } }
        composable(Routes.METHODS) { RequirePermission(appVm, Permission.MANAGE_MASTERS) { PaymentMethodsScreen(onBack = back) } }
        composable(Routes.PARTIES) { RequirePermission(appVm, Permission.MANAGE_MASTERS) { PartiesScreen(onBack = back) } }
        composable(Routes.BUDGETS) { RequirePermission(appVm, Permission.MANAGE_BUDGETS) { BudgetsScreen(onBack = back) } }
        composable(Routes.RECURRING) { RequirePermission(appVm, Permission.MANAGE_RECURRING) { RecurringListScreen(onBack = back, navigate = go) } }
        composable(Routes.RECURRING_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) {
            RequirePermission(appVm, Permission.MANAGE_RECURRING) { RecurringEditScreen(onBack = back) }
        }
        composable(Routes.APPROVALS) { ApprovalsScreen(onBack = back, navigate = go) }
        composable(Routes.USERS) { RequirePermission(appVm, Permission.MANAGE_USERS) { UsersScreen(onBack = back) } }
        composable(Routes.AUDIT) { RequirePermission(appVm, Permission.VIEW_AUDIT_LOG) { AuditLogScreen(onBack = back) } }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = back) }
    }
}

/** Snackbar message that knows whether it is a success or an error. */
private class FeedbackVisuals(override val message: String, val isError: Boolean) : androidx.compose.material3.SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction: Boolean = false
    override val duration: SnackbarDuration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short
}

/** Clear feedback: green tick for success, red warning for problems. */
@Composable
private fun FeedbackSnackbar(data: androidx.compose.material3.SnackbarData) {
    val isError = (data.visuals as? FeedbackVisuals)?.isError == true
    val cs = androidx.compose.material3.MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        color = if (isError) cs.errorContainer else cs.inverseSurface,
        contentColor = if (isError) cs.onErrorContainer else cs.inverseOnSurface,
        shape = androidx.compose.material3.MaterialTheme.shapes.medium,
        shadowElevation = 6.dp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
    ) {
        androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Icon(
                if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle, contentDescription = null,
                // inverseSurface is dark in light mode and light in dark mode: pick a green that reads on it
                tint = if (isError) cs.error else if (cs.surface.luminance() < 0.5f) androidx.compose.ui.graphics.Color(0xFF15803D) else androidx.compose.ui.graphics.Color(0xFF4ADE80),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
            Text(data.visuals.message, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        }
    }
}

/** How wide each screen may grow on tablets/foldables. Sign-in screens lay themselves out. */
private fun maxContentWidth(route: String?): androidx.compose.ui.unit.Dp = when (route) {
    null, Routes.SPLASH, Routes.SETUP, Routes.LOGIN -> androidx.compose.ui.unit.Dp.Infinity
    Routes.DASHBOARD -> 1240.dp
    Routes.REPORTS -> 1100.dp
    Routes.TRANSACTIONS -> 860.dp
    else -> 760.dp
}
