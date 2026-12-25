// FHIR サーバーから全データを取得し、AI を使わずに正解を求める。
const base = process.env.FHIR_BASE ?? 'http://localhost:8080/fhir';
const RAISES_POTASSIUM = /ロサルタン|エナラプリル|スピロノラクトン/;

async function fetchAll(type) {
  const resources = [];
  let url = `${base}/${type}?_count=20`;
  while (url) {
    // HAPI は検索結果を 60 秒間使い回すので、no-cache で最新のデータを取得する
    const bundle = await (await fetch(url, { headers: { 'Cache-Control': 'no-cache' } })).json();
    resources.push(...(bundle.entry ?? []).map(e => e.resource));
    url = bundle.link.find(l => l.relation === 'next')?.url; // 次のページがなくなるまで続ける
  }
  return resources;
}

const [patients, observations, medications, orders] = await Promise.all(
  ['Patient', 'Observation', 'MedicationRequest', 'ServiceRequest'].map(fetchAll));

const answer = { noFollowUp: [], drugRisk: [] };
for (const patient of patients) {
  const mine = r => r.subject.reference === `Patient/${patient.id}`;
  const id = patient.identifier[0].value;
  const results = observations.filter(o => mine(o) && o.status === 'final')
    .sort((a, b) => a.effectiveDateTime.localeCompare(b.effectiveDateTime));
  const latest = results.at(-1);
  if (!latest) continue;

  // 最新の結果が 6.0 を超えていて (= その後の結果がなく)、有効な再検査のオーダーもない
  const reordered = orders.some(o => mine(o) && o.status === 'active' && o.code.text.includes('カリウム')
    && o.authoredOn > latest.effectiveDateTime);
  if (latest.valueQuantity.value > 6.0 && !reordered) answer.noFollowUp.push(id);

  // 最新の結果が 5.0 以上で、カリウムを上げる薬が処方中
  const onDrug = medications.some(m => mine(m) && m.status === 'active'
    && RAISES_POTASSIUM.test(m.medicationCodeableConcept.text));
  if (latest.valueQuantity.value >= 5.0 && onDrug) answer.drugRisk.push(id);
}

answer.noFollowUp.sort();
answer.drugRisk.sort();
console.error(Object.entries({ patients, observations, medications, orders }).map(([k, v]) => `${k}: ${v.length}`).join(', '));
console.log(JSON.stringify(answer, null, 2));
