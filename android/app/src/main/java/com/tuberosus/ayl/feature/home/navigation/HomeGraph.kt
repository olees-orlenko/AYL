package com.tuberosus.ayl.feature.home.navigation

import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.navigation
import com.tuberosus.ayl.feature.home.about.AboutScreenRoot
import com.tuberosus.ayl.feature.participant.AccountScreen
import com.tuberosus.ayl.feature.participant.PastEventsScreen
import com.tuberosus.ayl.feature.participant.QuizScreen
import com.tuberosus.ayl.feature.participant.RegistrationScreen
import com.tuberosus.ayl.feature.home.advantages.AdvantagesScreenRoot
import com.tuberosus.ayl.feature.home.documents.DocumentsScreenRoot

private const val PROFILE_REVISION = "participantProfileRevision"

fun NavGraphBuilder.homeGraph(
    adminUid: State<String?>,
    navController: NavController,
) {
    navigation<HomeGraphRoutes.Graph>(
        startDestination = HomeGraphRoutes.About
    ) {
        composable<HomeGraphRoutes.About> {
            AboutScreenRoot(
                onAdvantagesClick = {
                    navController.navigate(HomeGraphRoutes.Advantages)
                },
                onDocumentsClick = {
                    navController.navigate(HomeGraphRoutes.Documents)
                },
                onPastEventsClick = { navController.navigate(HomeGraphRoutes.PastEvents) },
            )
        }
        composable<HomeGraphRoutes.Advantages> {
            AdvantagesScreenRoot(
                onBackClick = { navController.popBackStack() }
            )
        }
        dialog<HomeGraphRoutes.Account>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
            val profileRevision by entry.savedStateHandle.getStateFlow(PROFILE_REVISION, 0).collectAsState()
            AccountScreen(
                adminUid = adminUid.value,
                profileRevision = profileRevision,
                onBack = { navController.popBackStack() },
                onRegister = { navController.navigate(HomeGraphRoutes.Registration) }
            )
        }
        dialog<HomeGraphRoutes.Registration>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
            androidx.compose.material3.Surface {
                RegistrationScreen(
                    onBack = { navController.popBackStack() },
                    onRegistered = {
                        navController.previousBackStackEntry?.savedStateHandle?.let { state ->
                            state[PROFILE_REVISION] = (state.get<Int>(PROFILE_REVISION) ?: 0) + 1
                        }
                        navController.popBackStack()
                    }
                )
            }
        }
        composable<HomeGraphRoutes.PastEvents> {
            PastEventsScreen(
                isAdmin = adminUid.value != null,
                onBack = { navController.popBackStack() },
                onAccount = { navController.navigate(HomeGraphRoutes.Account) }
            )
        }
        dialog<HomeGraphRoutes.Quiz>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
            QuizScreen(
                isAdmin = adminUid.value != null,
                onBack = { navController.popBackStack() },
                onAccount = { navController.navigate(HomeGraphRoutes.Account) }
            )
        }
        composable<HomeGraphRoutes.Documents> {
            DocumentsScreenRoot(
                onBackClick = { navController.popBackStack() }
            )
        }
    }
}
