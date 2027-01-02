package com.dculus.tepal.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** A database exactly as version 1 made it, built from the exported schema. */
    private fun createVersion1() {
        val schema = JSONObject(File("schemas/com.dculus.tepal.core.data.TepalDatabase/1.json").readText())
            .getJSONObject("database")
        val file = context.getDatabasePath(NAME).also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                fun sql(text: String) = db.execSQL(text.replace("\${TABLE_NAME}", entity.getString("tableName")))
                sql(entity.getString("createSql"))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) sql(indices.getJSONObject(j).getString("createSql"))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO empty_album VALUES ('external_primary', 'Pictures/Trip/', 5)")
            db.execSQL("INSERT INTO transfer (id, kind) VALUES (7, 'MOVE')")
            db.version = 1
        }
    }

    @Test
    fun `version 1 is upgraded without losing the journal or new albums, and can hold what later versions add`() = runBlocking {
        createVersion1()

        // Room checks every table against the entities when it opens a migrated database.
        val database = Room.databaseBuilder(context, TepalDatabase::class.java, NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(listOf("Pictures/Trip/"), database.emptyAlbums().albums().first().map { it.relativePath })
            assertEquals(listOf(7L), database.journal().transfers().map { it.id })
            val dates = listOf(PhotoDate(1, 10, 1_000), PhotoDate(2, 20, null))
            database.photoDates().save(dates)
            database.photoDates().save(listOf(PhotoDate(1, 11, 2_000)))
            assertEquals(
                listOf(PhotoDate(1, 11, 2_000), PhotoDate(2, 20, null)),
                database.photoDates().all().sortedBy { it.id },
            )
            val prints = listOf(PhotoPrint(1, 10, -1, 5, 0xFFFFFF), PhotoPrint(2, 20, null, null, 0))
            database.photoPrints().save(prints)
            assertEquals(prints, database.photoPrints().all().sortedBy { it.id })
            val spots = listOf(PhotoSpot(1, 10, 10.0889, 77.0595), PhotoSpot(2, 20, null, null))
            database.photoSpots().save(spots)
            database.photoSpots().remove(listOf(2))
            assertEquals(spots.take(1), database.photoSpots().all())
            val faces = database.faces()
            faces.savePerson(FacePerson(3, "Anna"))
            assertEquals(3L, faces.lastPersonId())
            faces.savePhotos(listOf(FacePhoto(1, 10, 100, "external_primary", 1)))
            faces.addFace(Face(0, 1, 0f, 0f, 0.5f, 0.5f, 0.9f, 20f, true, ByteArray(4), 3, true))
            faces.addNotInPhoto(listOf(NotInPhoto(3, 2)))
            faces.addNotSame(listOf(NotSame(3, 4)))
            faces.saveLinks(listOf(FaceLink(3, 4, 0.4f)))
            assertEquals(listOf(1L), faces.photosOf(3))
            val choices = listOf(SwipeChoice(2, true, 10, "external_primary"), SwipeChoice(1, false, 20, "1234-abcd"))
            database.swipeChoices().save(choices)
            assertEquals(choices, database.swipeChoices().choices().first())
            val meanings = database.photoMeanings()
            meanings.save(listOf(PhotoMeaning(1, 10, "sd", 1, ByteArray(4)), PhotoMeaning(2, 20, "sd", 1, null), PhotoMeaning(3, 30, "sd", 2, null)))
            assertEquals(listOf(1L, 2L), meanings.some(listOf(1, 2, 3), model = 1).map { it.id }.sorted())
        } finally {
            database.close()
        }
    }

    private companion object {
        const val NAME = "migration.db"
    }
}
