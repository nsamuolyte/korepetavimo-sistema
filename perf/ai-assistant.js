// NFR-N2: p95 <= 6s, atskirai tikrinama sėkmė. Tik sintetinės mokinių paskyros.
import http from 'k6/http';
import { check, fail, sleep } from 'k6';
import { parseHTML } from 'k6/html';
import { Rate } from 'k6/metrics';

const base = __ENV.BASE_URL || 'http://localhost:8080';
// STUDENTS_JSON: [{"email":"...","password":"...","questions":["..."],"unknownQuestions":["..."]}]
const students = __ENV.STUDENTS_JSON ? JSON.parse(__ENV.STUDENTS_JSON) : [{
  email: __ENV.STUDENT_EMAIL || 'lukas@demo.lt', password: __ENV.STUDENT_PASSWORD || 'Demo12345',
  questions: [__ENV.QUESTION || 'Kokias klaidas darau spręsdamas uždavinius?'],
  unknownQuestions: __ENV.UNKNOWN_QUESTION ? [__ENV.UNKNOWN_QUESTION] : [],
}];
const success = new Rate('assistant_success');
const timelySuccess = new Rate('assistant_timely_success');
export const options = {
  vus: Number(__ENV.VUS || 3), duration: __ENV.DURATION || '1m',
  noCookiesReset: true,
  thresholds: {
    'http_req_duration{endpoint:assistant}': ['p(95)<=6000'],
    assistant_success: ['rate>=0.95'],
    assistant_timely_success: ['rate>=0.95'],
  },
};
let csrf;
const student = () => students[(__VU - 1) % students.length];
function login() {
  const account = student();
  const page = http.get(`${base}/login`);
  const token = parseHTML(page.body).find('input[name="_csrf"]').attr('value');
  if (!token) fail('Nėra prisijungimo CSRF');
  const signedIn = http.post(`${base}/login`, {username: account.email, password: account.password, _csrf: token});
  if (!signedIn.url.includes('/dashboard')) fail('Nepavyko prisijungti');
  const assistant = http.get(`${base}/learning/assistant`);
  csrf = parseHTML(assistant.body).find('input[name="_csrf"]').attr('value');
  if (!csrf) fail('Nėra asistento CSRF');
}
export default function () {
  if (!csrf) login();
  const account = student();
  const unknown = (account.unknownQuestions || []).length > 0 && __ITER % 4 === 3;
  const questions = unknown ? account.unknownQuestions : account.questions;
  if (!questions || !questions.length) fail('Paskyrai nėra sukonfigūruotų klausimų');
  const question = questions[__ITER % questions.length];
  // Be conversationId: nepriklausomos apkrovos užklausos, ne tęstinio pokalbio testas.
  const response = http.post(`${base}/learning/assistant/ask`, {question, _csrf: csrf}, {
    headers: {Accept: 'application/json'}, tags: {endpoint: 'assistant', scenario_type: unknown ? 'unknown' : 'grounded'}, timeout: '15s',
  });
  let body;
  try { body = response.json(); } catch (_) { body = {}; }
  const valid = response.status === 200 && typeof body.text === 'string' && Array.isArray(body.sources);
  const ok = valid && (unknown ? body.sources.length === 0 && body.text.includes('nerasta') :
    body.sources.length > 0 && body.sources.every(s => typeof s.evidence === 'string' && s.evidence.length >= 8));
  success.add(ok);
  timelySuccess.add(ok && response.timings.duration <= 6000);
  if (response.status === 401 || response.status === 403 || response.url.includes('/login')) csrf = undefined;
  check(response, {'teisingas atsakymo tipas': () => ok, 'atsakymas iki 6s': r => r.timings.duration <= 6000});
  sleep(Number(__ENV.THINK_SECONDS || 2));
}
