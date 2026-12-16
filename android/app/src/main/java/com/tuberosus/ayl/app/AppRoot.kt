package com.tuberosus.ayl.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavDestination.Companion.hasRoute
import com.tuberosus.ayl.R
import com.tuberosus.ayl.feature.home.navigation.HomeGraphRoutes
import com.tuberosus.ayl.ui.theme.Blue
import com.tuberosus.ayl.ui.theme.Green
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.tuberosus.ayl.feature.participant.ParticipantData
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.Row
import androidx.navigation.NavDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tuberosus.ayl.feature.admin.AuthViewModel
import com.tuberosus.ayl.feature.gallery.navigation.GalleryGraphRoutes
import com.tuberosus.ayl.feature.news.navigation.NewsGraphRoutes
import com.tuberosus.ayl.feature.staff.navigation.StaffGraphRoutes
import com.tuberosus.ayl.navigation.AppBottomBar
import com.tuberosus.ayl.navigation.AppNavGraph
import com.tuberosus.ayl.ui.components.bottomsheets.AppRootBottomSheet
import com.tuberosus.ayl.ui.components.bottomsheets.BottomSheetType
import com.tuberosus.ayl.ui.components.topbars.AdminTopBar
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    darkTheme: Boolean,
    notificationNewsId: String?,
    onNotificationHandled: () -> Unit,
    onThemeToggle: () -> Unit,
    authViewModel: AuthViewModel = koinViewModel()
) {
    val navController = rememberNavController()
    LaunchedEffect(notificationNewsId) {
        val newsId = notificationNewsId ?: return@LaunchedEffect
        navController.navigate(NewsGraphRoutes.NewsDetails(newsId)) { launchSingleTop = true }
        onNotificationHandled()
    }
    val currentDestination = navController.currentBackStackEntryAsState().value?.destination

    val participantData = remember { ParticipantData() }
    val uid by participantData.session.collectAsState(initial = null)
    val context = LocalContext.current
    LaunchedEffect(uid) {
        try {
            PushTokenRegistration.sync(context.applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("AYL", "Unable to associate notification token", e)
        }
    }
    var verifiedAdminUid by remember(uid) { mutableStateOf<String?>(null) }
    LaunchedEffect(uid) {
        val accountId = uid ?: return@LaunchedEffect
        try {
            if (participantData.isAdmin(accountId)) verifiedAdminUid = accountId
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fail closed if administrator status cannot be verified.
        }
    }
    val isAdmin = uid != null && verifiedAdminUid == uid

    val showAdminTopBar =
        isAdmin &&
        isRouteRequiringAdmin(currentDestination)

    var showDialogType by rememberSaveable { mutableStateOf<BottomSheetType?>(null) }


    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            AppBottomBar(navController)
        },
        topBar = {
            if (currentDestination?.hasRoute<HomeGraphRoutes.About>() == true) {
                TopAppBar(
                    title = {},
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        Row {
                            IconButton(onClick = { navController.navigate(HomeGraphRoutes.Account) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_profile),
                                    contentDescription = "Личный кабинет",
                                    tint = Blue
                                )
                            }
                            IconButton(onClick = { navController.navigate(HomeGraphRoutes.Quiz) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_quiz),
                                    contentDescription = "Квиз",
                                    tint = Blue
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onThemeToggle) {
                            Icon(
                                painter = painterResource(
                                    if (darkTheme) R.drawable.ic_sun else R.drawable.ic_moon
                                ),
                                contentDescription = if (darkTheme) "Светлая тема" else "Тёмная тема",
                                tint = if (darkTheme) Green else Blue
                            )
                        }
                    }
                )
            } else if (showAdminTopBar) {
                AdminTopBar(
                    onExitClick = authViewModel::signOut,
                    onAddClick = {
                        showDialogType = when (currentAdminScreen(currentDestination?.route)) {
                            AdminScreen.GALLERY -> BottomSheetType.GalleryType()
                            AdminScreen.NEWS -> BottomSheetType.NewsType()
                            AdminScreen.STAFF -> BottomSheetType.StaffType()
                            null -> null
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        AppNavGraph(
            navHostController = navController,
            verifiedAdminUid = verifiedAdminUid.takeIf { it == uid },
            onItemUpdate = { bottomSheetType ->
                showDialogType = bottomSheetType
            },
            modifier = Modifier.padding(paddingValues)
        )
    }

    AppRootBottomSheet(
        authViewModel = authViewModel,
        onTypeChange = { type ->
            showDialogType = type
        },
        showDialogType = showDialogType
    )
}

private fun isRouteRequiringAdmin(currentDestination: NavDestination?): Boolean {
    val adminDestinations = setOf(
        GalleryGraphRoutes.GalleryList::class.qualifiedName,
        NewsGraphRoutes.NewsList::class.qualifiedName,
        StaffGraphRoutes.StaffList::class.qualifiedName
    )
    return currentDestination?.route in adminDestinations
}

private fun currentAdminScreen(route: String?): AdminScreen? {
    return when (route) {
        GalleryGraphRoutes.GalleryList::class.qualifiedName -> AdminScreen.GALLERY
        NewsGraphRoutes.NewsList::class.qualifiedName -> AdminScreen.NEWS
        StaffGraphRoutes.StaffList::class.qualifiedName -> AdminScreen.STAFF
        else -> null
    }
}

enum class AdminScreen {
    GALLERY,
    NEWS,
    STAFF
}
