package com.smartexpense.pro.di

import android.content.Context
import androidx.room.Room
import com.smartexpense.pro.data.db.ALL_MIGRATIONS
import com.smartexpense.pro.data.db.AppDatabase
import com.smartexpense.pro.data.db.AuditDao
import com.smartexpense.pro.data.security.KeyManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context, keys: KeyManager): AppDatabase {
        System.loadLibrary("sqlcipher")
        // SQLCipher AES-256 full-database encryption; passphrase is random and wrapped by Android Keystore.
        val factory = SupportOpenHelperFactory(keys.databasePassphrase())
        return Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .openHelperFactory(factory)
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    }

    @Provides
    fun provideAuditDao(db: AppDatabase): AuditDao = db.auditDao()
}
