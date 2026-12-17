package ca.bralten.moodband.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.bralten.moodband.domain.model.DailyLog
import ca.bralten.moodband.domain.model.DailyMedicationLog
import ca.bralten.moodband.domain.model.DoseType
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.PdfExportRange
import ca.bralten.moodband.domain.model.SleepSource
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfReportGeneratorTest {
    @Test
    fun generatesMultiPagePdfReadableByPdfRenderer() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val generator = PdfReportGenerator(context)

        val startDate = LocalDate.of(2026, 10, 1)
        val entries = (0 until 42).map { offset ->
            val date = startDate.plusDays(offset.toLong())
            val isHcWithStages = offset % 2 == 0
            val totalSleep = 390 + (offset % 120)
            val deepSleep = if (isHcWithStages) 75 + (offset % 25) else null
            val remSleep = if (isHcWithStages) 85 + (offset % 20) else null
            val lightSleep = if (isHcWithStages) (totalSleep - (deepSleep ?: 0) - (remSleep ?: 0)).coerceAtLeast(0) else null
            DailyLog(
                date = date,
                baselineMood = 45 + (offset % 25),
                transientHigh = if (offset % 3 == 0) 78 else null,
                transientLow = if (offset % 4 == 0) 32 else null,
                dailyNote = "Detailed clinical context note for day $offset with enough length to wrap across lines cleanly.",
                sleepMinutes = totalSleep,
                sleepSource = if (isHcWithStages) SleepSource.HEALTH_CONNECT else SleepSource.MANUAL,
                sleepNote = if (offset % 2 == 0) "Woke briefly at 3am" else "",
                sleepRemMinutes = remSleep,
                sleepLightMinutes = lightSleep,
                sleepDeepMinutes = deepSleep,
                medicationLogs = listOf(
                    DailyMedicationLog(
                        entryDate = date,
                        masterMedicationId = 1L,
                        medicationNameSnapshot = "Lithium",
                        unitSnapshot = "mg",
                        doseType = DoseType.SCHEDULED,
                        taken = true,
                        totalDose = 900.0,
                        prnDoseCount = 0,
                        timingNote = "BID",
                    ),
                ),
                indicatorScores = buildMap {
                    if (offset % 2 == 0) put(OrthogonalIndicator.RACING_CROWDED_THOUGHTS, 2)
                    if (offset % 4 == 0) put(OrthogonalIndicator.IMPULSIVITY, 2)
                    if (offset % 2 == 0) put(OrthogonalIndicator.TRAPPED_PANICKED, 2)
                    if (offset % 3 == 0) put(OrthogonalIndicator.SPIRALING_RUMINATION, 2)
                    if (offset % 5 == 0) put(OrthogonalIndicator.PHYSICAL_FATIGUE, 1)
                },
            )
        }

        val result = generator.generateReport(
            range = PdfExportRange.AllTime,
            entries = entries,
            includeSleep = true,
            activeIndicators = listOf(
                OrthogonalIndicator.RACING_CROWDED_THOUGHTS,
                OrthogonalIndicator.IMPULSIVITY,
                OrthogonalIndicator.TRAPPED_PANICKED,
                OrthogonalIndicator.SPIRALING_RUMINATION,
                OrthogonalIndicator.PHYSICAL_FATIGUE,
            ),
        )

        assertTrue(result.file.exists())
        assertTrue(result.pageCount >= 2)
        val headerBytes = result.file.inputStream().use { stream ->
            ByteArray(5).also { stream.read(it) }
        }
        assertEquals("%PDF-", String(headerBytes))

        ParcelFileDescriptor.open(result.file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                assertTrue(renderer.pageCount >= 2)
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    assertTrue(bitmap.width > 0 && bitmap.height > 0)
                    bitmap.recycle()
                }
            }
        }
    }
}
