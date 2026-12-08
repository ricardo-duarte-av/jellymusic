package pt.aguiarvieira.jellymusic.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

const val MAX_RATING = 5

/** Five tappable stars; tapping the current rating clears it. */
@Composable
fun RatingBar(rating: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        for (star in 1..MAX_RATING) {
            IconButton(onClick = { onRate(if (star == rating) 0 else star) }) {
                Icon(
                    imageVector = if (star <= rating) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Rate $star of $MAX_RATING",
                    tint = if (star <= rating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * A top-bar action showing the item's star rating (a filled star with the count when rated); tapping
 * opens a five-star picker. For servers with ratings (Subsonic).
 */
@Composable
fun RatingButton(rating: Int, onRate: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        if (rating > 0) {
            TextButton(onClick = { expanded = true }) {
                Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("$rating", modifier = Modifier.padding(start = 4.dp))
            }
        } else {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Outlined.StarBorder, contentDescription = "Rate")
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RatingBar(
                rating = rating,
                onRate = {
                    onRate(it)
                    expanded = false
                },
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
