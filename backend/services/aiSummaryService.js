/**
 * AI Summary Service
 * Uses Google Gemini to generate rich structured summaries.
 * Falls back to rule-based summaries if Gemini is unavailable.
 *
 * Summary shape returned (both patient and doctor):
 * {
 *   overview:     string,
 *   sections:     [{ title, icon, content, highlights[] }],
 *   callToAction: string   (patient only)
 *   impression:   string   (doctor only)
 * }
 */

// ─── Model fallback chain — newest first ─────────────────────────────────────
const GEMINI_MODELS = [
  'gemini-2.5-flash',
  'gemini-2.0-flash',
  'gemini-1.5-flash',
];

// Track which model is currently working to avoid re-probing every call
let workingModel = null;

const initGemini = async () => {
  if (!process.env.GEMINI_API_KEY) {
    console.warn('⚠️  GEMINI_API_KEY not set — using rule-based summaries');
    return;
  }
  const { GoogleGenerativeAI } = require('@google/generative-ai');
  const genAI = new GoogleGenerativeAI(process.env.GEMINI_API_KEY);
  // Assign first model optimistically; generateWithFallback will rotate if it fails
  workingModel = genAI.getGenerativeModel({ model: GEMINI_MODELS[0] });
  console.log(`✅ Gemini AI ready (model: ${GEMINI_MODELS[0]})`);
};

initGemini().catch((e) => console.warn('⚠️  Gemini init failed:', e.message));

// ─── Global rate-limit guard ──────────────────────────────────────────────────
// Once we hit a 429, skip Gemini for the rest of the hour to avoid blocking
let quotaExhaustedUntil = 0; // timestamp in ms

const isQuotaExhausted = () => Date.now() < quotaExhaustedUntil;

const markQuotaExhausted = (retryAfterSec = 3600) => {
  quotaExhaustedUntil = Date.now() + Math.min(retryAfterSec * 1000, 3600 * 1000);
  console.warn(`⚠️  Gemini quota exhausted — falling back to rule-based summaries for ${Math.round(retryAfterSec / 60)} min`);
};

// ─── Generate with automatic model fallback (no blocking waits on 429) ────────
const generateWithFallback = async (prompt) => {
  if (!process.env.GEMINI_API_KEY) throw new Error('No API key');
  if (isQuotaExhausted()) throw new Error('Quota exhausted — using fallback');

  const { GoogleGenerativeAI } = require('@google/generative-ai');
  const genAI = new GoogleGenerativeAI(process.env.GEMINI_API_KEY);

  for (const modelName of GEMINI_MODELS) {
    try {
      const model  = genAI.getGenerativeModel({ model: modelName });
      const result = await model.generateContent(prompt);
      if (!workingModel || workingModel.model !== modelName) {
        workingModel = model;
        console.log(`✅ Gemini using model: ${modelName}`);
      }
      return result.response.text().trim();
    } catch (err) {
      const msg = err.message || '';

      if (msg.includes('404') || msg.includes('not found') || msg.includes('deprecated') || msg.includes('NOT_FOUND')) {
        console.warn(`⚠️  Model ${modelName} unavailable, trying next...`);
        continue;
      }

      if (msg.includes('429') || msg.includes('Too Many Requests') || msg.includes('RESOURCE_EXHAUSTED')) {
        // Extract retry delay from error message
        const delayMatch = msg.match(/"retryDelay":"(\d+)s"/) || msg.match(/retry.*?(\d+)s/i);
        const retrySec   = delayMatch ? parseInt(delayMatch[1]) : 3600;
        markQuotaExhausted(retrySec);
        throw new Error(`Rate limited — quota exhausted for ~${Math.round(retrySec / 60)} min`);
      }

      // Any other error (network, auth, etc.)
      throw err;
    }
  }
  throw new Error('All Gemini models exhausted');
};
// ─── In-memory cache — avoid regenerating for the same records ───────────────
// Key: hash of record IDs + count. TTL: 30 minutes.
const summaryCache = new Map();
const CACHE_TTL_MS = 30 * 60 * 1000; // 30 minutes

const getCacheKey = (records) => {
  if (!records?.length) return 'empty';
  const ids   = records.map((r) => r._id).join(',');
  const count = records.length;
  return `${count}:${ids.slice(0, 120)}`; // cap key length
};

const getCached = (key) => {
  const entry = summaryCache.get(key);
  if (!entry) return null;
  if (Date.now() - entry.ts > CACHE_TTL_MS) { summaryCache.delete(key); return null; }
  return entry.value;
};

const setCache = (key, value) => {
  // Keep cache size bounded — evict oldest if > 50 entries
  if (summaryCache.size >= 50) {
    const firstKey = summaryCache.keys().next().value;
    summaryCache.delete(firstKey);
  }
  summaryCache.set(key, { value, ts: Date.now() });
};
const getMonthlyVisits = (records) => {
  const months = [];
  const now = new Date();
  for (let i = 11; i >= 0; i--) {
    const date = new Date(now.getFullYear(), now.getMonth() - i, 1);
    const monthName = date.toLocaleString('default', { month: 'short' });
    const year = date.getFullYear();
    const count = records.filter((r) => {
      const d = new Date(r.visitDate);
      return d.getMonth() === date.getMonth() && d.getFullYear() === date.getFullYear();
    }).length;
    months.push({ month: `${monthName} ${year}`, count });
  }
  return months;
};

// ─── Core analytics ───────────────────────────────────────────────────────────
const analyzeRecords = (records) => {
  const diagnosisCount  = {};
  const medicineCount   = {};
  const hospitalCount   = {};
  const doctorCount     = {};
  const labTestMap      = {};
  const recordTypeCount = {};

  records.forEach((r) => {
    if (r.diagnosis) {
      const k = r.diagnosis.toLowerCase().trim();
      diagnosisCount[k] = (diagnosisCount[k] || 0) + 1;
    }
    (r.medicines || []).forEach((m) => {
      if (m.name) {
        const k = m.name.toLowerCase().trim();
        medicineCount[k] = (medicineCount[k] || 0) + 1;
      }
    });
    if (r.hospitalName) {
      const k = r.hospitalName.trim();
      hospitalCount[k] = (hospitalCount[k] || 0) + 1;
    }
    if (r.doctorName) {
      const k = r.doctorName.trim();
      doctorCount[k] = (doctorCount[k] || 0) + 1;
    }
    (r.labTests || []).forEach((t) => {
      if (!t.testName) return;
      const k = t.testName.toLowerCase().trim();
      if (!labTestMap[k]) labTestMap[k] = { high: 0, low: 0, normal: 0, total: 0 };
      labTestMap[k].total += 1;
      if (t.status === 'high' || t.status === 'positive') labTestMap[k].high += 1;
      else if (t.status === 'low') labTestMap[k].low += 1;
      else labTestMap[k].normal += 1;
    });
    if (r.recordType) {
      recordTypeCount[r.recordType] = (recordTypeCount[r.recordType] || 0) + 1;
    }
  });

  const sort = (obj) =>
    Object.entries(obj).sort((a, b) => b[1] - a[1]).map(([name, count]) => ({ name, count }));

  const abnormalTests = Object.entries(labTestMap)
    .filter(([, v]) => v.high > 0 || v.low > 0)
    .sort((a, b) => (b[1].high + b[1].low) - (a[1].high + a[1].low))
    .slice(0, 5)
    .map(([name, v]) => ({
      name,
      abnormalCount: v.high + v.low,
      total:     v.total,
      direction: v.high >= v.low ? 'elevated' : 'low',
    }));

  return {
    frequentDiagnoses:  sort(diagnosisCount).slice(0, 6),
    currentMedications: sort(medicineCount).slice(0, 10),
    frequentHospitals:  sort(hospitalCount).slice(0, 4),
    frequentDoctors:    sort(doctorCount).slice(0, 4),
    abnormalTests,
    recordTypeCount,
  };
};

const cap = (s) => s ? s.charAt(0).toUpperCase() + s.slice(1) : '';

// ─── Build structured context for Gemini ─────────────────────────────────────
const buildContext = (records) => {
  const {
    frequentDiagnoses, currentMedications, frequentHospitals,
    frequentDoctors, abnormalTests, recordTypeCount,
  } = analyzeRecords(records);

  const now = new Date();
  const threeMonthsAgo = new Date(now.getFullYear(), now.getMonth() - 3, 1);
  const recentRecords  = records.filter((r) => new Date(r.visitDate) >= threeMonthsAgo);

  const recentEncounters = records.slice(0, 8).map((r) => ({
    date:       r.visitDate ? new Date(r.visitDate).toLocaleDateString('en-GB') : 'N/A',
    type:       r.recordType || 'Other',
    diagnosis:  r.diagnosis || '',
    doctor:     r.doctorName || '',
    hospital:   r.hospitalName || '',
    medicines:  (r.medicines || []).slice(0, 4).map((m) => m.name).filter(Boolean),
    labTests:   (r.labTests  || []).slice(0, 4)
      .map((t) => `${t.testName}: ${t.value}${t.unit ? ' ' + t.unit : ''} (${t.status})`)
      .filter(Boolean),
    notes:      r.notes      ? r.notes.substring(0, 200) : '',
    impression: r.impression ? r.impression.substring(0, 200) : '',
  }));

  return {
    totalRecords:      records.length,
    recentCount:       recentRecords.length,
    firstVisit:        records[records.length - 1]?.visitDate,
    lastVisit:         records[0]?.visitDate,
    frequentDiagnoses,
    currentMedications,
    frequentHospitals,
    frequentDoctors,
    abnormalTests,
    recordTypeCount,
    recentEncounters,
  };
};

// ─── Safe JSON parse (strip markdown fences if Gemini wraps them) ─────────────
const safeParseJSON = (text) => {
  try {
    const clean = text
      .replace(/^```(?:json)?\s*/i, '')
      .replace(/\s*```\s*$/, '')
      .trim();
    return JSON.parse(clean);
  } catch {
    return null;
  }
};

// ─── Gemini: Patient-friendly structured summary ──────────────────────────────
const geminiPatientSummary = async (ctx) => {
  const prompt = `You are a healthcare assistant generating a patient-friendly health summary.

Return ONLY a valid JSON object — no markdown, no explanation, no code fences.
The JSON must match this EXACT structure:
{
  "overview": "2-3 sentence plain-English overview of the patient's health history",
  "sections": [
    {
      "title": "Section title",
      "icon": "one of: heart | pill | flask | trend | hospital | doctor | calendar | alert",
      "content": "2-4 sentences of warm, simple, jargon-free explanation",
      "highlights": ["short bullet point 1", "short bullet point 2"]
    }
  ],
  "callToAction": "One encouraging sentence about next steps"
}

Rules:
- Include 4-5 sections. Only include sections where there is real data.
- Use simple language. No medical jargon. Be warm and reassuring.
- highlights array should have 2-4 short items max. Can be empty [].
- Suggested section titles: "Your Health Journey", "Conditions Tracked", "Medications", "Lab Results", "Healthcare", "What to Watch"

Medical History:
- Total records: ${ctx.totalRecords}
- Records last 3 months: ${ctx.recentCount}
- History from: ${ctx.firstVisit ? new Date(ctx.firstVisit).toLocaleDateString('en-GB', { month: 'long', year: 'numeric' }) : 'N/A'} to ${ctx.lastVisit ? new Date(ctx.lastVisit).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' }) : 'N/A'}
- Diagnoses: ${ctx.frequentDiagnoses.map((d) => `${d.name} (${d.count}x)`).join(', ') || 'None'}
- Medications: ${ctx.currentMedications.slice(0, 6).map((m) => m.name).join(', ') || 'None'}
- Abnormal labs: ${ctx.abnormalTests.map((t) => `${t.name} (${t.direction})`).join(', ') || 'None'}
- Primary hospital: ${ctx.frequentHospitals[0]?.name || 'N/A'}
- Primary doctor: ${ctx.frequentDoctors[0] ? `Dr. ${ctx.frequentDoctors[0].name}` : 'N/A'}
- Recent visits: ${ctx.recentEncounters.slice(0, 4).map((e) => `${e.date}: ${e.diagnosis || e.type}${e.doctor ? ' with Dr. ' + e.doctor : ''}`).join('; ')}`;

  const text   = await generateWithFallback(prompt);
  const parsed = safeParseJSON(text);
  if (parsed && parsed.overview && Array.isArray(parsed.sections)) return parsed;
  // Fallback: wrap raw text in the expected shape
  return { overview: text, sections: [], callToAction: '' };
};

// ─── Gemini: Clinical structured summary ─────────────────────────────────────
const geminiDoctorSummary = async (ctx) => {
  const prompt = `You are a clinical documentation assistant generating a structured medical summary for a healthcare provider.

Return ONLY a valid JSON object — no markdown, no explanation, no code fences.
The JSON must match this EXACT structure:
{
  "overview": "2-3 sentence clinical overview using proper medical terminology",
  "sections": [
    {
      "title": "Section title",
      "icon": "one of: heart | pill | flask | trend | hospital | doctor | calendar | alert",
      "content": "3-5 sentences of clinical detail for this section",
      "highlights": ["concise clinical bullet 1", "concise clinical bullet 2"]
    }
  ],
  "impression": "2-3 sentence overall clinical impression and recommended follow-up"
}

Rules:
- Include 5-6 sections. Only include sections where there is real data.
- Use proper medical terminology throughout.
- highlights array should have 2-5 short items. Can be empty [].
- Suggested section titles: "Patient Overview", "Primary Diagnoses", "Pharmacotherapy", "Laboratory Findings", "Healthcare Utilisation", "Clinical Impressions"

Patient Data:
- Total encounters: ${ctx.totalRecords}
- Encounters last 3 months: ${ctx.recentCount}
- History: ${ctx.firstVisit ? new Date(ctx.firstVisit).toLocaleDateString('en-GB', { month: 'short', year: 'numeric' }) : 'N/A'} – ${ctx.lastVisit ? new Date(ctx.lastVisit).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : 'N/A'}
- Diagnoses: ${ctx.frequentDiagnoses.map((d) => `${d.name} (n=${d.count})`).join('; ') || 'None'}
- Pharmacotherapy: ${ctx.currentMedications.slice(0, 8).map((m) => m.name).join(', ') || 'None'}
- Abnormal investigations: ${ctx.abnormalTests.map((t) => `${t.name}: ${t.abnormalCount}/${t.total} ${t.direction}`).join('; ') || 'None'}
- Record types: ${Object.entries(ctx.recordTypeCount).map(([t, c]) => `${t}(${c})`).join(', ')}
- Facilities: ${ctx.frequentHospitals.map((h) => `${h.name}(${h.count})`).join(', ') || 'N/A'}
- Physicians: ${ctx.frequentDoctors.map((d) => `Dr.${d.name}(${d.count})`).join(', ') || 'N/A'}
- Recent encounters:
${ctx.recentEncounters.slice(0, 6).map((e) => `  ${e.date}|${e.type}|${e.diagnosis || 'N/A'}|Dr.${e.doctor || 'N/A'}|${e.hospital || 'N/A'}${e.labTests.length ? '|Labs:' + e.labTests.join(',') : ''}${e.medicines.length ? '|Rx:' + e.medicines.join(',') : ''}`).join('\n')}`;

  const text   = await generateWithFallback(prompt);
  const parsed = safeParseJSON(text);
  if (parsed && parsed.overview && Array.isArray(parsed.sections)) return parsed;
  return { overview: text, sections: [], impression: '' };
};

// ─── Rule-based fallbacks (same structured shape) ────────────────────────────
const fallbackPatientSummary = (records) => {
  if (!records || records.length === 0) {
    return {
      overview: 'No medical records have been uploaded yet. Start by adding your first prescription, lab report, or medical document.',
      sections: [],
      callToAction: 'Upload your first record to get a personalised health summary.',
    };
  }
  const { frequentDiagnoses, currentMedications, frequentHospitals, abnormalTests } = analyzeRecords(records);
  const lastVisit = records[0]?.visitDate
    ? new Date(records[0].visitDate).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' })
    : null;

  const sections = [];
  sections.push({
    title: 'Your Health Journey',
    icon: 'calendar',
    content: `Your health record contains ${records.length} medical document${records.length > 1 ? 's' : ''}${lastVisit ? `, with the most recent entry on ${lastVisit}` : ''}.`,
    highlights: [],
  });
  if (frequentDiagnoses.length > 0) {
    sections.push({
      title: 'Conditions Tracked',
      icon: 'heart',
      content: `The most frequently recorded condition is "${cap(frequentDiagnoses[0].name)}"${frequentDiagnoses[0].count > 1 ? `, noted ${frequentDiagnoses[0].count} times` : ''}.`,
      highlights: frequentDiagnoses.slice(0, 4).map((d) => `${cap(d.name)} — ${d.count} record${d.count > 1 ? 's' : ''}`),
    });
  }
  if (currentMedications.length > 0) {
    sections.push({
      title: 'Medications',
      icon: 'pill',
      content: 'These medicines appear most frequently across your records.',
      highlights: currentMedications.slice(0, 5).map((m) => cap(m.name)),
    });
  }
  if (abnormalTests.length > 0) {
    sections.push({
      title: 'Lab Results to Watch',
      icon: 'alert',
      content: 'Some lab results have shown values outside the normal range. Follow up with your doctor.',
      highlights: abnormalTests.slice(0, 3).map((t) => `${cap(t.name)} — ${t.direction}`),
    });
  }
  if (frequentHospitals.length > 0) {
    sections.push({
      title: 'Healthcare',
      icon: 'hospital',
      content: `Your primary healthcare facility is ${frequentHospitals[0].name}.`,
      highlights: frequentHospitals.slice(0, 3).map((h) => `${h.name} (${h.count} visit${h.count > 1 ? 's' : ''})`),
    });
  }
  return {
    overview: `You have ${records.length} medical record${records.length > 1 ? 's' : ''} stored securely.${lastVisit ? ` Last visit: ${lastVisit}.` : ''}`,
    sections,
    callToAction: 'Keep uploading records to get a richer, more accurate health summary.',
  };
};

const fallbackDoctorSummary = (records) => {
  if (!records || records.length === 0) {
    return { overview: 'No medical history available for this patient.', sections: [], impression: '' };
  }
  const { frequentDiagnoses, currentMedications, frequentHospitals, frequentDoctors, abnormalTests } = analyzeRecords(records);
  const sections = [];
  sections.push({
    title: 'Patient Overview',
    icon: 'doctor',
    content: `Patient presents with ${records.length} documented medical encounter${records.length > 1 ? 's' : ''}.`,
    highlights: [],
  });
  if (frequentDiagnoses.length > 0) {
    sections.push({
      title: 'Primary Diagnoses',
      icon: 'heart',
      content: 'The following diagnoses have been recorded across clinical encounters.',
      highlights: frequentDiagnoses.map((d) => `${cap(d.name)} (n=${d.count})`),
    });
  }
  if (currentMedications.length > 0) {
    sections.push({
      title: 'Pharmacotherapy',
      icon: 'pill',
      content: `Documented pharmacotherapy includes ${currentMedications.length} agent${currentMedications.length > 1 ? 's' : ''}.${currentMedications.length >= 5 ? ' Polypharmacy noted — medication reconciliation recommended.' : ''}`,
      highlights: currentMedications.slice(0, 6).map((m) => cap(m.name)),
    });
  }
  if (abnormalTests.length > 0) {
    sections.push({
      title: 'Laboratory Findings',
      icon: 'flask',
      content: 'Abnormal laboratory values have been documented in the following investigations.',
      highlights: abnormalTests.map((t) => `${cap(t.name)}: ${t.abnormalCount}/${t.total} results ${t.direction}`),
    });
  }
  if (frequentHospitals.length > 0 || frequentDoctors.length > 0) {
    sections.push({
      title: 'Healthcare Utilisation',
      icon: 'hospital',
      content: 'Summary of healthcare facilities and treating physicians.',
      highlights: [
        ...frequentHospitals.map((h) => `${h.name} (${h.count} visit${h.count > 1 ? 's' : ''})`),
        ...frequentDoctors.map((d) => `Dr. ${d.name} (${d.count} encounter${d.count > 1 ? 's' : ''})`),
      ],
    });
  }
  return {
    overview: `Patient has ${records.length} documented clinical encounter${records.length > 1 ? 's' : ''}.`,
    sections,
    impression: 'Review records for clinical management planning.',
  };
};

// ─── Public: generate both summaries (with cache + quota guard) ──────────────
const generatePatientSummary = async (records) => {
  if (!records || records.length === 0) return fallbackPatientSummary([]);

  const key    = `patient:${getCacheKey(records)}`;
  const cached = getCached(key);
  if (cached) { console.log('📦 Patient summary from cache'); return cached; }

  if (!process.env.GEMINI_API_KEY || isQuotaExhausted()) {
    console.log('📋 Patient summary: rule-based (no key or quota exhausted)');
    return fallbackPatientSummary(records);
  }

  try {
    const ctx    = buildContext(records);
    const result = await geminiPatientSummary(ctx);
    setCache(key, result);
    return result;
  } catch (err) {
    console.error('Gemini patient summary failed:', err.message?.slice(0, 100));
    const fallback = fallbackPatientSummary(records);
    setCache(key, fallback); // cache fallback too so we don't retry immediately
    return fallback;
  }
};

const generateDoctorSummary = async (records) => {
  if (!records || records.length === 0) return fallbackDoctorSummary([]);

  const key    = `doctor:${getCacheKey(records)}`;
  const cached = getCached(key);
  if (cached) { console.log('📦 Doctor summary from cache'); return cached; }

  if (!process.env.GEMINI_API_KEY || isQuotaExhausted()) {
    console.log('📋 Doctor summary: rule-based (no key or quota exhausted)');
    return fallbackDoctorSummary(records);
  }

  try {
    const ctx    = buildContext(records);
    const result = await geminiDoctorSummary(ctx);
    setCache(key, result);
    return result;
  } catch (err) {
    console.error('Gemini doctor summary failed:', err.message?.slice(0, 100));
    const fallback = fallbackDoctorSummary(records);
    setCache(key, fallback);
    return fallback;
  }
};

// ─── Full health summary object ───────────────────────────────────────────────
const generateHealthSummary = async (records) => {
  if (!records || records.length === 0) {
    return {
      totalVisits:        0,
      frequentDiagnoses:  [],
      currentMedications: [],
      recentTrends:       [],
      lastVisit:          null,
      insights:           ['No medical records found. Start by uploading your first record.'],
      patientSummary:     await generatePatientSummary([]),
      doctorSummary:      await generateDoctorSummary([]),
    };
  }

  const {
    frequentDiagnoses, currentMedications, frequentHospitals,
    frequentDoctors, abnormalTests,
  } = analyzeRecords(records);

  const threeMonthsAgo = new Date();
  threeMonthsAgo.setMonth(threeMonthsAgo.getMonth() - 3);
  const recentRecords = records.filter((r) => new Date(r.visitDate) >= threeMonthsAgo);

  const recentTrends = [];
  if (recentRecords.length > records.length * 0.5 && records.length >= 4)
    recentTrends.push('Increased medical visits in the last 3 months');
  if (frequentDiagnoses.length > 0 && frequentDiagnoses[0].count >= 3)
    recentTrends.push(`Recurring condition: ${cap(frequentDiagnoses[0].name)}`);
  if (currentMedications.length >= 5)
    recentTrends.push('Multiple ongoing medications detected');
  if (abnormalTests.length > 0)
    recentTrends.push(`Abnormal lab values: ${cap(abnormalTests[0].name)}`);

  const insights = [];
  if (records.length >= 1)
    insights.push(`${records.length} medical record${records.length > 1 ? 's' : ''} stored securely`);
  if (frequentDiagnoses.length > 0)
    insights.push(`Most frequent diagnosis: "${cap(frequentDiagnoses[0].name)}" (${frequentDiagnoses[0].count}×)`);
  if (currentMedications.length > 0)
    insights.push(`Commonly prescribed: ${currentMedications.slice(0, 3).map((m) => cap(m.name)).join(', ')}`);
  if (frequentHospitals.length > 0)
    insights.push(`Most visited: ${frequentHospitals[0].name}`);
  if (abnormalTests.length > 0)
    insights.push(`Abnormal lab result: ${cap(abnormalTests[0].name)} (${abnormalTests[0].direction})`);

  const [patientSummary, doctorSummary] = await Promise.all([
    generatePatientSummary(records),
    generateDoctorSummary(records),
  ]);

  return {
    totalVisits:        records.length,
    frequentDiagnoses,
    currentMedications,
    frequentHospitals,
    frequentDoctors,
    abnormalTests,
    recentTrends,
    lastVisit:          records[0]?.visitDate || null,
    insights,
    monthlyVisits:      getMonthlyVisits(records),
    recentRecordsCount: recentRecords.length,
    patientSummary,
    doctorSummary,
  };
};

module.exports = {
  generateHealthSummary,
  generatePatientSummary,
  generateDoctorSummary,
  getMonthlyVisits,
};
