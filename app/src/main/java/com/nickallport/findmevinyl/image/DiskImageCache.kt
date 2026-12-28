package com.nickallport.findmevinyl.image

import java.io.File
import java.security.MessageDigest

/**
 * Pictures kept in a folder, so they are not downloaded again each time the app starts. Each address
 * has one file named after a hash of it: `.img` holds the downloaded bytes, `.404` is an empty marker
 * for an address that answered 404. Images are kept for [imageMaxAgeMillis]; a 404 only for
 * [missingMaxAgeMillis], which is short so a cover added to the Cover Art Archive later is found.
 * When the files add up to more than [maxBytes] the oldest are deleted first.
 *
 * It is a cache, so nothing here may fail the caller: a folder that cannot be made, a file that
 * cannot be written or one that has gone are all treated as "not kept" and "not found".
 */
class DiskImageCache(
    private val dir: File,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
    private val imageMaxAgeMillis: Long = DEFAULT_IMAGE_MAX_AGE_MILLIS,
    private val missingMaxAgeMillis: Long = DEFAULT_MISSING_MAX_AGE_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis
) {
    sealed class Entry {
        class Image(val bytes: ByteArray) : Entry()
        object Missing : Entry()
    }

    /** What is kept for [url], or null when nothing is or it is too old (an old file is deleted). */
    @Synchronized
    fun get(url: String): Entry? {
        return try {
            val image = File(dir, name(url) + IMAGE)
            if (image.isFile) {
                if (isOld(image, imageMaxAgeMillis)) image.delete() else return Entry.Image(image.readBytes())
            }
            val missing = File(dir, name(url) + MISSING)
            if (missing.isFile) {
                if (isOld(missing, missingMaxAgeMillis)) missing.delete() else return Entry.Missing
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    fun putImage(url: String, bytes: ByteArray) {
        if (bytes.size > maxBytes) return
        write(url, IMAGE, MISSING, bytes)
    }

    @Synchronized
    fun putMissing(url: String) {
        write(url, MISSING, IMAGE, ByteArray(0))
    }

    /** Throws away whatever is kept for [url], such as a file that turned out not to be an image. */
    @Synchronized
    fun forget(url: String) {
        try {
            File(dir, name(url) + IMAGE).delete()
            File(dir, name(url) + MISSING).delete()
        } catch (e: Exception) {
            // A cache: nothing to do.
        }
    }

    private fun write(url: String, extension: String, otherExtension: String, bytes: ByteArray) {
        try {
            if (!dir.isDirectory && !dir.mkdirs()) return
            val target = File(dir, name(url) + extension)
            val temporary = File(dir, name(url) + extension + TEMPORARY)
            temporary.writeBytes(bytes)
            temporary.setLastModified(clock())
            if (!temporary.renameTo(target)) {
                temporary.delete()
                return
            }
            File(dir, name(url) + otherExtension).delete()
            prune()
        } catch (e: Exception) {
            // A cache: not kept.
        }
    }

    private fun prune() {
        val files = dir.listFiles().orEmpty()
        files.filter { it.name.endsWith(TEMPORARY) }.forEach { it.delete() }
        val kept = files.filter { it.name.endsWith(IMAGE) || it.name.endsWith(MISSING) }
        var total = kept.sumOf { it.length() }
        if (total <= maxBytes) return
        for (file in kept.sortedBy { it.lastModified() }) {
            if (total <= maxBytes) break
            total -= file.length()
            file.delete()
        }
    }

    private fun isOld(file: File, maxAgeMillis: Long) = clock() - file.lastModified() > maxAgeMillis

    private fun name(url: String): String =
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        private const val IMAGE = ".img"
        private const val MISSING = ".404"
        private const val TEMPORARY = ".tmp"
        const val DEFAULT_MAX_BYTES = 100L * 1024 * 1024
        const val DEFAULT_IMAGE_MAX_AGE_MILLIS = 90L * 24 * 60 * 60 * 1000
        const val DEFAULT_MISSING_MAX_AGE_MILLIS = 7L * 24 * 60 * 60 * 1000

        /**
         * The cache the app's shared loaders use. `MainActivity` sets it to a folder in the app's cache
         * directory before anything loads a picture. Left null (as in tests), pictures are not kept on disk.
         */
        @Volatile
        var shared: DiskImageCache? = null
    }
}
