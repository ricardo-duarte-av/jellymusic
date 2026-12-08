package pt.aguiarvieira.jellymusic.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import pt.aguiarvieira.jellymusic.data.auth.AuthRepositoryImpl
import pt.aguiarvieira.jellymusic.data.routing.RoutingLibraryRepository
import pt.aguiarvieira.jellymusic.data.routing.RoutingMediaUrlProvider
import pt.aguiarvieira.jellymusic.data.routing.RoutingMusicRepository
import pt.aguiarvieira.jellymusic.data.routing.RoutingPlayReportSink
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
    abstract fun bindLibraryRepository(impl: RoutingLibraryRepository): LibraryRepository

    @Binds
    @Singleton
    abstract fun bindMusicRepository(impl: RoutingMusicRepository): MusicRepository

    @Binds
    @Singleton
    abstract fun bindMediaUrlProvider(impl: RoutingMediaUrlProvider): MediaUrlProvider

    @Binds
    @Singleton
    abstract fun bindPlayReportSink(impl: RoutingPlayReportSink): PlayReportSink
}
