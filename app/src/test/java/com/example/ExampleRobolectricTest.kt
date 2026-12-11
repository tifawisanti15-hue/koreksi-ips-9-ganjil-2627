package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AuthScreen
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.GradingStatus
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GuideAndApkScreen
import com.example.ui.theme.CerdasIpsTheme
import com.example.util.ApkExportHelper
import com.example.util.BackupHelper
import com.example.util.BackupPayload
import com.example.util.ExcelHelper
import com.example.util.PdfReportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appMetadataAndFirebaseResources_areConfigured() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val firestoreDbId = context.getString(R.string.firestore_database_id)
        assertEquals("CERDAS IPS", appName)
        assertTrue(firestoreDbId.isNotBlank())
    }

    @Test
    fun authScreen_rendersGoogleSignInButton() {
        composeTestRule.setContent {
            CerdasIpsTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("CERDAS IPS").assertIsDisplayed()
        composeTestRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun dashboardScreen_rendersTeacherIdentityAndMetrics() {
        val settings = TeacherSettings(
            teacherName = "Tifa Wisanti, S.Pd., M.Pd.",
            academicYear = "2026/2027",
            kktp = 75.0,
            kktpConfirmedByTeacher = true
        )
        val assessment = Assessment(
            id = "asm_1",
            title = "ASAS Ganjil IPS IX",
            pgKeys = List(40) { "A" },
            confirmedByTeacher = true
        )
        val students = listOf(
            Student(id = "s1", name = "Ahmad", className = "IX A", absentNumber = 1L)
        )
        val subs = listOf(
            Submission(
                assessmentId = "asm_1",
                studentId = "s1",
                studentName = "Ahmad",
                pgCorrectCount = 32L,
                essayTotalScore = 24.0,
                totalScore = 56.0,
                finalGrade = 80.0,
                gradingStatus = GradingStatus.SELESAI.name
            )
        )

        composeTestRule.setContent {
            CerdasIpsTheme {
                DashboardScreen(
                    settings = settings,
                    activeAssessment = assessment,
                    students = students,
                    submissions = subs,
                    onNavigate = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ASAS Ganjil IPS IX").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_upload_btn").assertIsDisplayed()
    }

    @Test
    fun excelHelper_csvImportAndXlsxRoundTrip_succeeds() {
        val csv = """
            No. Absen,Nama Peserta Didik,Kelas,NISN
            1,Ahmad Fauzan,IX A,0091234567
            2,Siti Rahmawati,IX A,0097654321
        """.trimIndent()
        val importedCsv = ExcelHelper.parseCsvStudents(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        assertEquals(2, importedCsv.size)
        assertEquals("Ahmad Fauzan", importedCsv[0].name)
        assertEquals(2L, importedCsv[1].absentNumber)

        val students = importedCsv.mapIndexed { idx, d ->
            Student(id = "stu_$idx", name = d.name, className = d.className, absentNumber = d.absentNumber, nisn = d.nisn)
        }
        val assessment = Assessment(id = "asm_1", title = "ASAS Ganjil IPS IX", pgKeys = List(40) { "A" })
        val submissions = listOf(
            Submission(
                assessmentId = "asm_1",
                studentId = "stu_0",
                studentName = "Ahmad Fauzan",
                pgCorrectCount = 32L,
                essayTotalScore = 24.0,
                totalScore = 56.0,
                finalGrade = 80.0,
                gradingStatus = GradingStatus.SELESAI.name
            )
        )

        val xlsxOut = ByteArrayOutputStream()
        ExcelHelper.exportRecapToXlsx(xlsxOut, assessment, students, submissions, kktp = 75.0)
        val xlsxBytes = xlsxOut.toByteArray()
        assertTrue(xlsxBytes.isNotEmpty())

        val parsedBack = ExcelHelper.parseXlsxStudents(ByteArrayInputStream(xlsxBytes))
        assertEquals(2, parsedBack.size)
        assertEquals("Ahmad Fauzan", parsedBack[0].name)
        assertEquals("IX A", parsedBack[0].className)
    }

    @Test
    fun backupHelper_jsonRoundTrip_preservesAllRecords() {
        val payload = BackupPayload(
            settings = TeacherSettings(teacherName = "Tifa Wisanti, S.Pd., M.Pd.", kktp = 78.0, kktpConfirmedByTeacher = true),
            assessments = listOf(
                Assessment(
                    id = "asm_9",
                    title = "ASAS IPS IX",
                    pgKeys = List(40) { "B" },
                    essayRubrics = ScoringEngine.defaultIpsClassIxRubrics(),
                    confirmedByTeacher = true
                )
            ),
            students = listOf(Student(id = "s1", name = "Dewi Lestari", className = "IX B", absentNumber = 4L)),
            submissions = listOf(
                Submission(
                    id = "asm_9__s1",
                    assessmentId = "asm_9",
                    studentId = "s1",
                    studentName = "Dewi Lestari",
                    pgCorrectCount = 32L,
                    essayTotalScore = 24.0,
                    totalScore = 56.0,
                    finalGrade = 80.0,
                    gradingStatus = GradingStatus.SELESAI.name
                )
            )
        )
        val json = BackupHelper.exportToJson(payload)
        val restored = BackupHelper.parseFromJson(json)
        assertEquals("Tifa Wisanti, S.Pd., M.Pd.", restored.settings?.teacherName)
        assertEquals(78.0, restored.settings?.kktp ?: 0.0, 0.001)
        assertEquals(1, restored.assessments.size)
        assertEquals(5, restored.assessments[0].essayRubrics.size)
        assertEquals("Dewi Lestari", restored.students[0].name)
        assertEquals(80.0, restored.submissions[0].finalGrade, 0.001)
    }

    @Test
    fun pdfReportHelper_createsExportFileInAppDirectory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = PdfReportHelper.createExportFile(context, "Rekap_Nilai_IPS_IX.pdf")
        assertTrue(file.parentFile?.exists() == true)
        assertEquals("Rekap_Nilai_IPS_IX.pdf", file.name)
    }

    @Test
    fun guideAndApkScreen_rendersStepsAndApkControls() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = ApkExportHelper.inspectInstalledApk(context)
        assertTrue(info.versionName.isNotBlank())

        composeTestRule.setContent {
            CerdasIpsTheme {
                GuideAndApkScreen()
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("guide_screen_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("export_apk_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("share_apk_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("apk_distribution_url_input").performScrollTo().assertIsDisplayed()
    }
}
