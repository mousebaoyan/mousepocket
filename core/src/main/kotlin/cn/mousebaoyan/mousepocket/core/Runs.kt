package cn.mousebaoyan.mousepocket.core

/** [posts] with those that follow each other in one thread together. */
fun runsOf(posts: List<UserPost>): List<List<UserPost>> = posts.fold(mutableListOf<MutableList<UserPost>>()) { runs, post ->
    if (runs.lastOrNull()?.last()?.thread?.id == post.thread.id) runs.last() += post else runs += mutableListOf(post)
    runs
}
