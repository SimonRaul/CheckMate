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
import com.checkmate.ui.detail.ReceiptDetailViewModel
import androidx.navigation.toRoute
import com.checkmate.ui.auth.LoginScreen
import com.checkmate.ui.auth.RegisterScreen
import com.checkmate.ui.detail.ReceiptDetailScreen
import com.checkmate.ui.home.HomeScreen
import com.checkmate.ui.newreceipt.AssignScreen
import com.checkmate.ui.newreceipt.NewReceiptViewModel
import com.checkmate.ui.newreceipt.ReviewItemsScreen
import com.checkmate.ui.newreceipt.ScanScreen
import com.checkmate.ui.newreceipt.SummaryScreen
import com.checkmate.ui.profile.ChangePasswordScreen
import com.checkmate.ui.profile.EditProfileScreen
import com.checkmate.ui.profile.FriendChecksScreen
import com.checkmate.ui.profile.FriendsScreen
import com.checkmate.ui.profile.MessageTemplateScreen
import com.checkmate.ui.profile.ProfileScreen
import com.checkmate.ui.theme.Motion
import com.checkmate.ui.theme.rememberReducedMotion

/**
 * App navigation:
 *
 * Home ──Scan bill──▶ [Scan → Review → Assign → Summary] ──Save──▶ Receipt detail
 *   ├──receipt row──▶ Receipt detail
 *   └──avatar───────▶ Profile ─▶ Edit profile · Change password · Payment message · Friends
 *
 * Shown only when signed in; signed out the app shows [AuthNavHost] instead.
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
                onOpenProfile = { navController.navigate(ProfileRoute) },
            )
        }

        composable<ProfileRoute> {
            ProfileScreen(
                viewModel = hiltViewModel(),
                onBack = { navController.navigateUp() },
                onEditProfile = { navController.navigate(EditProfileRoute) },
                onChangePassword = { navController.navigate(ChangePasswordRoute) },
                onEditMessage = { navController.navigate(MessageTemplateRoute) },
                onFriends = { navController.navigate(FriendsRoute) },
            )
        }
        composable<EditProfileRoute> {
            EditProfileScreen(viewModel = hiltViewModel(), onBack = { navController.navigateUp() })
        }
        composable<ChangePasswordRoute> {
            ChangePasswordScreen(viewModel = hiltViewModel(), onBack = { navController.navigateUp() })
        }
        composable<MessageTemplateRoute> {
            MessageTemplateScreen(viewModel = hiltViewModel(), onBack = { navController.navigateUp() })
        }
        composable<FriendsRoute> {
            FriendsScreen(
                viewModel = hiltViewModel(),
                onBack = { navController.navigateUp() },
                onOpenFriend = { id -> navController.navigate(FriendRoute(id)) },
            )
        }
        composable<FriendRoute> {
            FriendChecksScreen(
                viewModel = hiltViewModel(),
                onBack = { navController.navigateUp() },
                onOpenReceipt = { id -> navController.navigate(ReceiptRoute(id)) },
            )
        }

        composable<ReceiptRoute> { entry ->
            val id = entry.toRoute<ReceiptRoute>().id
            ReceiptDetailScreen(
                viewModel = hiltViewModel(),
                onBack = { navController.navigateUp() },
                onEdit = { navController.navigate(EditReceiptGraph(id)) },
            )
        }

        // FEAT-1: the same screens, pre-filled from the saved check; Save changes returns to it.
        navigation<EditReceiptGraph>(startDestination = EditReviewRoute) {
            fun close() = navController.popBackStack<EditReceiptGraph>(inclusive = true)
            composable<EditReviewRoute> { entry ->
                ReviewItemsScreen(
                    viewModel = entry.editReceiptViewModel(navController),
                    onBack = { close() },
                    onNext = { navController.navigate(EditAssignRoute) { launchSingleTop = true } },
                    onDiscard = { close() },
                )
            }
            composable<EditAssignRoute> { entry ->
                AssignScreen(
                    viewModel = entry.editReceiptViewModel(navController),
                    onBack = { navController.navigateUp() },
                    onNext = { navController.navigate(EditSummaryRoute) { launchSingleTop = true } },
                )
            }
            composable<EditSummaryRoute> { entry ->
                SummaryScreen(
                    viewModel = entry.editReceiptViewModel(navController),
                    onBack = { navController.navigateUp() },
                    onAddRevtag = { navController.navigate(EditProfileRoute) },
                    onSaved = { _, notice ->
                        close()
                        // The detail screen is on top again; hand it the "marked unpaid" notice.
                        navController.currentBackStackEntry?.savedStateHandle?.set(ReceiptDetailViewModel.NOTICE, notice)
                    },
                )
            }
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
                    onDiscard = { navController.popBackStack<NewReceiptGraph>(inclusive = true) },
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
                    onAddRevtag = { navController.navigate(EditProfileRoute) },
                    onSaved = { id, _ ->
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

@Composable
private fun NavBackStackEntry.editReceiptViewModel(navController: NavController): NewReceiptViewModel {
    val graphEntry = remember(this) { navController.getBackStackEntry<EditReceiptGraph>() }
    return hiltViewModel(graphEntry)
}

/** Signed out: Login ⇄ Register (AUTH-4). Signing in swaps this whole graph for the app's. */
@Composable
fun AuthNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = LoginRoute) {
        composable<LoginRoute> {
            LoginScreen(viewModel = hiltViewModel(), onCreateAccount = { navController.navigate(RegisterRoute) })
        }
        composable<RegisterRoute> {
            RegisterScreen(viewModel = hiltViewModel(), onBack = { navController.navigateUp() })
        }
    }
}
