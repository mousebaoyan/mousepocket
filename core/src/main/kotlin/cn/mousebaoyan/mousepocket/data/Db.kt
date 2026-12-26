package cn.mousebaoyan.mousepocket.data

/** SQLite, as much of it as a [Store] needs: Android's own in the app, another in tests. */
interface Db {
    /** All of it is written, or none. */
    fun <T> transaction(work: () -> T): T

    /** Gives how many rows it changed. */
    fun run(sql: String, vararg with: Any?): Int

    /** Rows of short things: Android passes rows on two megabytes at a time, and one that is larger ends the app. */
    fun <T> rows(sql: String, vararg with: String, read: (Row) -> T): List<T>

    /** The one value asked for, of any length; null where there is no such row. */
    fun text(sql: String, with: String): String?

    interface Row {
        fun text(at: Int): String?
        fun number(at: Int): Long
    }
}

/** What a [Store] keeps everything in. */
val TABLES = listOf(
    "CREATE TABLE kept (name TEXT PRIMARY KEY, mine INTEGER NOT NULL, value TEXT NOT NULL, at INTEGER NOT NULL, tag TEXT) WITHOUT ROWID",
    "CREATE TABLE outbox (id INTEGER PRIMARY KEY AUTOINCREMENT, write TEXT NOT NULL, slot TEXT UNIQUE, at INTEGER NOT NULL, error TEXT)",
)
