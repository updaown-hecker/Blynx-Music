package com.opentune.data.library

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryArtworkTest {

    @Test
    fun localUsesInMemoryIndexAndIgnoresTmpOrEmptyFiles() {
        val dir = createTempDirectory("library-artwork-test").toFile()
        try {
            val url = "https://lh3.googleusercontent.com/sample=w120-h120-l90-rj"
            val resizedUrl = "https://lh3.googleusercontent.com/sample=w544-h544-l90-rj"
            val key = requireNotNull(LibraryArtwork.keyFor(url))
            assertEquals(key, LibraryArtwork.keyFor(resizedUrl))

            // Empty directory -> null
            LibraryArtwork.initForTest(dir)
            assertNull(LibraryArtwork.local(url))

            // 0-byte file and .tmp file should be ignored
            File(dir, key).writeBytes(ByteArray(0))
            File(dir, "$key.tmp").writeBytes(byteArrayOf(1, 2, 3))
            LibraryArtwork.initForTest(dir)
            assertNull(LibraryArtwork.local(url))

            // Valid non-empty file -> indexed and returned as file URI
            val file = File(dir, key).apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            LibraryArtwork.initForTest(dir)
            val resolved = LibraryArtwork.local(resizedUrl)
            assertNotNull(resolved)
            assertEquals(file.toURI().toString(), resolved)
        } finally {
            dir.deleteRecursively()
        }
    }
}
