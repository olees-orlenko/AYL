package com.tuberosus.ayl.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.tuberosus.ayl.feature.contacts.navigation.contactsGraph
import com.tuberosus.ayl.feature.gallery.navigation.galleryGraph
import com.tuberosus.ayl.feature.home.navigation.HomeGraphRoutes
import com.tuberosus.ayl.feature.home.navigation.homeGraph
import com.tuberosus.ayl.feature.news.navigation.newsGraph
import com.tuberosus.ayl.feature.staff.navigation.staffGraph
import com.tuberosus.ayl.ui.components.bottomsheets.BottomSheetType

@Composable
fun AppNavGraph(
    navHostController: NavHostController,
    verifiedAdminUid: String?,
    onItemUpdate: (BottomSheetType?) -> Unit,
    modifier: Modifier = Modifier
) {
    val adminUid = rememberUpdatedState(verifiedAdminUid)
    NavHost(
        navController = navHostController,
        startDestination = HomeGraphRoutes.Graph,
        modifier = modifier
    ) {
        homeGraph(
            adminUid = adminUid,
            navController = navHostController,
        )
        galleryGraph(adminUid = adminUid)
        newsGraph(
            adminUid = adminUid,
            onEditNews = { news ->
                onItemUpdate(
                    BottomSheetType.NewsType(news)
                )
            },
            navController = navHostController
        )
        staffGraph(
            adminUid = adminUid,
            onStaffEdit = { staff ->
                onItemUpdate(
                    BottomSheetType.StaffType(staff)
                )
            }
        )
        contactsGraph(navHostController, adminUid = adminUid)
    }
}
