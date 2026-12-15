package probe.compat
import androidx.room.*

enum class Source { KP, IMDB }
@Entity(tableName = "ratings", primaryKeys = ["titleKey", "source"])
data class RatingRow(val titleKey: String, val source: Source, val externalId: String,
    val score: Double, val votes: Long?, val updatedAt: Long, val asOf: String?)
@Dao interface RatingDao {
    @Query("SELECT * FROM ratings WHERE titleKey IN (:keys)")
    suspend fun read(keys: List<String>): List<RatingRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(rows: List<RatingRow>)
}
@Database(entities = [RatingRow::class], version = 1, exportSchema = false)
abstract class Ratings : RoomDatabase() { abstract fun ratings(): RatingDao }
