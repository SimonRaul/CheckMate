package com.checkmate.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe Navigation-Compose routes.

@Serializable data object HomeRoute

// Profile (replaces Settings, PROF-2)
@Serializable data object ProfileRoute

@Serializable data object EditProfileRoute

@Serializable data object ChangePasswordRoute

@Serializable data object MessageTemplateRoute

@Serializable data object FriendsRoute

// Signed out (AUTH-4)
@Serializable data object LoginRoute

@Serializable data object RegisterRoute

@Serializable data class ReceiptRoute(val id: Long)

/** Nested graph for Scan → Review → Assign → Summary; shares one NewReceiptViewModel. */
@Serializable data object NewReceiptGraph

@Serializable data object ScanRoute

@Serializable data object ReviewRoute

@Serializable data object AssignRoute

@Serializable data object SummaryRoute
