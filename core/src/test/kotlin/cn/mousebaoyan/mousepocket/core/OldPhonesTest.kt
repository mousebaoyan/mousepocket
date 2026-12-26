package cn.mousebaoyan.mousepocket.core

import java.io.DataInputStream
import java.io.File
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants.START_ELEMENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * This module is built against a computer's Java, which has more than the phones do: `removeLast()` of a list came with Android 15, and in 0.2.0 and
 * 0.3.0 every thread ended the app on those before it. Lint sees to the same in `app`.
 */
class OldPhonesTest {
    /** The oldest the app is installed on, minSdk in app/build.gradle.kts. */
    private val oldest = Regex("minSdk = (\\d+)").find(File("../app/build.gradle.kts").readText())!!.groupValues[1].toInt()

    /** What Android has of Java, by class: since when, what it is made of, and what it has itself, as the SDK lists it. */
    private class Known(val since: Int, val parents: MutableMap<String, Int> = mutableMapOf(), val members: MutableMap<String, Int> = mutableMapOf())

    private val android: Map<String, Known> = buildMap {
        val list = File(System.getenv("ANDROID_HOME"), "platforms").walk().filter { it.name == "api-versions.xml" }.maxBy { it.path }
        val xml = XMLInputFactory.newInstance().createXMLStreamReader(list.inputStream().buffered())
        var known: Known? = null
        while (xml.hasNext()) if (xml.next() == START_ELEMENT && xml.localName != "api") {
            val name = xml.getAttributeValue(null, "name")
            val since = xml.getAttributeValue(null, "since")?.substringBefore('.')?.toInt() ?: known?.since ?: 1
            when (xml.localName) {
                "class" -> known = Known(since).also { put(name, it) }
                "extends", "implements" -> known!!.parents[name] = since
                "method", "field" -> known!!.members[name] = since
            }
        }
    }

    /** A compiled class: what it is made of, what it has itself, and all it refers to, a member with its types, or null for a class alone. */
    private class Ours(val name: String, val parents: List<String>, val members: Set<String>, val refers: List<Pair<String, String?>>)

    private fun read(file: File): Ours = DataInputStream(file.inputStream().buffered()).use { code ->
        code.skipBytes(8)
        val words = HashMap<Int, String>()
        val pairs = HashMap<Int, Pair<Int, Int>>()
        val used = mutableListOf<Pair<Int, Int>>()
        val types = HashMap<Int, Int>()
        var at = 1
        val size = code.readUnsignedShort()
        while (at < size) {
            when (val kind = code.readUnsignedByte()) {
                1 -> words[at] = code.readUTF()
                7 -> types[at] = code.readUnsignedShort()
                9, 10, 11 -> used += code.readUnsignedShort() to code.readUnsignedShort()
                12 -> pairs[at] = code.readUnsignedShort() to code.readUnsignedShort()
                8, 16, 19, 20 -> code.skipBytes(2)
                15 -> code.skipBytes(3)
                5, 6 -> { code.skipBytes(8); at++ }
                else -> code.skipBytes(4).also { check(kind in listOf(3, 4, 17, 18)) }
            }
            at++
        }
        fun named(name: Int, of: Int) = words[name] + words[of]!!.takeIf { it.startsWith("(") }.orEmpty()
        fun type(at: Int) = words[types[at]]!!
        code.skipBytes(2)
        val name = type(code.readUnsignedShort())
        val parents = listOf(type(code.readUnsignedShort())) + List(code.readUnsignedShort()) { type(code.readUnsignedShort()) }
        val members = List(2) {
            List(code.readUnsignedShort()) {
                code.skipBytes(2)
                named(code.readUnsignedShort(), code.readUnsignedShort()).also { repeat(code.readUnsignedShort()) { code.skipBytes(2); code.skipBytes(code.readInt()) } }
            }
        }.flatten().toSet()
        Ours(name, parents, members, types.keys.map { type(it) to null } + used.map { (type, member) -> type(type) to pairs[member]!!.let { (name, of) -> named(name, of) } })
    }

    private val ours = File("build/classes/kotlin/main").walk().filter { it.extension == "class" }.map(::read).associateBy { it.name }

    /** Since when the phones have [member] in [type]; null where they don't, or it is a library's. What makes one isn't passed on to those made of it. */
    private fun since(type: String, member: String): Int? {
        ours[type]?.let { own -> return if (member in own.members) 0 else own.parents.mapNotNull { since(it, member) }.minOrNull() }
        val known = android[type] ?: return null
        val passed = if (member.startsWith("<init>")) emptyList() else known.parents.mapNotNull { (parent, from) -> since(parent, member)?.let { maxOf(it, from) } }
        return (passed + listOfNotNull(known.members[member])).minOrNull()?.let { maxOf(it, known.since) }
    }

    @Test
    fun `nothing is used that the oldest phones don't have`() {
        val all = ours.values.flatMap { one -> one.refers.map { (type, member) -> Triple(one.name.substringAfterLast('/'), type.trimStart('[').removePrefix("L").removeSuffix(";"), member) } }
        assertTrue(all.count { (_, type) -> type.startsWith("java") } > 1000)
        // Written anew for older phones as the app is packed; and what a StringBuilder has of a parent that isn't public, which the list leaves out.
        val fine = listOf("java/lang/invoke/LambdaMetafactory", "java/lang/invoke/StringConcatFactory", "java/lang/StringBuilder.indexOf(")
        val missing = all.mapNotNull { (from, type, member) ->
            val since = if (member == null) android[type]?.since else since(type, member)
            // Of one of ours that isn't found in Java either, it is a library's.
            if (if (type.startsWith("java")) (since ?: Int.MAX_VALUE) > oldest else since != null && since > oldest) "$from: $type${member?.let { ".$it" }.orEmpty()}" else null
        }.distinct()
        assertEquals(emptyList<String>(), missing.filter { one -> fine.none { it in one } })
    }
}
