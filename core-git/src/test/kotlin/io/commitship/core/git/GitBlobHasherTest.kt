package io.commitship.core.git

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class GitBlobHasherTest {

    @Test
    fun `empty blob matches git hash-object empty vector`() {
        val expected = "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391"
        assertEquals(expected, GitBlobHasher.sha1(ByteArray(0)))
    }

    @Test
    fun `hello newline matches git hash-object vector`() {
        val bytes = "hello\n".toByteArray(Charsets.UTF_8)
        val expected = "ce013625030ba8dba906f756967f9e9ca394464a"
        assertEquals(expected, GitBlobHasher.sha1(bytes))
    }

    @Test
    fun `streaming sha1 matches byte array sha1 for binary data`() {
        val binary = ByteArray(4096) { (it * 31 and 0xFF).toByte() }
        val expected = GitBlobHasher.sha1(binary)
        val streamed = GitBlobHasher.sha1(ByteArrayInputStream(binary), binary.size.toLong())
        assertEquals(expected, streamed)
    }
}
