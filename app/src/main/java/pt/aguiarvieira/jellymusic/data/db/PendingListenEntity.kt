package pt.aguiarvieira.jellymusic.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A finished listen waiting to be submitted to ListenBrainz. Listens are recorded locally first, so
 * offline plays (downloads, no signal) are kept and sent once a connection is available.
 */
@Entity(tableName = "pending_listens")
data class PendingListenEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** When the track started playing, in Unix seconds (ListenBrainz's `listened_at`). */
    val listenedAt: Long,
    val trackName: String,
    val artistName: String,
    val releaseName: String?,
    val durationMs: Long?,
)

@Dao
interface PendingListenDao {
    @Insert
    suspend fun insert(listen: PendingListenEntity)

    @Query("SELECT * FROM pending_listens ORDER BY listenedAt LIMIT :limit")
    suspend fun oldest(limit: Int): List<PendingListenEntity>

    @Query("DELETE FROM pending_listens WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM pending_listens")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM pending_listens")
    fun observeCount(): Flow<Int>
}
