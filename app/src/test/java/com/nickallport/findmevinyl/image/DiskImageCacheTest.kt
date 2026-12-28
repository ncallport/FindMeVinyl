package com.nickallport.findmevinyl.image

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DiskImageCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun cache(maxBytes: Long = 1_000_000, dir: File = File(folder.root, "images")) =
        DiskImageCache(dir, maxBytes = maxBytes, imageMaxAgeMillis = 90 * day, missingMaxAgeMillis = 7 * day, clock = { now })

    @Test
    fun `an address never stored gives nothing`() {
        assertNull(cache().get("https://example.com/a.jpg"))
    }

    @Test
    fun `a stored image comes back as it was`() {
        val cache = cache()
        cache.putImage("https://example.com/a.jpg", byteArrayOf(1, 2, 3))

        val found = cache.get("https://example.com/a.jpg") as DiskImageCache.Entry.Image

        assertArrayEquals(byteArrayOf(1, 2, 3), found.bytes)
    }

    @Test
    fun `an address that answered 404 is remembered as missing`() {
        val cache = cache()
        cache.putMissing("https://example.com/none.jpg")

        assertEquals(DiskImageCache.Entry.Missing, cache.get("https://example.com/none.jpg"))
    }

    @Test
    fun `a stored image survives a new cache on the same folder`() {
        cache().putImage("https://example.com/a.jpg", byteArrayOf(9))

        val found = cache().get("https://example.com/a.jpg") as DiskImageCache.Entry.Image

        assertArrayEquals(byteArrayOf(9), found.bytes)
    }

    @Test
    fun `addresses that differ only in the query are kept apart`() {
        val cache = cache()
        cache.putImage("https://example.com/a.jpg?width=120", byteArrayOf(1))
        cache.putImage("https://example.com/a.jpg?width=400", byteArrayOf(2))

        assertArrayEquals(byteArrayOf(1), (cache.get("https://example.com/a.jpg?width=120") as DiskImageCache.Entry.Image).bytes)
        assertArrayEquals(byteArrayOf(2), (cache.get("https://example.com/a.jpg?width=400") as DiskImageCache.Entry.Image).bytes)
    }

    @Test
    fun `an image is kept for 90 days and then forgotten`() {
        val cache = cache()
        cache.putImage("u", byteArrayOf(1))

        now += 89 * day
        assertTrue(cache.get("u") is DiskImageCache.Entry.Image)

        now += 2 * day
        assertNull(cache.get("u"))
    }

    @Test
    fun `a missing marker is kept for 7 days only, so a cover added later is found`() {
        val cache = cache()
        cache.putMissing("u")

        now += 6 * day
        assertEquals(DiskImageCache.Entry.Missing, cache.get("u"))

        now += 2 * day
        assertNull(cache.get("u"))
    }

    @Test
    fun `storing an image over a missing marker replaces it, and the other way round`() {
        val cache = cache()
        cache.putMissing("u")
        cache.putImage("u", byteArrayOf(5))
        assertTrue(cache.get("u") is DiskImageCache.Entry.Image)

        cache.putMissing("u")
        assertEquals(DiskImageCache.Entry.Missing, cache.get("u"))
    }

    @Test
    fun `over the size limit the oldest files go first`() {
        val cache = cache(maxBytes = 25)
        cache.putImage("old", ByteArray(10))
        now += 1000
        cache.putImage("middle", ByteArray(10))
        now += 1000
        cache.putImage("new", ByteArray(10))

        assertNull(cache.get("old"))
        assertTrue(cache.get("middle") is DiskImageCache.Entry.Image)
        assertTrue(cache.get("new") is DiskImageCache.Entry.Image)
    }

    @Test
    fun `an image bigger than the whole limit is not kept`() {
        val cache = cache(maxBytes = 5)
        cache.putImage("big", ByteArray(10))

        assertNull(cache.get("big"))
    }

    @Test
    fun `a file taken away outside the app is just a miss`() {
        val dir = File(folder.root, "images")
        val cache = cache(dir = dir)
        cache.putImage("u", byteArrayOf(1))
        dir.listFiles()!!.forEach { it.delete() }

        assertNull(cache.get("u"))
    }

    @Test
    fun `forget removes one address`() {
        val cache = cache()
        cache.putImage("u", byteArrayOf(1))

        cache.forget("u")

        assertNull(cache.get("u"))
    }

    @Test
    fun `a folder that cannot be made gives a cache that stores nothing and does not crash`() {
        val blocker = folder.newFile("blocker")
        val cache = cache(dir = File(blocker, "images"))

        cache.putImage("u", byteArrayOf(1))

        assertNull(cache.get("u"))
    }
}
