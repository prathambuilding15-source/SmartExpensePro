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
        // SQLCipher AES-256 full-database encryption. The key is 32 random bytes wrapped by the
        // Android Keystore, so it is passed as a RAW key (x'..'): SQLCipher then skips its
        // 256,000-round PBKDF2 stretching, which only matters for human passwords. This makes
        // opening the database far faster on every launch, with the same AES-256 strength.
        val hex = keys.databasePassphrase().joinToString("") { "%02x".format(it) }
        val factory = SupportOpenHelperFactory("x'$hex'".toByteArray(Charsets.US_ASCII))
        return Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .openHelperFactory(factory)
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    }

    @Provides
    fun provideAuditDao(db: AppDatabase): AuditDao = db.auditDao()
}

/** Lets the Application warm up the database on a background thread at launch. */
@dagger.hilt.EntryPoint
@InstallIn(SingletonComponent::class)
interface WarmUpEntryPoint {
    fun database(): AppDatabase
}
