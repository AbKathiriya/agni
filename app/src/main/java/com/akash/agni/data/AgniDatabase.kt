package com.akash.agni.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Food::class, FoodLog::class, SavedMeal::class, SavedMealItem::class,
        WorkoutSession::class, SetLog::class, Measurement::class, JournalEntry::class,
        XpEvent::class, Reward::class, ExerciseMedia::class, DayRecord::class, CoachAlert::class, PainReport::class,
        RecipeItem::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class AgniDatabase : RoomDatabase() {
    abstract fun foods(): FoodDao
    abstract fun foodLogs(): FoodLogDao
    abstract fun savedMeals(): SavedMealDao
    abstract fun workouts(): WorkoutDao
    abstract fun measurements(): MeasurementDao
    abstract fun dayRecords(): DayRecordDao
    abstract fun journal(): JournalDao
    abstract fun xp(): XpDao
    abstract fun rewards(): RewardDao
    abstract fun exerciseMedia(): ExerciseMediaDao
    abstract fun coach(): CoachDao
    abstract fun foodExtras(): FoodExtrasDao

    companion object {
        /** v2: imported workouts from Samsung Health / Health Connect. Keeps all existing data. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN source TEXT NOT NULL DEFAULT 'agni'")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN externalId TEXT")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN exerciseType INTEGER")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN steps INTEGER")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN distanceM REAL")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_sessions_externalId ON workout_sessions (externalId)")
            }
        }

        /** v3: what was true for each day, and the reps left after a set. Keeps all existing data. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS day_records (day INTEGER NOT NULL, target INTEGER NOT NULL, " +
                        "planValue TEXT NOT NULL, stepsMet INTEGER, PRIMARY KEY(day))"
                )
                db.execSQL("ALTER TABLE set_logs ADD COLUMN rir INTEGER")
            }
        }

        /** v4: the coach's alert log and the pain log. Keeps all existing data. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS coach_alerts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "at INTEGER NOT NULL DEFAULT 0, kind TEXT NOT NULL DEFAULT '', response TEXT NOT NULL DEFAULT 'NONE', " +
                        "day INTEGER NOT NULL DEFAULT 0)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS pain_reports (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "day INTEGER NOT NULL DEFAULT 0, area TEXT NOT NULL DEFAULT '', exerciseId TEXT, clearedDay INTEGER)"
                )
            }
        }

        /** v5: the ingredients of his own recipes. Keeps all existing data. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS recipe_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "foodId INTEGER NOT NULL, name TEXT NOT NULL, amount REAL NOT NULL, unit TEXT NOT NULL, " +
                        "kcal REAL NOT NULL, protein REAL NOT NULL, carbs REAL NOT NULL, fat REAL NOT NULL, " +
                        "makes REAL NOT NULL DEFAULT 1)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recipe_items_foodId ON recipe_items (foodId)")
            }
        }

        fun build(context: Context): AgniDatabase =
            Room.databaseBuilder(context, AgniDatabase::class.java, "agni.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
    }
}
