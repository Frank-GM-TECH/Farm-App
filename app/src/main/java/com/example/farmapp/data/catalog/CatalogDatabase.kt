package com.example.farmapp.data.catalog

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.example.farmapp.data.address.AddressDao
import com.example.farmapp.data.address.AddressEntity

@Database(
    entities = [CatalogProductEntity::class, AddressEntity::class],
    version = 4, // HU06: vencimiento opcional
    exportSchema = false
)
abstract class CatalogDatabase : RoomDatabase() {

    abstract fun catalogProductDao(): CatalogProductDao
    abstract fun addressDao(): AddressDao // Acceso a la libreta de direcciones

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE catalog_products ADD COLUMN expirationDate TEXT")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(
                db: SupportSQLiteDatabase
            ) {
                db.execSQL(
                    """
                    ALTER TABLE catalog_products
                    ADD COLUMN active INTEGER
                    NOT NULL DEFAULT 1
                    """.trimIndent()
                )
            }
        }
        
        // Migración para la tabla de Direcciones del Checkout Inteligente
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `addresses` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, 
                        `alias` TEXT NOT NULL, 
                        `streetAddress` TEXT NOT NULL, 
                        `referenceNotes` TEXT, 
                        `latitude` REAL NOT NULL, 
                        `longitude` REAL NOT NULL, 
                        `isDefault` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }
    }
}