package pt.aguiarvieira.jellymusic.playback

import android.os.Bundle
import androidx.media3.common.MediaMetadata
import pt.aguiarvieira.jellymusic.domain.model.QueueSource
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType

/**
 * Carries the queue's [QueueSource] on the player's *playlist* metadata
 * ([androidx.media3.common.Player.getPlaylistMetadata]), the Media3 slot for "what this playlist is".
 *
 * Living on the player (rather than in app-side state) means the service sees it too, so it is
 * persisted with the queue, survives a player rebuild, and is replaced when Android Auto starts a
 * queue of its own. The player keeps it across setMediaItems, so every entry point that starts a new
 * queue must set it (to [MediaMetadata.EMPTY] when there is no single origin).
 */
object QueueSourceMetadata {
    private const val KEY_TYPE = "jm.queueSource.type"
    private const val KEY_ID = "jm.queueSource.id"

    fun toMetadata(source: QueueSource?): MediaMetadata {
        if (source == null) return MediaMetadata.EMPTY
        return MediaMetadata.Builder()
            .setTitle(source.name)
            .setExtras(
                Bundle().apply {
                    putString(KEY_TYPE, source.type.name)
                    putString(KEY_ID, source.id)
                },
            )
            .build()
    }

    fun fromMetadata(metadata: MediaMetadata?): QueueSource? {
        val extras = metadata?.extras ?: return null
        val type = extras.getString(KEY_TYPE)
            ?.let { name -> QueueSourceType.entries.firstOrNull { it.name == name } }
            ?: return null
        val id = extras.getString(KEY_ID) ?: return null
        return QueueSource(type, id, metadata.title?.toString().orEmpty())
    }
}
