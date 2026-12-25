package cn.mousebaoyan.mousepocket.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** An app that isn't named in the manifest can't be seen from Android 11 on, though everything works on an emulator without it. */
class QueriesTest {
    @Test
    fun `every other app the code looks for is named in the manifest`() {
        val app = File(File(System.getProperty("user.dir")).parentFile, "app/src/main")
        val named = Regex("""<(?:package android:name|provider android:authorities)="([^"]+)""").findAll(File(app, "AndroidManifest.xml").readText()).map { it.groupValues[1] }.toSortedSet()
        val sought = File(app, "kotlin").walk().filter { it.extension == "kt" }
            .flatMap { file -> Regex(""""(com\.[a-z0-9.]+)"""").findAll(file.readText()).map { it.groupValues[1] } }.toSortedSet()
        assertEquals(sought, named)
    }
}
