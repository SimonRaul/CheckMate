package com.checkmate.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.checkmate.ui.detail.ReceiptDetailScreen
import com.checkmate.ui.home.HomeScreen
import com.checkmate.ui.newreceipt.AssignScreen
import com.checkmate.ui.newreceipt.NewReceiptViewModel
import com.checkmate.ui.newreceipt.ReviewItemsScreen
import com.checkmate.ui.newreceipt.ScanScreen
import com.checkmate.ui.newreceipt.SummaryScreen
import com.checkmate.ui.settings.SettingsScreen
import com.checkmate.ui.theme.Motion
import com.checkmate.ui.theme.rememberReducedMotion

/**
 * App navigation:
 *
 * Home ──Scan bill──▶ [Scan → Review → Assign → Summary] ──Save──▶ Receipt detail
 *   ├──receipt row──▶ Receipt detail
 *   └──gear─────────▶ Settings
 */
@Composable
fun CheckMateNavHost(navController: NavHostController = rememberNavController()) {
    val reducedMotion = rememberReducedMotion()
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        // Spatial consistency: forward slides in from the end edge, Back returns it the same way.
        // Springs (no fixed duration) so a quick Back mid-transition reverses smoothly.
        enterTransition = {
            if (reducedMotion) fadeIn(tween(150))
            else slideIntoContainer(SlideDirection.Start, Motion.standard()) { it / 4 } + fadeIn(Motion.standard())
        },
        exitTransition = {
            if (reducedMotion) fadeOut(tween(150))
            else slideOutOfContainer(SlideDirection.Start, Motion.standard()) { it / 10 } + fadeOut(Motion.standard())
        },
        popEnterTransition = {
            if (reducedMotion) fadeIn(tween(150))
            else slideIntoContainer(SlideDirection.End, Motion.standard()) { it / 10 } + fadeIn(Motion.standard())
        },
        popExitTransition = {
            if (reducedMotion) fadeOut(tween(150))
            else slideOutOfContainer(SlideDirection.End, Motion.standard()) { it / 4 } + fadeOut(Motion.standard())
        },
    ) {

        composable<HomeRoute> {
            HomeScreen(
                viewModel = hiltViewModel(),
                onScanBill = { navController.navigate(NewReceiptGraph) },
                onOpenReceipt = { id -> navController.navigate(ReceiptRoute(id)) },
                onOpenSettings = { navController.navigate(SettingsRoute) },
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(viewModel = hiltViewModel(), onBack = { navController.navigateUp() })
        }

        composable<ReceiptRoute> {
            ReceiptDetailScreen(viewModel = hiltViewModel(), onBack = { navController.navigateUp() })
        }

        navigation<NewReceiptGraph>(startDestination = ScanRoute) {
            composable<ScanRoute> { entry ->
                ScanScreen(
                    viewModel = entry.newReceiptViewModel(navController),
                    onClose = { navController.popBackStack<NewReceiptGraph>(inclusive = true) },
                    onOpenReview = { navController.navigate(ReviewRoute) { launchSingleTop = true } },
                )
            }
            composable<ReviewRoute> { entry ->
                ReviewItemsScreen(
                    viewModel = entry.newReceiptViewModel(navController),
                    onBack = { navController.navigateUp() },
                    onNext = { navController.navigate(AssignRoute) { launchSingleTop = true } },
                )
            }
            composable<AssignRoute> { entry ->
                AssignScreen(
                    viewModel = entry.newReceiptViewModel(navController),
                    onBack = { navController.navigateUp() },
                    onNext = { navController.navigate(SummaryRoute) { launchSingleTop = true } },
                )
            }
            composable<SummaryRoute> { entry ->
                SummaryScreen(
                    viewModel = entry.newReceiptViewModel(navController),
                    onBack = { navController.navigateUp() },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onSaved = { id ->
                        navController.navigate(ReceiptRoute(id)) {
                            popUpTo<NewReceiptGraph> { inclusive = true }
                        }
                    },
                )
            }
        }
    }
}

/** The ViewModel is scoped to the nested graph, so all four screens share one draft. */
@Composable
private fun NavBackStackEntry.newReceiptViewModel(navController: NavController): NewReceiptViewModel {
    val graphEntry = remember(this) { navController.getBackStackEntry<NewReceiptGraph>() }
    return hiltViewModel(graphEntry)
}
