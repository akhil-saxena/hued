package app.hued.di

import app.hued.data.local.dao.CollectionDao
import app.hued.data.local.dao.PeriodNameDao
import android.content.Context
import androidx.room.Room
import app.hued.data.local.HuedDatabase
import app.hued.data.local.dao.ExcludedFolderDao
import app.hued.data.local.dao.PaletteResultDao
import app.hued.data.local.dao.PeriodPaletteDao
import app.hued.data.local.dao.ProcessingCheckpointDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): HuedDatabase =
        Room.databaseBuilder(
            context,
            HuedDatabase::class.java,
            "hued-database",
        )
            // Spread the canonical list so a new migration is picked up by declaring it once,
            // rather than having to remember to add it here as well.
            .addMigrations(*HuedDatabase.ALL_MIGRATIONS)
            .build()

    @Provides
    fun providePaletteResultDao(db: HuedDatabase): PaletteResultDao = db.paletteResultDao()

    @Provides
    fun providePeriodPaletteDao(db: HuedDatabase): PeriodPaletteDao = db.periodPaletteDao()

    @Provides
    fun provideProcessingCheckpointDao(db: HuedDatabase): ProcessingCheckpointDao = db.processingCheckpointDao()

    @Provides
    fun provideExcludedFolderDao(db: HuedDatabase): ExcludedFolderDao = db.excludedFolderDao()

    @Provides
    fun providePeriodNameDao(db: HuedDatabase): PeriodNameDao = db.periodNameDao()

    @Provides
    fun provideCollectionDao(db: HuedDatabase): CollectionDao = db.collectionDao()
}
