package com.cinebarmix.ratings

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "ratings", primaryKeys = ["titleKey", "source"])
internal data class RatingRow(
    val titleKey: String,
    val source: Source,
    val externalId: String,
    val score: Double,
    val votes: Long?,
    val updatedAt: Long, val asOf: String? = null
)

@Dao
internal interface RatingDao {
    @Query("SELECT * FROM ratings WHERE titleKey IN (:keys)")
    suspend fun read(keys: List<String>): List<RatingRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(rows: List<RatingRow>)
}

@Database(entities = [RatingRow::class], version = 1, exportSchema = false)
internal abstract class RatingDatabase : RoomDatabase() {
    abstract fun ratings(): RatingDao
}

class RoomStore private constructor(private val dao: RatingDao) : RatingStore {
    override suspend fun read(keys: List<String>): List<Rating> =
        // Keep IN queries below SQLite's 999-parameter limit on older TVs.
        keys.distinct().chunked(900).flatMap { batch ->
            dao.read(batch).map { row ->
                Rating(row.titleKey, row.source, row.externalId, row.score, row.votes, row.updatedAt, row.asOf)
            }
        }

    override suspend fun save(ratings: List<Rating>) {
        if (ratings.isEmpty()) return
        dao.save(ratings.map {
            RatingRow(it.key, it.source, it.externalId, it.score, it.votes, it.updatedAt, it.asOf)
        })
    }

    companion object {
        @Volatile private var instance: RoomStore? = null

        fun create(context: Context): RatingStore = instance ?: synchronized(this) {
            instance ?: RoomStore(
                Room.databaseBuilder(context.applicationContext, RatingDatabase::class.java, "ratings.db")
                    .build().ratings()
            ).also { instance = it }
        }
    }
}
