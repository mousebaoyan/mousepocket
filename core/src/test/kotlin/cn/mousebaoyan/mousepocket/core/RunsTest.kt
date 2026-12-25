package cn.mousebaoyan.mousepocket.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RunsTest {
    @Test
    fun `replies in a row in one thread go together, later ones there apart`() {
        val posts = listOf(1, 1, 2, 1).mapIndexed { i, thread -> UserPost(i, i + 2, ThreadRef(thread, "帖子 $thread"), created_at = 0) }
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3)), runsOf(posts).map { run -> run.map { it.id } })
    }
}
