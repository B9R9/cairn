package dev.cairn.agent.domains.departure

import android.content.Context
import dev.cairn.agent.shared.db.CairnDatabase

/** Seul point d'entrée pour modifier un départ : la base et les alarmes restent synchronisées. */
class ManageDepartures(context: Context, database: CairnDatabase) {
    private val dao = database.departurePlanDao()
    private val scheduler = DepartureAlarmScheduler(context)

    val remindersAreExact: Boolean get() = scheduler.canScheduleExact()

    /** Enregistre le départ et programme ses jalons encore à venir. */
    suspend fun create(plan: DeparturePlanEntity): DeparturePlanEntity {
        val saved = plan.copy(id = dao.insert(plan))
        scheduler.schedule(saved)
        return saved
    }

    /** Enregistre toutes les valeurs de [plan] et reprogramme ses alarmes. */
    suspend fun update(plan: DeparturePlanEntity) {
        dao.update(plan)
        scheduler.cancel(plan)
        scheduler.schedule(plan)
    }

    suspend fun cancel(plan: DeparturePlanEntity) {
        scheduler.cancel(plan)
        dao.setActive(plan.id, false)
    }

    suspend fun setChecked(planId: Long, label: String, checked: Boolean) {
        val plan = dao.byId(planId) ?: return
        dao.updateChecklist(planId, DepartureChecklists.setChecked(plan.checklistCsv, label, checked))
    }

    /** Android efface les alarmes au redémarrage : reprogramme les départs à venir, désactive les autres. */
    suspend fun restoreAfterBoot(now: Long = System.currentTimeMillis()) {
        for (plan in dao.active()) {
            if (plan.departureTimeMillis > now) scheduler.schedule(plan) else cancel(plan)
        }
    }
}
