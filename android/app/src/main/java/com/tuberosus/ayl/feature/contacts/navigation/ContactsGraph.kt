package com.tuberosus.ayl.feature.contacts.navigation

import androidx.compose.runtime.State
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import com.tuberosus.ayl.feature.contacts.contacts_head.ContactsHeadScreenRoot
import com.tuberosus.ayl.feature.contacts.contacts_region.ContactsRegionScreenRoot
import com.tuberosus.ayl.feature.contacts.donation.DonationScreenRoot

fun NavGraphBuilder.contactsGraph(
    navController: NavController,
    adminUid: State<String?>
) {
    navigation<ContactsGraphRoutes.Graph>(
        startDestination = ContactsGraphRoutes.ContactsHead
    ) {
        composable<ContactsGraphRoutes.ContactsHead> {
            ContactsHeadScreenRoot(
                isAdmin = adminUid.value != null,
                onRegionsContactsClick = {
                    navController.navigate(ContactsGraphRoutes.ContactsRegion)
                }
            )
        }
        composable<ContactsGraphRoutes.ContactsRegion> {
            ContactsRegionScreenRoot(
                isAdmin = adminUid.value != null,
                onBackClick = { navController.popBackStack() }
            )
        }
        composable<ContactsGraphRoutes.Donation> {
            DonationScreenRoot(
                onBackClick = { navController.popBackStack() }
            )
        }
    }
}
