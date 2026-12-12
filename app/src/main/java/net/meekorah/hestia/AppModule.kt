package net.meekorah.hestia

import androidx.room.Room
import net.meekorah.hestia.data.db.HestiaDatabase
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
import net.meekorah.hestia.data.shadow.ShadowAccountManager
import net.meekorah.hestia.data.shadow.ShadowContactsManager
import net.meekorah.hestia.data.shadow.TrashMigrationHelper
import net.meekorah.hestia.util.PreferenceManager
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            HestiaDatabase::class.java,
            "hestia_database"
        ).allowMainThreadQueries()
            .addMigrations(HestiaDatabase.MIGRATION_1_2, HestiaDatabase.MIGRATION_2_3, HestiaDatabase.MIGRATION_3_4)
            .build()
    }
    single { get<HestiaDatabase>().trashedContactDao() }

    single { ContactsRepository(androidContext(), get()) }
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
    single { ShadowAccountManager(androidContext()) }
    single { ShadowContactsManager(androidContext(), get()) }
    single { TrashMigrationHelper(androidContext(), get(), get()) }
    single { ContactBackupManager(get(), get()) }
    single { OwnProfileManager(androidContext(), get(), get()) }
    single { LabelGroupSyncManager(androidContext(), get(), get(), get()) }
    viewModel { ContactsViewModel(get(), get(), get(), androidContext(), get(), get(), get()) }
    viewModel { BackupViewModel(get(), get(), get()) }
}
