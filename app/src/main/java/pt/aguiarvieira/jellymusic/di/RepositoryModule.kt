package pt.aguiarvieira.jellymusic.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import pt.aguiarvieira.jellymusic.data.auth.AuthRepositoryImpl
import pt.aguiarvieira.jellymusic.data.jellyfin.JellyfinPlayReportSink
import pt.aguiarvieira.jellymusic.data.jellyfin.StreamUrlBuilder
import pt.aguiarvieira.jellymusic.data.repository.JellyfinLibraryRepository
import pt.aguiarvieira.jellymusic.data.repository.JellyfinMusicRepository
import pt.aguiarvieira.jellymusic.domain.repository.AuthRepository
import pt.aguiarvieira.jellymusic.domain.repository.LibraryRepository
import pt.aguiarvieira.jellymusic.domain.repository.MediaUrlProvider
import pt.aguiarvieira.jellymusic.domain.repository.MusicRepository
import pt.aguiarvieira.jellymusic.domain.repository.PlayReportSink
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindLibraryRepository(impl: JellyfinLibraryRepository): LibraryRepository

    @Binds
    @Singleton
    abstract fun bindMusicRepository(impl: JellyfinMusicRepository): MusicRepository

    @Binds
    @Singleton
    abstract fun bindMediaUrlProvider(impl: StreamUrlBuilder): MediaUrlProvider

    @Binds
    @Singleton
    abstract fun bindPlayReportSink(impl: JellyfinPlayReportSink): PlayReportSink
}
