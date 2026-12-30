package com.dculus.tepal.core.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds the dates Tepal reads from photos itself. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `photo_date` (`id` INTEGER NOT NULL, " +
                "`modifiedAtSeconds` INTEGER NOT NULL, `takenAtMillis` INTEGER, PRIMARY KEY(`id`))",
        )
    }
}
