package pt.aguiarvieira.jellymusic.ui.feature.folders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.jellymusic.domain.model.Folder
import pt.aguiarvieira.jellymusic.domain.model.QueueSourceType
import pt.aguiarvieira.jellymusic.ui.components.ArtworkImage
import pt.aguiarvieira.jellymusic.ui.components.LocalNowPlaying
import pt.aguiarvieira.jellymusic.ui.components.NowPlayingBars

/** A plain list of folders (the Folders tab's roots). */
@Composable
fun FolderList(
    folders: List<Folder>,
    onFolderClick: (Folder) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
        folderItems(folders, onFolderClick)
    }
}

/** Folder rows for use inside another lazy list. */
fun LazyListScope.folderItems(folders: List<Folder>, onFolderClick: (Folder) -> Unit) {
    items(folders, key = { "folder-${it.id}" }) { folder ->
        FolderRow(folder, onClick = { onFolderClick(folder) })
    }
}

@Composable
private fun FolderRow(folder: Folder, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(folder.name) },
        leadingContent = {
            ArtworkImage(
                url = folder.artworkUrl,
                contentDescription = null,
                fallbackIcon = Icons.Filled.Folder,
                modifier = Modifier.size(48.dp),
            )
        },
        // Marks the folder the queue was started from.
        trailingContent = {
            val nowPlaying = LocalNowPlaying.current
            if (nowPlaying.isFrom(QueueSourceType.FOLDER, folder.id)) {
                NowPlayingBars(playing = nowPlaying.isPlaying, color = MaterialTheme.colorScheme.primary)
            }
        },
        // testTag: handle for ScreenshotTest to open a folder.
        modifier = Modifier.testTag("folderRow").clickable(onClick = onClick),
    )
}
