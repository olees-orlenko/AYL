package com.tuberosus.ayl.feature.gallery.navigation

import androidx.compose.runtime.State
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import com.tuberosus.ayl.feature.gallery.gallery_list.GalleryListScreenRoot

fun NavGraphBuilder.galleryGraph(
    adminUid: State<String?>,
) {
    navigation<GalleryGraphRoutes.Graph>(
        startDestination = GalleryGraphRoutes.GalleryList
    ) {
        composable<GalleryGraphRoutes.GalleryList> {
            GalleryListScreenRoot(isLoggedIn = adminUid.value != null)
        }
    }
}