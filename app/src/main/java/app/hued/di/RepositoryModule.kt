package app.hued.di

import app.hued.data.repository.PaletteRepository
import app.hued.data.repository.PaletteRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindPaletteRepository(impl: PaletteRepositoryImpl): PaletteRepository
}
