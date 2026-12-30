package app.hued.di

import android.content.Context
import android.net.Uri
import app.hued.data.DevToolsSettingsProvider
import app.hued.processing.ColorAggregator
import app.hued.processing.ColorNamer
import app.hued.processing.ColorReader
import app.hued.processing.GalleryScanner
import app.hued.processing.PaletteExtractor
import app.hued.processing.PaletteSurfaces
import app.hued.processing.PhotoAccessManager
import app.hued.processing.PhotoSource
import app.hued.processing.ProcessingNotes
import app.hued.processing.SurfaceUpdater
import app.hued.processing.PoeticDescriptionMatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ProcessingModule {

    @Provides
    @Singleton
    fun provideDevToolsSettingsProvider(@ApplicationContext context: Context): DevToolsSettingsProvider =
        DevToolsSettingsProvider(context)

    @Provides
    @Singleton
    fun provideGalleryScanner(
        @ApplicationContext context: Context,
        accessManager: PhotoAccessManager,
    ): GalleryScanner = GalleryScanner(context, accessManager)

    @Provides
    fun providePhotoSource(scanner: GalleryScanner): PhotoSource = scanner

    @Provides
    fun provideColorReader(extractor: PaletteExtractor): ColorReader =
        ColorReader { uri, maxColors -> extractor.extract(Uri.parse(uri), maxColors)?.hexColors }

    @Provides
    fun provideProcessingNotes(settings: DevToolsSettingsProvider): ProcessingNotes = settings

    @Provides
    fun providePaletteSurfaces(updater: SurfaceUpdater): PaletteSurfaces = updater

    @Provides
    @Singleton
    fun providePaletteExtractor(@ApplicationContext context: Context): PaletteExtractor =
        PaletteExtractor(context)

    @Provides
    @Singleton
    fun provideColorNamer(@ApplicationContext context: Context): ColorNamer =
        ColorNamer(context)

    @Provides
    @Singleton
    fun providePoeticDescriptionMatcher(
        @ApplicationContext context: Context,
    ): PoeticDescriptionMatcher = PoeticDescriptionMatcher(context)

    @Provides
    @Singleton
    fun provideColorAggregator(
        colorNamer: ColorNamer,
        poeticDescriptionMatcher: PoeticDescriptionMatcher,
    ): ColorAggregator = ColorAggregator(colorNamer, poeticDescriptionMatcher)
}
