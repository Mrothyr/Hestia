package net.meekorah.hestia

import net.meekorah.hestia.data.backup.ContactBackupManager
import net.meekorah.hestia.domain.profile.OwnProfileManager
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.presentation.screens.settings.BackupViewModel
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import net.meekorah.hestia.domain.repository.ContactsRepository
import net.meekorah.hestia.domain.label.AccountLabelProvider
import net.meekorah.hestia.domain.label.CityLabelProvider
import net.meekorah.hestia.domain.label.CommunityLabelProvider
import net.meekorah.hestia.domain.label.CountryLabelProvider
import net.meekorah.hestia.domain.label.MessengerLabelProvider
import net.meekorah.hestia.domain.label.GroupLabelProvider
import net.meekorah.hestia.domain.label.OrganizationLabelProvider
import net.meekorah.hestia.domain.label.LabelGroupSyncManager
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.data.shadow.CompanionManager
import net.meekorah.hestia.data.shadow.ContactPrefsManager
import net.meekorah.hestia.data.shadow.ShadowAccountManager
import net.meekorah.hestia.data.shadow.ShadowContactsManager
import net.meekorah.hestia.data.shadow.ShadowMetadataHelper
import net.meekorah.hestia.data.shadow.TrashMigrationHelper
import net.meekorah.hestia.util.PreferenceManager
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single { ShadowAccountManager(androidContext()) }
    single { ShadowContactsManager(androidContext(), get()) }
    single { ShadowMetadataHelper(androidContext()) }
    single { CompanionManager(androidContext(), get(), get<ShadowContactsManager>(), get()) }
    single { ContactPrefsManager(androidContext(), get(), get<ShadowContactsManager>(), get()) }
    single { TrashMigrationHelper(androidContext(), get()) }

    single { ContactsRepository(androidContext(), get<ShadowContactsManager>(), get<CompanionManager>(), get<ContactPrefsManager>(), get<PreferenceManager>()) }
    single<IContactsRepository> { get<ContactsRepository>() }
    single {
        PreferenceManager(androidContext())
    }
    single {
        SyntheticLabelEngine(
            providers = listOf(
                CommunityLabelProvider(),
                MessengerLabelProvider(),
                CityLabelProvider(),
                CountryLabelProvider(),
                OrganizationLabelProvider(),
                AccountLabelProvider(),
                GroupLabelProvider()
            )
        )
    }
    single { ContactBackupManager(get(), get(), get<CompanionManager>()) }
    single { OwnProfileManager(androidContext(), get(), get()) }
    single { LabelGroupSyncManager(androidContext(), get(), get(), get()) }
    viewModel { ContactsViewModel(get(), get(), androidContext(), get(), get(), get(), get()) }
    viewModel { BackupViewModel(get(), get(), get(), get<CompanionManager>()) }
}
