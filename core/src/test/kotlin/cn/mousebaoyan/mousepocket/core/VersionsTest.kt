package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VersionsTest {
    @Test
    fun `the newest version is told by its numbers, out of what a git server lists`() {
        val id = "044a1d9c5b0e4d1f8a3b7c6d5e4f3a2b1c0d9e8f"
        val refs = "001e# service=git-upload-pack\n0000014a$id HEAD\u0000multi_ack symref=HEAD:refs/heads/main\n" +
            listOf("heads/main", "tags/v0.1.9", "tags/v0.1.10", "tags/v0.1.10^{}", "tags/v0.1.2", "tags/v0.1.11-rc1", "tags/v20261225.0.0", "tags/latest").joinToString("") { "003d$id refs/$it\n" } + "0000"
        assertEquals("0.1.10", newestVersion(refs))
        assertNull(newestVersion("<!DOCTYPE html>"))
    }
}
