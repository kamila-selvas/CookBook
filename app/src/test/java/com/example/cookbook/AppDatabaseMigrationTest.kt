package com.example.cookbook

import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.cookbook.data.local.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class AppDatabaseMigrationTest {

    @Test
    fun migration1To2_addsNullableUsuarioIdColumnWithoutDestructiveStatements() {
        val executedSql = mutableListOf<String>()

        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        assertEquals(1, AppDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, AppDatabase.MIGRATION_1_2.endVersion)

        AppDatabase.MIGRATION_1_2.migrate(fakeDb)

        assertEquals(listOf("ALTER TABLE recipes ADD COLUMN usuario_id INTEGER"), executedSql)
        assertTrue(executedSql.none { it.contains("DROP", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("DELETE", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("UPDATE", ignoreCase = true) })
    }

    @Test
    fun migration2To3_addsNullableDuracionSegundosColumnWithoutDestructiveStatements() {
        val executedSql = mutableListOf<String>()

        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        assertEquals(2, AppDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, AppDatabase.MIGRATION_2_3.endVersion)

        AppDatabase.MIGRATION_2_3.migrate(fakeDb)

        assertEquals(listOf("ALTER TABLE recipes ADD COLUMN duracion_segundos INTEGER"), executedSql)
        assertTrue(executedSql.none { it.contains("DROP", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("DELETE", ignoreCase = true) })
        assertFalse(executedSql.any { it.contains("UPDATE", ignoreCase = true) })
    }
}
