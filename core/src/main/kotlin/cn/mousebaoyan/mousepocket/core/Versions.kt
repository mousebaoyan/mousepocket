package cn.mousebaoyan.mousepocket.core

private val TAG = Regex("""refs/tags/v(\d{1,4})\.(\d{1,4})\.(\d{1,4})$""", RegexOption.MULTILINE)

/** The newest version among [refs], a git server's list of what a repository has. */
fun newestVersion(refs: String): String? = TAG.findAll(refs)
    .map { tag -> tag.destructured.toList().map(String::toInt) }
    .maxWithOrNull(compareBy({ it[0] }, { it[1] }, { it[2] }))
    ?.joinToString(".")
