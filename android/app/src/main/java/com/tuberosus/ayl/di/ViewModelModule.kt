package com.tuberosus.ayl.di

import com.tuberosus.ayl.feature.admin.AuthViewModel
import com.tuberosus.ayl.feature.contacts.contacts_head.ContactsHeadViewModel
import com.tuberosus.ayl.feature.contacts.contacts_region.ContactsRegionViewModel
import com.tuberosus.ayl.feature.contacts.donation.DonationViewModel
import com.tuberosus.ayl.feature.gallery.gallery_admin.GalleryAdminViewModel
import com.tuberosus.ayl.feature.gallery.gallery_list.GalleryListViewModel
import com.tuberosus.ayl.feature.home.documents.DocumentsViewModel
import com.tuberosus.ayl.feature.news.news_admin.NewsAdminViewModel
import com.tuberosus.ayl.feature.news.news_details.NewsDetailsViewModel
import com.tuberosus.ayl.feature.news.news_list.NewsListViewModel
import com.tuberosus.ayl.feature.staff.staff_admin.StaffAdminViewModel
import com.tuberosus.ayl.feature.staff.staff_list.StaffListViewModel
import org.koin.android.ext.koin.androidApplication
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val viewModelModule = module {
    viewModelOf(::DocumentsViewModel)

    viewModelOf(::GalleryListViewModel)
    viewModelOf(::NewsListViewModel)
    viewModelOf(::NewsDetailsViewModel)
    viewModelOf(::StaffListViewModel)

    viewModelOf(::ContactsHeadViewModel)
    viewModelOf(::ContactsRegionViewModel)
    viewModelOf(::DonationViewModel)

    viewModelOf(::AuthViewModel)

    viewModelOf(::GalleryAdminViewModel)
    viewModel { NewsAdminViewModel(get(), androidApplication()) }
    viewModelOf(::StaffAdminViewModel)
}