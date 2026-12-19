package dev.cairn.agent.domains.departure

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

enum class DepartureContext { GRAVEL, WORK, FAMILY, GENERAL }

/** Plan de départ avec jalons vocaux T-60, T-30, T-10. */
@Entity(tableName = "departure_plans")
data class DeparturePlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    @ColumnInfo(name = "context_type") val contextType: DepartureContext,
    @ColumnInfo(name = "departure_time_millis") val departureTimeMillis: Long,
    @ColumnInfo(name = "wake_offset_min") val wakeOffsetMin: Int = 60,
    @ColumnInfo(name = "prep_offset_min") val prepOffsetMin: Int = 30,
    @ColumnInfo(name = "final_offset_min") val finalOffsetMin: Int = 10,
    @ColumnInfo(name = "checklist_csv") val checklistCsv: String,
    val active: Boolean = true,
)

@Dao
interface DeparturePlanDao {
    @Insert
    suspend fun insert(plan: DeparturePlanEntity): Long

    @Query("SELECT * FROM departure_plans WHERE active = 1 ORDER BY departure_time_millis ASC")
    fun observeActive(): Flow<List<DeparturePlanEntity>>

    @Query("SELECT * FROM departure_plans WHERE active = 1 ORDER BY departure_time_millis ASC")
    suspend fun active(): List<DeparturePlanEntity>

    @Query("SELECT * FROM departure_plans WHERE id = :id")
    suspend fun byId(id: Long): DeparturePlanEntity?

    @Query("UPDATE departure_plans SET active = :active WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean)

    @Query("UPDATE departure_plans SET checklist_csv = :csv WHERE id = :id")
    suspend fun updateChecklist(id: Long, csv: String)

    @Query("DELETE FROM departure_plans WHERE id = :id")
    suspend fun delete(id: Long)
}

/** Checklists par défaut par contexte de départ. */
object DepartureChecklists {
    fun defaults(context: DepartureContext): List<String> = when (context) {
        DepartureContext.GRAVEL -> listOf(
            "Bidons remplis",
            "GPS / Garmin chargé",
            "Kit réparation crevaison",
            "Pression pneus vérifiée",
            "Lumière arrière",
        )
        DepartureContext.WORK -> listOf(
            "Laptop chargé",
            "Badges / affaires de bureau",
            "Documents à emporter",
        )
        DepartureContext.FAMILY -> listOf(
            "Clés de la voiture",
            "Sac / affaires des enfants",
            "Penses-bêtes",
        )
        DepartureContext.GENERAL -> listOf(
            "Clés",
            "Téléphone",
            "Portefeuille",
        )
    }

    fun toCsv(items: List<String>): String = items.joinToString(",")
    fun fromCsv(csv: String): List<String> =
        csv.split(",").map { it.trim() }.filter { it.isNotBlank() }
}
