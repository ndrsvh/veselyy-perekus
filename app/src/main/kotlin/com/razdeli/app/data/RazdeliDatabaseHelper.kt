package com.razdeli.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.razdeli.domain.crdt.GroupEvent
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

data class LocalProfile(
    val memberId: String,
    val displayName: String,
    val avatarColorHex: String,
    val privateKeyDer: ByteArray,
    val publicKeyDer: ByteArray,
)

data class StoredGroup(
    val groupId: String,
    val groupKey: ByteArray,
    val lastOpenedAtMs: Long,
)

class RazdeliDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE local_profile (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                member_id TEXT NOT NULL,
                display_name TEXT NOT NULL,
                avatar_color TEXT NOT NULL,
                private_key BLOB NOT NULL,
                public_key BLOB NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE groups (
                group_id TEXT PRIMARY KEY,
                group_key BLOB NOT NULL,
                last_opened_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE event_log (
                event_id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                hlc_time INTEGER NOT NULL,
                hlc_counter INTEGER NOT NULL,
                hlc_node TEXT NOT NULL,
                event_cbor BLOB NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_event_log_group ON event_log (group_id, hlc_time, hlc_counter)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun loadProfile(): LocalProfile? {
        readableDatabase.rawQuery(
            "SELECT member_id, display_name, avatar_color, private_key, public_key FROM local_profile WHERE id = 1",
            null,
        ).use { c ->
            if (!c.moveToFirst()) return null
            return LocalProfile(
                memberId = c.getString(0),
                displayName = c.getString(1),
                avatarColorHex = c.getString(2),
                privateKeyDer = c.getBlob(3),
                publicKeyDer = c.getBlob(4),
            )
        }
    }

    fun saveProfile(profile: LocalProfile) {
        val cv = ContentValues().apply {
            put("id", 1)
            put("member_id", profile.memberId)
            put("display_name", profile.displayName)
            put("avatar_color", profile.avatarColorHex)
            put("private_key", profile.privateKeyDer)
            put("public_key", profile.publicKeyDer)
        }
        writableDatabase.insertWithOnConflict("local_profile", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadGroups(): List<StoredGroup> {
        val out = mutableListOf<StoredGroup>()
        readableDatabase.rawQuery(
            "SELECT group_id, group_key, last_opened_at FROM groups ORDER BY last_opened_at DESC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += StoredGroup(
                    groupId = c.getString(0),
                    groupKey = c.getBlob(1),
                    lastOpenedAtMs = c.getLong(2),
                )
            }
        }
        return out
    }

    fun upsertGroup(group: StoredGroup) {
        val cv = ContentValues().apply {
            put("group_id", group.groupId)
            put("group_key", group.groupKey)
            put("last_opened_at", group.lastOpenedAtMs)
        }
        writableDatabase.insertWithOnConflict("groups", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteGroup(groupId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("event_log", "group_id = ?", arrayOf(groupId))
            db.delete("groups", "group_id = ?", arrayOf(groupId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun loadEvents(groupId: String): List<GroupEvent> {
        val out = mutableListOf<GroupEvent>()
        readableDatabase.rawQuery(
            "SELECT event_cbor FROM event_log WHERE group_id = ? ORDER BY hlc_time ASC, hlc_counter ASC",
            arrayOf(groupId),
        ).use { c ->
            while (c.moveToNext()) {
                val blob = c.getBlob(0)
                runCatching { Cbor.Default.decodeFromByteArray<GroupEvent>(blob) }
                    .onSuccess { out += it }
            }
        }
        return out
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun insertEvents(events: Collection<GroupEvent>): List<GroupEvent> {
        if (events.isEmpty()) return emptyList()
        val inserted = mutableListOf<GroupEvent>()
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (event in events) {
                val cv = ContentValues().apply {
                    put("event_id", event.eventId)
                    put("group_id", event.groupId)
                    put("hlc_time", event.hlc.wallTimeMs)
                    put("hlc_counter", event.hlc.counter)
                    put("hlc_node", event.hlc.nodeId)
                    put("event_cbor", Cbor.Default.encodeToByteArray(event))
                }
                val rowId = db.insertWithOnConflict("event_log", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                if (rowId != -1L) {
                    inserted += event
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return inserted
    }

    companion object {
        private const val DB_NAME = "razdeli.db"
        private const val DB_VERSION = 1
    }
}
