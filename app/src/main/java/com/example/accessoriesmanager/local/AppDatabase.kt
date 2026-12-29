package com.example.accessoriesmanager.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.accessoriesmanager.local.converter.Converters
import com.example.accessoriesmanager.local.dao.AccessoryDao
import com.example.accessoriesmanager.local.dao.CutoffDao
import com.example.accessoriesmanager.local.dao.HeadquarterDao
import com.example.accessoriesmanager.local.dao.InstallationDao
import com.example.accessoriesmanager.local.dao.PendingOperationDao
import com.example.accessoriesmanager.local.dao.VehicleDao
import com.example.accessoriesmanager.local.entity.AccessoryEntity
import com.example.accessoriesmanager.local.entity.CutoffEntity
import com.example.accessoriesmanager.local.entity.HeadquarterEntity
import com.example.accessoriesmanager.local.entity.InstallationEntity
import com.example.accessoriesmanager.local.entity.PendingOperationEntity
import com.example.accessoriesmanager.local.entity.VehicleEntity

@Database(
    entities = [
        AccessoryEntity::class,
        VehicleEntity::class,
        HeadquarterEntity::class,
        InstallationEntity::class,
        PendingOperationEntity::class,
        CutoffEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accessoryDao(): AccessoryDao
    abstract fun vehicleDao(): VehicleDao
    abstract fun headquarterDao(): HeadquarterDao
    abstract fun installationDao(): InstallationDao
    abstract fun pendingOperationDao(): PendingOperationDao
    abstract fun cutoffDao(): CutoffDao

    companion object {
        /**
         * Agrega el filtro de vehículos de cada sede. Es una migración y no un borrado de la base
         * porque ahí están los cambios que todavía no se han subido (pending_operations).
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE headquarters ADD COLUMN vehiclePrefixes TEXT")
            }
        }

        /** Agrega los cortes, que antes se guardaban fuera de la base. No toca las demás tablas. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cutoffs` (`id` TEXT NOT NULL, " +
                        "`fromDay` INTEGER NOT NULL, `toDay` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        /** Agrega las marcas de cada accesorio. Los que ya existen quedan en null: sirven para todas. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accessories ADD COLUMN vehiclePrefixes TEXT")
            }
        }
    }
}
