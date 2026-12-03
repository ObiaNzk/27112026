package ar.edu.anden.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ar.edu.anden.domain.Robot

class FleetStore(context: Context) : SQLiteOpenHelper(context, "anden.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE fleet(id TEXT PRIMARY KEY, sector TEXT NOT NULL, battery INTEGER NOT NULL)")
        db.execSQL("INSERT INTO fleet VALUES ('DEMO-01','Taller (muestra)',68)")
        createInspections(db)
    }

    // Versión 2: las inspecciones van en su propia tabla para que replace() (que vacía fleet) no las borre.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createInspections(db)
    }

    private fun createInspections(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS inspections(id TEXT PRIMARY KEY)")
    }

    /** Idempotente: el id es la clave primaria y un segundo insert se ignora. */
    fun markInspected(id: String) {
        val values = ContentValues().apply { put("id", id) }
        writableDatabase.insertWithOnConflict("inspections", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun inspectedIds(): Set<String> = readableDatabase.rawQuery("SELECT id FROM inspections", null).use { cursor ->
        buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }

    fun read(): List<Robot> = readableDatabase.rawQuery(
        "SELECT id,sector,battery FROM fleet ORDER BY id", null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(Robot(cursor.getString(0), cursor.getString(1), cursor.getInt(2)))
        }
    }

    fun replace(rows: List<Robot>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("fleet", null, null)
            rows.forEach { robot ->
                val values = ContentValues().apply {
                    put("id", robot.id)
                    put("sector", robot.sector)
                    put("battery", robot.battery)
                }
                db.insertOrThrow("fleet", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
