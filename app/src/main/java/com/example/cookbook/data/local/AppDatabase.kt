package com.example.cookbook.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [RecipeEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recipeDao(): RecipeDao

    companion object {
        /**
         * Migración explícita de versión 1 a 2: agrega la columna nullable usuario_id
         * conservando todas las recetas locales existentes con usuario_id = NULL.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN usuario_id INTEGER")
            }
        }

        /**
         * Migración explícita de versión 2 a 3: agrega la columna nullable duracion_segundos
         * (INTEGER / Long) para guardar duraciones exactas en segundos sin perder recetas previas.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN duracion_segundos INTEGER")
            }
        }
    }
}
