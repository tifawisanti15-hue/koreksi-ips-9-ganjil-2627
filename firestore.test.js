const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const TIFA_UID = "guru_tifa_123";
const OTHER_UID = "guru_lain_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validSettingsPayload(uid, now) {
  return {
    userId: uid,
    teacherName: "Tifa Wisanti, S.Pd., M.Pd.",
    schoolName: "SMP Islam Bustanul Ulum Pakusari",
    academicYear: "2026/2027",
    kktp: 75.0,
    kktpConfirmedByTeacher: true,
    ljkColumns: 4,
    ljkDirection: "VERTIKAL",
    createdAt: now,
    updatedAt: now,
  };
}

function validStudentPayload(uid, now) {
  return {
    userId: uid,
    name: "Ahmad Fauzan",
    className: "IX A",
    absentNumber: 1,
    nisn: "0091234567",
    createdAt: now,
    updatedAt: now,
  };
}

function validAssessmentPayload(uid, now) {
  return {
    userId: uid,
    title: "Asesmen Sumatif Akhir Semester Ganjil IPS IX",
    subject: "Ilmu Pengetahuan Sosial (IPS)",
    gradeClass: "IX",
    academicYear: "2026/2027",
    teacherName: "Tifa Wisanti, S.Pd., M.Pd.",
    durationMinutes: 120,
    sourceSoalFileName: "IPS_9.pdf",
    sourceKisiFileName: "Kisi-kisi_IPS_IX.pdf",
    pgKeys: ["A", "B", "C", "C"],
    pgTopics: ["Pengertian perubahan sosial"],
    pgQuestionSummaries: ["Pengertian perubahan sosial menurut Selo Soemardjan"],
    essayRubrics: [
      {
        number: 41,
        topic: "Pentingnya literasi finansial",
        prompt: "Sebutkan tiga alasan mengapa literasi finansial penting dimiliki oleh remaja!",
        keyAnswer: "Mengelola uang saku, menabung, membedakan kebutuhan dan keinginan",
        maxScore: 4.0,
        components: [{ id: "c1", label: "Alasan 1", maxScore: 1.0 }],
      },
    ],
    extractionWarnings: [],
    confirmedByTeacher: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validSubmissionPayload(uid, now) {
  return {
    userId: uid,
    assessmentId: "asesmen_ips_ix_2026",
    studentId: "siswa_01",
    studentName: "Ahmad Fauzan",
    studentClass: "IX A",
    absentNumber: 1,
    pgAnswers: Array(40).fill("A"),
    pgCorrectCount: 32,
    essayResults: [
      {
        number: 41,
        studentAnswerText: "Agar bisa menabung, mengatur uang saku, dan membedakan kebutuhan.",
        components: [{ id: "c1", label: "Alasan 1", maxScore: 1.0, score: 1.0, reason: "Tepat" }],
        feedback: "Lengkap",
        status: "OTOMATIS",
        verifiedByTeacher: true,
      },
    ],
    essayTotalScore: 24.0,
    totalScore: 56.0,
    finalGrade: 80.0,
    teacherNote: "Bagus sekali",
    pgPhotoPath: "",
    essayPhotoPaths: [],
    gradingStatus: "SELESAI",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user: cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 5000);
  await assertFails(unauthDb.collection(`users/${TIFA_UID}/students`).get());
  await assertFails(unauthDb.collection(`users/${TIFA_UID}/assessments`).get());
  await assertFails(unauthDb.collection(`users/${TIFA_UID}/submissions`).get());
  await assertFails(
    unauthDb.collection(`users/${TIFA_UID}/students`).doc("s1").set(validStudentPayload(TIFA_UID, past))
  );
});

test("Authenticated owner: CRUD on settings, students, assessments, submissions succeeds", async () => {
  const tifaDb = testEnv.authenticatedContext(TIFA_UID).firestore();
  const past = new Date(Date.now() - 10000);
  const newer = new Date(Date.now() - 1000);

  await assertSucceeds(
    tifaDb.collection(`users/${TIFA_UID}/settings`).doc("default").set(validSettingsPayload(TIFA_UID, past))
  );
  await assertSucceeds(
    tifaDb.collection(`users/${TIFA_UID}/settings`).doc("default").update({
      kktp: 78.0,
      kktpConfirmedByTeacher: true,
      updatedAt: newer,
    })
  );

  await assertSucceeds(
    tifaDb.collection(`users/${TIFA_UID}/students`).doc("siswa_01").set(validStudentPayload(TIFA_UID, past))
  );
  await assertSucceeds(tifaDb.collection(`users/${TIFA_UID}/students`).get());

  await assertSucceeds(
    tifaDb.collection(`users/${TIFA_UID}/assessments`).doc("asesmen_ips_ix_2026").set(validAssessmentPayload(TIFA_UID, past))
  );

  await assertSucceeds(
    tifaDb.collection(`users/${TIFA_UID}/submissions`).doc("sub_01").set(validSubmissionPayload(TIFA_UID, past))
  );
  await assertSucceeds(
    tifaDb.collection(`users/${TIFA_UID}/submissions`).doc("sub_01").update({
      essayTotalScore: 25.0,
      totalScore: 57.0,
      finalGrade: 81.43,
      updatedAt: newer,
    })
  );
});

test("Cross-user isolation: another teacher cannot read or write Tifa's data", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection(`users/${TIFA_UID}/students`).doc("siswa_01").set(validStudentPayload(TIFA_UID, past));
  });

  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  await assertFails(otherDb.collection(`users/${TIFA_UID}/students`).doc("siswa_01").get());
  await assertFails(otherDb.collection(`users/${TIFA_UID}/students`).get());
  await assertFails(otherDb.collection(`users/${TIFA_UID}/students`).doc("siswa_01").update({ name: "Hijacked", updatedAt: past }));
  await assertFails(otherDb.collection(`users/${TIFA_UID}/students`).doc("siswa_02").set(validStudentPayload(OTHER_UID, past)));
});

test("Security bounds: reject ghost fields, @DocumentId id field, immutable createdAt mutation, and out-of-range scores", async () => {
  const tifaDb = testEnv.authenticatedContext(TIFA_UID).firestore();
  const past = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 60000);

  // Reject extra 'id' field (@DocumentId trap)
  await assertFails(
    tifaDb.collection(`users/${TIFA_UID}/students`).doc("s_id").set({
      id: "s_id",
      ...validStudentPayload(TIFA_UID, past),
    })
  );

  // Reject ghost field
  await assertFails(
    tifaDb.collection(`users/${TIFA_UID}/students`).doc("s_ghost").set({
      ...validStudentPayload(TIFA_UID, past),
      isAdmin: true,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    tifaDb.collection(`users/${TIFA_UID}/students`).doc("s_future").set(validStudentPayload(TIFA_UID, future))
  );

  // Reject essay score exceeding rubric max 30
  await assertFails(
    tifaDb.collection(`users/${TIFA_UID}/submissions`).doc("sub_bad").set({
      ...validSubmissionPayload(TIFA_UID, past),
      essayTotalScore: 35.0,
    })
  );

  // Reject immutable createdAt modification on update
  await assertSucceeds(
    tifaDb.collection(`users/${TIFA_UID}/students`).doc("s_ok").set(validStudentPayload(TIFA_UID, past))
  );
  await assertFails(
    tifaDb.collection(`users/${TIFA_UID}/students`).doc("s_ok").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
