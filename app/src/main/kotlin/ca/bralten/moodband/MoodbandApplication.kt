package ca.bralten.moodband

import android.app.Application
import ca.bralten.moodband.data.exchange.ObserverSyncManager
import ca.bralten.moodband.data.health.HealthConnectSleepRepository
import ca.bralten.moodband.data.local.MoodbandDatabase
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.data.repository.MedicationRepository
import ca.bralten.moodband.data.repository.MoodLogRepository
import ca.bralten.moodband.data.repository.ObserverLogRepository
import ca.bralten.moodband.export.CsvReportGenerator
import ca.bralten.moodband.export.HealthConnectSleepDebugExporter
import ca.bralten.moodband.export.PdfReportGenerator
import ca.bralten.moodband.notifications.ReminderConstants
import ca.bralten.moodband.notifications.ReminderScheduler
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val clock: Clock = Clock.systemDefaultZone()
    val database: MoodbandDatabase = MoodbandDatabase.create(application)
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(application)
    val medicationRepository: MedicationRepository = MedicationRepository(database.medicationMasterDao())
    val moodLogRepository: MoodLogRepository = MoodLogRepository(database.dailyLogDao(), clock)
    val observerLogRepository: ObserverLogRepository = ObserverLogRepository(database.observerLogDao(), clock)
    val observerSyncManager: ObserverSyncManager = ObserverSyncManager(application, observerLogRepository, clock)
    val healthConnectRepository: HealthConnectSleepRepository = HealthConnectSleepRepository(application)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(application)
    val pdfReportGenerator: PdfReportGenerator = PdfReportGenerator(application, clock)
    val csvReportGenerator: CsvReportGenerator = CsvReportGenerator(application)
    val healthConnectSleepDebugExporter: HealthConnectSleepDebugExporter =
        HealthConnectSleepDebugExporter(application, clock)
}

class MoodbandApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderConstants.createNotificationChannels(this)
        appScope.launch {
            val hasExistingData =
                container.database.dailyLogDao().countEntries() > 0 ||
                    container.database.medicationMasterDao().countMedications() > 0
            container.preferencesRepository.ensureIdentityInitialized(hasExistingUserData = hasExistingData)
            val prefs = container.preferencesRepository.preferences.first()
            container.reminderScheduler.syncSchedules(prefs)
        }
    }
}
