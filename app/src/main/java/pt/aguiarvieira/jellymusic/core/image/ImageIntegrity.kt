package pt.aguiarvieira.jellymusic.core.image

import java.io.File
import java.io.RandomAccessFile

/**
 * Tells a complete image from one whose download stopped early. Android decodes a cut-off JPEG
 * without complaint — the missing rows just come out blank — so a truncated cover would otherwise be
 * cached and shown as if it were fine.
 *
 * Looks only at the file's head (to recognise the format) and tail (where a complete file ends with
 * the format's terminator), so it's cheap even for large covers.
 */
object ImageIntegrity {

    enum class Verdict {
        COMPLETE,

        /** The format's end marker is missing: the data stops part-way through the image. */
        TRUNCATED,

        /** A format this doesn't check (GIF, AVIF, …): assumed fine. */
        UNKNOWN,
    }

    /** Bytes of the head needed to recognise the format. */
    private const val HEAD_BYTES = 16

    /**
     * How far back from the end to look for the terminator. Some encoders append a little padding
     * or metadata after a JPEG's end marker, so it needn't be the very last bytes.
     */
    private const val TAIL_BYTES = 16 * 1024

    private const val RIFF_HEADER_BYTES = 8

    fun check(bytes: ByteArray): Verdict = check(
        head = bytes.copyOfRange(0, minOf(HEAD_BYTES, bytes.size)),
        tail = bytes.copyOfRange(maxOf(0, bytes.size - TAIL_BYTES), bytes.size),
        size = bytes.size.toLong(),
    )

    fun check(file: File): Verdict = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val size = raf.length()
            val head = ByteArray(minOf(HEAD_BYTES.toLong(), size).toInt()).also { raf.readFully(it) }
            val tailLength = minOf(TAIL_BYTES.toLong(), size).toInt()
            raf.seek(size - tailLength)
            val tail = ByteArray(tailLength).also { raf.readFully(it) }
            check(head, tail, size)
        }
    }.getOrDefault(Verdict.TRUNCATED) // Unreadable counts as broken: fetching it again is the fix either way.

    private fun check(head: ByteArray, tail: ByteArray, size: Long): Verdict = when {
        head.startsWith(0xFF, 0xD8) -> verdict(tail.containsSequence(0xFF, 0xD9)) // JPEG: EOI marker
        head.startsWith(0x89, 'P'.code, 'N'.code, 'G'.code) ->
            verdict(tail.containsSequence('I'.code, 'E'.code, 'N'.code, 'D'.code)) // PNG: IEND chunk
        head.size >= 12 && head.startsWith('R'.code, 'I'.code, 'F'.code, 'F'.code) &&
            head.copyOfRange(8, 12).contentEquals("WEBP".toByteArray()) ->
            // WebP: the RIFF header states the file's size.
            verdict(size >= head.leUInt32(4) + RIFF_HEADER_BYTES)
        size == 0L -> Verdict.TRUNCATED
        else -> Verdict.UNKNOWN
    }

    private fun verdict(complete: Boolean) = if (complete) Verdict.COMPLETE else Verdict.TRUNCATED

    private fun ByteArray.startsWith(vararg values: Int): Boolean =
        size >= values.size && values.indices.all { this[it] == values[it].toByte() }

    private fun ByteArray.containsSequence(vararg values: Int): Boolean {
        if (size < values.size) return false
        for (i in 0..size - values.size) {
            if (values.indices.all { this[i + it] == values[it].toByte() }) return true
        }
        return false
    }

    private fun ByteArray.leUInt32(offset: Int): Long =
        (0 until 4).fold(0L) { acc, i -> acc or ((this[offset + i].toLong() and 0xFF) shl (8 * i)) }
}
