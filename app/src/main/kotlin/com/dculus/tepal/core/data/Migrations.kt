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

/** Adds face groups: what the models found, and apart from it what the person said about it. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `face_photo` (`id` INTEGER NOT NULL, `modifiedAtSeconds` INTEGER " +
                "NOT NULL, `sizeBytes` INTEGER NOT NULL, `volume` TEXT NOT NULL, `model` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `face` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`photoId` INTEGER NOT NULL, `left` REAL NOT NULL, `top` REAL NOT NULL, `right` REAL NOT " +
                "NULL, `bottom` REAL NOT NULL, `score` REAL NOT NULL, `quality` REAL NOT NULL, `good` INTEGER " +
                "NOT NULL, `print` BLOB NOT NULL, `personId` INTEGER, `placed` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_face_photoId` ON `face` (`photoId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_face_personId` ON `face` (`personId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `face_link` (`low` INTEGER NOT NULL, `high` INTEGER NOT NULL, " +
                "`likeness` REAL NOT NULL, PRIMARY KEY(`low`, `high`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `person` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` " +
                "TEXT, `hidden` INTEGER NOT NULL, `mainPhotoId` INTEGER)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `not_in_photo` (`personId` INTEGER NOT NULL, `photoId` INTEGER " +
                "NOT NULL, PRIMARY KEY(`personId`, `photoId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `not_same` (`low` INTEGER NOT NULL, `high` INTEGER NOT NULL, " +
                "PRIMARY KEY(`low`, `high`))",
        )
    }
}

/** Adds the choices of Swipe to clean, and what search by description knows about each photo. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `swipe_choice` (`id` INTEGER NOT NULL, `keep` INTEGER NOT NULL, " +
                "`atMillis` INTEGER NOT NULL, `volume` TEXT NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `photo_meaning` (`id` INTEGER NOT NULL, `modifiedAtSeconds` INTEGER " +
                "NOT NULL, `volume` TEXT NOT NULL, `model` INTEGER NOT NULL, `meaning` BLOB, PRIMARY KEY(`id`))",
        )
    }
}
