package pt.aguiarvieira.jellymusic.data.subsonic

/**
 * Client-side relevance ranking for Subsonic `search3` results.
 *
 * Some servers (Gonic) return plain substring matches in database order, so a search for "Cry"
 * lists "Crystal Caves" and "The Crypt" before a song titled exactly "Cry" — which can then fall
 * past the result limit entirely. We ask the server for a wide batch and rank it here:
 *
 * 0. exact name match
 * 1. name starts with the query
 * 2. a word in the name starts with the query
 * 3. name contains the query anywhere
 * 4. anything else (the server matched another field, e.g. artist)
 *
 * The sort is stable, so the server's own order is kept within a tier — servers that already rank
 * (Navidrome, Jellyfin's Subsonic API) lose nothing.
 */
internal fun <T> List<T>.rankedBy(query: String, limit: Int, name: (T) -> String?): List<T> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return take(limit)
    return sortedBy { matchTier(name(it), q) }.take(limit)
}

internal fun matchTier(name: String?, normalizedQuery: String): Int {
    val n = name?.trim()?.lowercase() ?: return 4
    return when {
        n == normalizedQuery -> 0
        n.startsWith(normalizedQuery) -> 1
        startsAWord(n, normalizedQuery) -> 2
        n.contains(normalizedQuery) -> 3
        else -> 4
    }
}

/** True if [q] occurs in [n] right after a non-letter/digit (a word boundary). */
private fun startsAWord(n: String, q: String): Boolean {
    var i = n.indexOf(q)
    while (i >= 0) {
        if (i == 0 || !n[i - 1].isLetterOrDigit()) return true
        i = n.indexOf(q, i + 1)
    }
    return false
}
