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

/** Adds what Clean up and place names remember about each photo. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `photo_print` (`id` INTEGER NOT NULL, " +
                "`modifiedAtSeconds` INTEGER NOT NULL, `across` INTEGER, `down` INTEGER, " +
                "`colour` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `photo_spot` (`id` INTEGER NOT NULL, " +
                "`modifiedAtSeconds` INTEGER NOT NULL, `latitude` REAL, `longitude` REAL, PRIMARY KEY(`id`))",
        )
    }
}
