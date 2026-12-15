package com.vitalblue.vitaldaily.ui.journal

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "preparations")
data class Preparation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val form: String,
    val composition: String,
    val usualAmount: String,
    val usualUnit: String,
    val archived: Boolean = false,
)

@Entity(
    tableName = "intakes",
    foreignKeys = [ForeignKey(
        entity = Preparation::class,
        parentColumns = ["id"],
        childColumns = ["preparationId"],
    )],
    indices = [Index("preparationId", "takenAt")],
)
data class Intake(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val preparationId: Long,
    val takenAt: Long,
    val amount: String,
    val unit: String,
)

data class HistoryEntry(
    val id: Long,
    val preparationName: String,
    val takenAt: Long,
    val amount: String,
    val unit: String,
)

data class LatestIntake(val preparationId: Long, val takenAt: Long, val total: Int)

@Dao
interface JournalDao {
    @Query("SELECT * FROM preparations ORDER BY archived, name COLLATE NOCASE, id")
    fun observePreparations(): Flow<List<Preparation>>

    @Query("""
        SELECT preparationId, MAX(takenAt) AS takenAt, COUNT(*) AS total
        FROM intakes JOIN preparations ON intakes.preparationId = preparations.id
        WHERE archived = 0 GROUP BY preparationId
    """)
    fun observeLatest(): Flow<List<LatestIntake>>

    @Query("""
        SELECT intakes.id, preparations.name AS preparationName, intakes.takenAt, intakes.amount, intakes.unit
        FROM intakes JOIN preparations ON intakes.preparationId = preparations.id
        WHERE preparations.archived = 0 AND takenAt >= :start AND takenAt < :end
        ORDER BY intakes.takenAt DESC, intakes.id DESC
    """)
    fun observeDay(start: Long, end: Long): Flow<List<HistoryEntry>>

    @Query("""
        SELECT intakes.id, preparations.name AS preparationName, intakes.takenAt, intakes.amount, intakes.unit
        FROM intakes JOIN preparations ON intakes.preparationId = preparations.id
        WHERE preparationId = :preparationId
        ORDER BY intakes.takenAt DESC, intakes.id DESC
        LIMIT :limit OFFSET :offset
    """)
    fun observeHistory(preparationId: Long, limit: Int, offset: Int = 0): Flow<List<HistoryEntry>>

    @Insert
    suspend fun insertPreparation(preparation: Preparation): Long

    @Update
    suspend fun updatePreparation(preparation: Preparation)

    @Query("UPDATE preparations SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("""
        INSERT INTO intakes (preparationId, takenAt, amount, unit)
        SELECT id, :takenAt, :amount, :unit FROM preparations
        WHERE id = :id AND archived = 0
    """)
    suspend fun recordIntake(id: Long, takenAt: Long, amount: String, unit: String)

    @Query("UPDATE intakes SET takenAt = :takenAt, amount = :amount, unit = :unit WHERE id = :id")
    suspend fun updateIntake(id: Long, takenAt: Long, amount: String, unit: String)

    @Query("DELETE FROM intakes WHERE id = :id")
    suspend fun deleteIntake(id: Long)
}

@Database(entities = [Preparation::class, Intake::class], version = 1, exportSchema = true)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journal(): JournalDao
}

internal fun openJournalDatabase(
    context: Context,
    name: String = "vitaldaily.db",
): JournalDatabase {
    val directory = checkNotNull(context.getDatabasePath(name).parentFile)
    check(directory.isDirectory || directory.mkdirs() || directory.isDirectory) {
        "Could not create the journal database directory"
    }
    return Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
}
