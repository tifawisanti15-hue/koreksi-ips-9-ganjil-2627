package com.example.util

import com.example.model.Assessment
import com.example.model.EssayComponentRubric
import com.example.model.EssayComponentScore
import com.example.model.EssayQuestionResult
import com.example.model.EssayRubric
import com.example.model.Student
import com.example.model.Submission
import com.example.model.TeacherSettings
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val settings: TeacherSettings?,
    val assessments: List<Assessment>,
    val students: List<Student>,
    val submissions: List<Submission>
)

object BackupHelper {

    fun exportToJson(payload: BackupPayload): String {
        val root = JSONObject()
        root.put("version", 1)
        payload.settings?.let { s ->
            root.put("settings", JSONObject().apply {
                put("teacherName", s.teacherName)
                put("schoolName", s.schoolName)
                put("academicYear", s.academicYear)
                put("kktp", s.kktp)
                put("kktpConfirmedByTeacher", s.kktpConfirmedByTeacher)
                put("ljkColumns", s.ljkColumns)
                put("ljkDirection", s.ljkDirection)
            })
        }

        root.put("assessments", JSONArray().apply {
            payload.assessments.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("title", a.title)
                    put("subject", a.subject)
                    put("gradeClass", a.gradeClass)
                    put("academicYear", a.academicYear)
                    put("teacherName", a.teacherName)
                    put("durationMinutes", a.durationMinutes)
                    put("sourceSoalFileName", a.sourceSoalFileName)
                    put("sourceKisiFileName", a.sourceKisiFileName)
                    put("pgKeys", JSONArray(a.pgKeys))
                    put("pgTopics", JSONArray(a.pgTopics))
                    put("pgQuestionSummaries", JSONArray(a.pgQuestionSummaries))
                    put("confirmedByTeacher", a.confirmedByTeacher)
                    put("essayRubrics", JSONArray().apply {
                        a.essayRubrics.forEach { r ->
                            put(JSONObject().apply {
                                put("number", r.number)
                                put("topic", r.topic)
                                put("prompt", r.prompt)
                                put("keyAnswer", r.keyAnswer)
                                put("maxScore", r.maxScore)
                                put("components", JSONArray().apply {
                                    r.components.forEach { c ->
                                        put(JSONObject().apply {
                                            put("id", c.id)
                                            put("label", c.label)
                                            put("maxScore", c.maxScore)
                                        })
                                    }
                                })
                            })
                        }
                    })
                })
            }
        })

        root.put("students", JSONArray().apply {
            payload.students.forEach { st ->
                put(JSONObject().apply {
                    put("id", st.id)
                    put("name", st.name)
                    put("className", st.className)
                    put("absentNumber", st.absentNumber)
                    put("nisn", st.nisn)
                })
            }
        })

        root.put("submissions", JSONArray().apply {
            payload.submissions.forEach { sub ->
                put(JSONObject().apply {
                    put("id", sub.id)
                    put("assessmentId", sub.assessmentId)
                    put("studentId", sub.studentId)
                    put("studentName", sub.studentName)
                    put("studentClass", sub.studentClass)
                    put("absentNumber", sub.absentNumber)
                    put("pgAnswers", JSONArray(sub.pgAnswers))
                    put("pgCorrectCount", sub.pgCorrectCount)
                    put("essayTotalScore", sub.essayTotalScore)
                    put("totalScore", sub.totalScore)
                    put("finalGrade", sub.finalGrade)
                    put("teacherNote", sub.teacherNote)
                    put("gradingStatus", sub.gradingStatus)
                    put("essayResults", JSONArray().apply {
                        sub.essayResults.forEach { er ->
                            put(JSONObject().apply {
                                put("number", er.number)
                                put("studentAnswerText", er.studentAnswerText)
                                put("feedback", er.feedback)
                                put("status", er.status)
                                put("verifiedByTeacher", er.verifiedByTeacher)
                                put("components", JSONArray().apply {
                                    er.components.forEach { c ->
                                        put(JSONObject().apply {
                                            put("id", c.id)
                                            put("label", c.label)
                                            put("maxScore", c.maxScore)
                                            put("score", c.score)
                                            put("reason", c.reason)
                                        })
                                    }
                                })
                            })
                        }
                    })
                })
            }
        })
        return root.toString(2)
    }

    fun parseFromJson(jsonString: String): BackupPayload {
        val root = JSONObject(jsonString)
        val settingsObj = root.optJSONObject("settings")
        val settings = settingsObj?.let { s ->
            TeacherSettings(
                teacherName = s.optString("teacherName", "Tifa Wisanti, S.Pd., M.Pd."),
                schoolName = s.optString("schoolName", "SMP Islam Bustanul Ulum Pakusari"),
                academicYear = s.optString("academicYear", "2026/2027"),
                kktp = s.optDouble("kktp", 75.0),
                kktpConfirmedByTeacher = s.optBoolean("kktpConfirmedByTeacher", false),
                ljkColumns = s.optLong("ljkColumns", 4L),
                ljkDirection = s.optString("ljkDirection", "VERTIKAL")
            )
        }

        val assessments = mutableListOf<Assessment>()
        val aArr = root.optJSONArray("assessments") ?: JSONArray()
        for (i in 0 until aArr.length()) {
            val obj = aArr.optJSONObject(i) ?: continue
            val rubricsArr = obj.optJSONArray("essayRubrics") ?: JSONArray()
            val rubrics = (0 until rubricsArr.length()).mapNotNull { rIdx ->
                val rObj = rubricsArr.optJSONObject(rIdx) ?: return@mapNotNull null
                val cArr = rObj.optJSONArray("components") ?: JSONArray()
                val comps = (0 until cArr.length()).mapNotNull { cIdx ->
                    val cObj = cArr.optJSONObject(cIdx) ?: return@mapNotNull null
                    EssayComponentRubric(cObj.optString("id"), cObj.optString("label"), cObj.optDouble("maxScore", 1.0))
                }
                EssayRubric(
                    number = rObj.optLong("number", 41L),
                    topic = rObj.optString("topic"),
                    prompt = rObj.optString("prompt"),
                    keyAnswer = rObj.optString("keyAnswer"),
                    maxScore = rObj.optDouble("maxScore", 4.0),
                    components = comps
                )
            }
            assessments.add(
                Assessment(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    subject = obj.optString("subject"),
                    gradeClass = obj.optString("gradeClass"),
                    academicYear = obj.optString("academicYear"),
                    teacherName = obj.optString("teacherName"),
                    durationMinutes = obj.optLong("durationMinutes", 120L),
                    sourceSoalFileName = obj.optString("sourceSoalFileName"),
                    sourceKisiFileName = obj.optString("sourceKisiFileName"),
                    pgKeys = jsonArrayToStrings(obj.optJSONArray("pgKeys")),
                    pgTopics = jsonArrayToStrings(obj.optJSONArray("pgTopics")),
                    pgQuestionSummaries = jsonArrayToStrings(obj.optJSONArray("pgQuestionSummaries")),
                    essayRubrics = rubrics,
                    confirmedByTeacher = obj.optBoolean("confirmedByTeacher", false)
                )
            )
        }

        val students = mutableListOf<Student>()
        val stArr = root.optJSONArray("students") ?: JSONArray()
        for (i in 0 until stArr.length()) {
            val obj = stArr.optJSONObject(i) ?: continue
            students.add(
                Student(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    className = obj.optString("className"),
                    absentNumber = obj.optLong("absentNumber", 1L),
                    nisn = obj.optString("nisn")
                )
            )
        }

        val submissions = mutableListOf<Submission>()
        val subArr = root.optJSONArray("submissions") ?: JSONArray()
        for (i in 0 until subArr.length()) {
            val obj = subArr.optJSONObject(i) ?: continue
            val eArr = obj.optJSONArray("essayResults") ?: JSONArray()
            val eList = (0 until eArr.length()).mapNotNull { eIdx ->
                val eObj = eArr.optJSONObject(eIdx) ?: return@mapNotNull null
                val cArr = eObj.optJSONArray("components") ?: JSONArray()
                val comps = (0 until cArr.length()).mapNotNull { cIdx ->
                    val cObj = cArr.optJSONObject(cIdx) ?: return@mapNotNull null
                    EssayComponentScore(
                        id = cObj.optString("id"),
                        label = cObj.optString("label"),
                        maxScore = cObj.optDouble("maxScore", 1.0),
                        score = cObj.optDouble("score", 0.0),
                        reason = cObj.optString("reason")
                    )
                }
                EssayQuestionResult(
                    number = eObj.optLong("number", 41L),
                    studentAnswerText = eObj.optString("studentAnswerText"),
                    components = comps,
                    feedback = eObj.optString("feedback"),
                    status = eObj.optString("status"),
                    verifiedByTeacher = eObj.optBoolean("verifiedByTeacher", false)
                )
            }
            submissions.add(
                Submission(
                    id = obj.optString("id"),
                    assessmentId = obj.optString("assessmentId"),
                    studentId = obj.optString("studentId"),
                    studentName = obj.optString("studentName"),
                    studentClass = obj.optString("studentClass"),
                    absentNumber = obj.optLong("absentNumber", 1L),
                    pgAnswers = jsonArrayToStrings(obj.optJSONArray("pgAnswers")),
                    pgCorrectCount = obj.optLong("pgCorrectCount", 0L),
                    essayResults = eList,
                    essayTotalScore = obj.optDouble("essayTotalScore", 0.0),
                    totalScore = obj.optDouble("totalScore", 0.0),
                    finalGrade = obj.optDouble("finalGrade", 0.0),
                    teacherNote = obj.optString("teacherNote"),
                    gradingStatus = obj.optString("gradingStatus")
                )
            )
        }

        return BackupPayload(settings, assessments, students, submissions)
    }

    private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }
    }
}
