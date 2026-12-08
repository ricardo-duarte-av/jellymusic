package pt.aguiarvieira.jellymusic.data.subsonic

import kotlinx.coroutines.CancellationException
import pt.aguiarvieira.jellymusic.domain.model.MusicLibrary
import pt.aguiarvieira.jellymusic.domain.repository.LibraryRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Subsonic music folders are the equivalent of Jellyfin music libraries. */
@Singleton
class SubsonicLibraryRepository @Inject constructor(
    private val client: SubsonicClient,
) : LibraryRepository {

    override suspend fun getMusicLibraries(): Result<List<MusicLibrary>> = try {
        Result.success(
            client.get("getMusicFolders", "musicFolders", MusicFoldersDto.serializer())
                ?.musicFolder.orEmpty()
                .map { MusicLibrary(id = it.id, name = it.name ?: "Folder ${it.id}") },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        Result.failure(e)
    }
}
