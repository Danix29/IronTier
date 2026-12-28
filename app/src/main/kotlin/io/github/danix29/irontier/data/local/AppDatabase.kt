package io.github.danix29.irontier.data.local

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schemas are exported to app/schemas. Any change needs a new version and a [androidx.room.migration.Migration];
 * destructive fallback is never enabled, because this is the only copy of the user's data.
 */
@Database(
    entities = [
        ExerciseEntity::class,
        MobilityDrillEntity::class,
        CheckInEntity::class,
        WorkoutSessionEntity::class,
        SessionExerciseEntity::class,
        PerformedSetEntity::class,
        RoutineEntity::class,
        RoutineExerciseEntity::class,
    ],
    version = 2,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // Plan and title of each session.
    ],
)
@TypeConverters(Converters::class)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun mobility(): MobilityDao
    abstract fun routines(): RoutineDao
    abstract fun workouts(): WorkoutDao
    abstract fun checkIns(): CheckInDao

    /** Fills the catalog in the same transaction that creates the tables. */
    object SeedOnCreate : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) = CatalogSeeder.seed(db)
    }

    companion object {
        const val FILE_NAME = "irontier.db"
    }
}
