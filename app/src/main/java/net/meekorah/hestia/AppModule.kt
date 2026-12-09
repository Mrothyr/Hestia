package net.meekorah.hestia

import androidx.room.Room
import net.meekorah.hestia.data.db.HestiaDatabase
import net.meekorah.hestia.data.backup.ContactBackupManager
import net.meekorah.hestia.domain.profile.OwnProfileManager
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.presentation.screens.settings.BackupViewModel
import net.meekorah.hestia.domain.`interface`.IContactsRepository
import net.meekorah.hestia.domain.repository.ContactsRepository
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
            .addMigrations(HestiaDatabase.MIGRATION_1_2)
            .build()
    }
    single { get<HestiaDatabase>().privateContactDao() }
    single { get<HestiaDatabase>().trashedContactDao() }
    single { get<HestiaDatabase>().profileSyncStateDao() }

    single<IContactsRepository> {
        ContactsRepository(androidContext(), get(), get())
    }
    single {
        PreferenceManager(androidContext())
    }
    single { ContactBackupManager(get(), get()) }
    single { OwnProfileManager(androidContext(), get(), get(), get()) }
    viewModel { ContactsViewModel(get(), get(), get(), androidContext(), get(), get()) }
    viewModel { BackupViewModel(get(), get(), get()) }
}
