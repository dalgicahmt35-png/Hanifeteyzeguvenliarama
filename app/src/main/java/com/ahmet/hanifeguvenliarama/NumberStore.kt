package com.ahmet.hanifeguvenliarama

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class NumberInfo(val number: String, val label: String?, val trusted: Boolean)

class NumberStore(context: Context) : SQLiteOpenHelper(context, "hanife_numbers.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE numbers (number TEXT PRIMARY KEY, label TEXT, trusted INTEGER NOT NULL DEFAULT 0, first_seen INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun find(number: String): NumberInfo? {
        readableDatabase.rawQuery("SELECT number,label,trusted FROM numbers WHERE number=?", arrayOf(normalize(number))).use { c ->
            if (!c.moveToFirst()) return null
            return NumberInfo(c.getString(0), c.getString(1), c.getInt(2) == 1)
        }
    }

    fun rememberUnknown(number: String) {
        val normalized = normalize(number)
        if (normalized.isBlank()) return
        val values = ContentValues().apply {
            put("number", normalized)
            put("label", "Daha önce arayan numara")
            put("trusted", 0)
            put("first_seen", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("numbers", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun addVerified(number: String, label: String) {
        val values = ContentValues().apply {
            put("number", normalize(number))
            put("label", label)
            put("trusted", 1)
            put("first_seen", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("numbers", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    companion object {
        fun normalize(value: String): String = value.filter { it.isDigit() }.takeLast(10)
    }
}
