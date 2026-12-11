package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.domain.ScoringEngine
import com.example.model.Assessment
import com.example.model.Student
import com.example.model.Submission
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportedStudentDraft(
    val absentNumber: Long,
    val name: String,
    val className: String,
    val nisn: String
)

object ExcelHelper {

    fun importStudentsFromUri(context: Context, uri: Uri): List<ImportedStudentDraft> {
        val fileName = DocumentFileHelper.getFileName(context, uri).lowercase()
        return if (fileName.endsWith(".csv") || fileName.endsWith(".txt")) {
            context.contentResolver.openInputStream(uri)?.use { parseCsvStudents(it) } ?: emptyList()
        } else {
            context.contentResolver.openInputStream(uri)?.use { parseXlsxStudents(it) } ?: emptyList()
        }
    }

    fun parseCsvStudents(input: InputStream): List<ImportedStudentDraft> {
        val lines = input.bufferedReader().readLines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val rows = lines.map { line ->
            val sep = if (line.count { it == ';' } > line.count { it == ',' }) ';' else ','
            line.split(sep).map { it.trim().trim('"') }
        }
        return mapRowsToStudents(rows)
    }

    fun parseXlsxStudents(input: InputStream): List<ImportedStudentDraft> {
        var sharedStringsXml: ByteArray? = null
        var sheetXml: ByteArray? = null

        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when (entry.name) {
                    "xl/sharedStrings.xml" -> sharedStringsXml = zis.readBytes()
                    "xl/worksheets/sheet1.xml" -> sheetXml = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = sharedStringsXml?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetBytes = sheetXml ?: return emptyList()
        val rows = parseSheetRows(sheetBytes, sharedStrings)
        return mapRowsToStudents(rows)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var inSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current.clear()
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi) current.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(current.toString().trim())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var cellRef = ""
        var inValue = false
        var inInlineStr = false
        val valueBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        cellRef = parser.getAttributeValue(null, "r").orEmpty()
                        valueBuf.clear()
                    }
                    "v" -> inValue = true
                    "is" -> inInlineStr = true
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineStr) valueBuf.append(parser.text)
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inValue = false
                    "is" -> inInlineStr = false
                    "c" -> {
                        val raw = valueBuf.toString().trim()
                        val resolved = if (cellType == "s") {
                            val idx = raw.toIntOrNull()
                            if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                        } else {
                            raw
                        }
                        val colIdx = columnIndexFromRef(cellRef)
                        while (currentRow.size < colIdx) currentRow.add("")
                        if (colIdx == currentRow.size) currentRow.add(resolved)
                        else currentRow[colIdx] = resolved
                    }
                    "row" -> {
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return 0
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun mapRowsToStudents(rows: List<List<String>>): List<ImportedStudentDraft> {
        if (rows.isEmpty()) return emptyList()
        val headerIdx = rows.take(5).indexOfFirst { row ->
            val lower = row.map { it.lowercase() }
            val hasName = lower.any { it.contains("nama") }
            val hasOther = lower.any { it.contains("kelas") || it.contains("absen") || it.contains("nis") || it == "no" }
            hasName && hasOther
        }
        val header = (if (headerIdx >= 0) rows[headerIdx] else rows.first()).map { it.lowercase() }
        val hasHeader = headerIdx >= 0 || header.any {
            it.contains("nama") || it.contains("kelas") || it.contains("absen") || it.contains("nis")
        }
        val dataRows = if (headerIdx >= 0) rows.drop(headerIdx + 1) else if (hasHeader) rows.drop(1) else rows
        val nameCol = header.indexOfFirst { it.contains("nama") }.takeIf { it >= 0 } ?: 1
        val classCol = header.indexOfFirst { it.contains("kelas") }.takeIf { it >= 0 } ?: 2
        val absCol = header.indexOfFirst { it.contains("absen") || it == "no" }.takeIf { it >= 0 } ?: 0
        val nisnCol = header.indexOfFirst { it.contains("nis") }.takeIf { it >= 0 } ?: 3

        return dataRows.mapIndexedNotNull { idx, cols ->
            val name = cols.getOrNull(nameCol)?.trim().orEmpty()
            if (name.isBlank()) return@mapIndexedNotNull null
            val abs = cols.getOrNull(absCol)?.toDoubleOrNull()?.toLong() ?: (idx + 1).toLong()
            val cls = cols.getOrNull(classCol)?.trim().orEmpty().ifBlank { "IX A" }
            val nisn = cols.getOrNull(nisnCol)?.trim().orEmpty()
            ImportedStudentDraft(
                absentNumber = abs.coerceIn(1L, 200L),
                name = name,
                className = cls,
                nisn = nisn
            )
        }
    }

    /**
     * Mengekspor rekapitulasi nilai kelas ke file Excel (.xlsx) valid dengan 12 kolom wajib:
     * 1. Nomor, 2. Nomor Absen, 3. Nama Peserta Didik, 4. Skor PG,
     * 5-9. Skor Uraian 41-45, 10. Total Skor Uraian, 11. Total Skor, 12. Nilai Akhir.
     */
    fun exportRecapToXlsx(
        output: OutputStream,
        assessment: Assessment?,
        students: List<Student>,
        submissions: List<Submission>,
        kktp: Double
    ) {
        val subByStudent = submissions.associateBy { it.studentId }
        val sortedStudents = students.sortedWith(compareBy({ it.className }, { it.absentNumber }, { it.name }))

        val sheetRows = mutableListOf<List<String>>()
        sheetRows.add(listOf("REKAPITULASI NILAI ASESMEN SUMATIF IPS KELAS IX"))
        sheetRows.add(listOf("Judul Asesmen: ${assessment?.title ?: "Asesmen IPS IX"}", "KKTP: ${ScoringEngine.formatGrade(kktp)}"))
        sheetRows.add(
            listOf(
                "Nomor",
                "Nomor Absen",
                "Nama Peserta Didik",
                "Kelas",
                "Skor Pilihan Ganda (Maks 40)",
                "Uraian 41",
                "Uraian 42",
                "Uraian 43",
                "Uraian 44",
                "Uraian 45",
                "Total Skor Uraian (Maks 30)",
                "Total Skor (Maks 70)",
                "Nilai Akhir (0-100)",
                "Ketuntasan"
            )
        )

        val rubrics = assessment?.essayRubrics?.ifEmpty { ScoringEngine.defaultIpsClassIxRubrics() }
            ?: ScoringEngine.defaultIpsClassIxRubrics()

        sortedStudents.forEachIndexed { idx, student ->
            val sub = subByStudent[student.id]
            val pg = sub?.pgCorrectCount?.toString() ?: "0"
            val essayScores = (41L..45L).map { num ->
                val res = sub?.essayResults?.firstOrNull { it.number == num }
                val rubric = rubrics.firstOrNull { it.number == num }
                if (res != null) ScoringEngine.formatScore(ScoringEngine.scoreSingleEssay(res, rubric)) else "0"
            }
            val essayTotal = ScoringEngine.formatScore(sub?.essayTotalScore ?: 0.0)
            val totalScore = ScoringEngine.formatScore(sub?.totalScore ?: 0.0)
            val finalGrade = ScoringEngine.formatGrade(sub?.finalGrade ?: 0.0, useComma = false)
            val tuntas = if (sub == null) "Belum Dikoreksi" else if (sub.finalGrade >= kktp) "Tuntas" else "Belum Tuntas"

            sheetRows.add(
                listOf(
                    (idx + 1).toString(),
                    student.absentNumber.toString(),
                    student.name,
                    student.className,
                    pg,
                    essayScores[0],
                    essayScores[1],
                    essayScores[2],
                    essayScores[3],
                    essayScores[4],
                    essayTotal,
                    totalScore,
                    finalGrade,
                    tuntas
                )
            )
        }

        writeMinimalXlsx(output, sheetRows)
    }

    private fun writeMinimalXlsx(output: OutputStream, rows: List<List<String>>) {
        ZipOutputStream(output).use { zos ->
            fun putEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            putEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""
            )
            putEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            putEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Rekap Nilai IPS" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )
            putEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )

            val sheetXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { rIdx, cols ->
                    val rowNum = rIdx + 1
                    append("""<row r="$rowNum">""")
                    cols.forEachIndexed { cIdx, value ->
                        val ref = "${colLetters(cIdx)}$rowNum"
                        val num = value.toDoubleOrNull()
                        if (num != null && rIdx >= 3 && cIdx != 13) {
                            append("""<c r="$ref"><v>$num</v></c>""")
                        } else {
                            append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>""")
                        }
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            putEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    private fun colLetters(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
