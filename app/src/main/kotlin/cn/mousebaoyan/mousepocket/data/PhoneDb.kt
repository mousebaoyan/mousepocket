package cn.mousebaoyan.mousepocket.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDoneException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction

class PhoneDb(context: Context) : SQLiteOpenHelper(context, "pocket.db", null, 1), Db {
    override fun onCreate(db: SQLiteDatabase) = TABLES.forEach(db::execSQL)

    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) = Unit

    override fun <T> transaction(work: () -> T): T = writableDatabase.transaction { work() }

    override fun run(sql: String, vararg with: Any?): Int = writableDatabase.compileStatement(sql).use { statement ->
        with.forEachIndexed { i, value ->
            when (value) {
                null -> statement.bindNull(i + 1)
                is Number -> statement.bindLong(i + 1, value.toLong())
                else -> statement.bindString(i + 1, value as String)
            }
        }
        statement.executeUpdateDelete()
    }

    override fun <T> rows(sql: String, vararg with: String, read: (Db.Row) -> T): List<T> = readableDatabase.rawQuery(sql, with).use { cursor ->
        val row = Here(cursor)
        buildList { while (cursor.moveToNext()) add(read(row)) }
    }

    override fun text(sql: String, with: String): String? = readableDatabase.compileStatement(sql).use { statement ->
        statement.bindString(1, with)
        try {
            statement.simpleQueryForString()
        } catch (_: SQLiteDoneException) {
            null
        }
    }

    private class Here(private val cursor: Cursor) : Db.Row {
        override fun text(at: Int): String? = cursor.getString(at)
        override fun number(at: Int): Long = cursor.getLong(at)
    }
}
