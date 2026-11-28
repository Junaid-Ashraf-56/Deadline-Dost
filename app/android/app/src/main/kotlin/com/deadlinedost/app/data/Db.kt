package com.deadlinedost.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Db(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "deadline_dost.db"
        const val DB_VERSION = 1
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE groups (
                group_key TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 0
            )
        """)

        db.execSQL("""
            CREATE TABLE messages (
                id INTEGER PRIMARY KEY,
                dedupe_key TEXT UNIQUE NOT NULL,
                group_key TEXT NOT NULL,
                sender TEXT NOT NULL,
                text TEXT NOT NULL,
                sent_at INTEGER NOT NULL,
                status TEXT NOT NULL DEFAULT 'PENDING',
                extraction_json TEXT
            )
        """)

        db.execSQL("""
            CREATE TABLE tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                group_key TEXT NOT NULL,
                type TEXT NOT NULL,
                course TEXT,
                title TEXT NOT NULL,
                due_at INTEGER NOT NULL,
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                confirmed INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
        """)

        db.execSQL("""
            CREATE TABLE task_events (
                id INTEGER PRIMARY KEY,
                task_id INTEGER NOT NULL,
                message_id INTEGER NOT NULL,
                action TEXT NOT NULL,
                old_due_at INTEGER,
                new_due_at INTEGER,
                created_at INTEGER NOT NULL
            )
        """)

        // Insert the manual group (always enabled, cannot be disabled)
        db.execSQL("INSERT INTO groups (group_key, name, enabled) VALUES ('manual', 'Manual', 1)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // No upgrades yet
    }
}
