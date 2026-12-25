// 架空の患者 30 人分のデータを作り、transaction Bundle として標準出力に書き出す。
// 乱数や現在日時は使わないので、何度実行しても同じ内容になる。

const JLAC10 = 'urn:oid:1.2.392.200119.4.504';
const POTASSIUM = '3H015000002326101';

const LOSARTAN = 'ロサルタンカリウム錠50mg';
const ENALAPRIL = 'エナラプリルマレイン酸塩錠5mg';
const SPIRONOLACTONE = 'スピロノラクトン錠25mg';
const AMLODIPINE = 'アムロジピン錠5mg';
const ATORVASTATIN = 'アトルバスタチン錠10mg';
const LANSOPRAZOLE = 'ランソプラゾールOD錠15mg';

// k: カリウムの検査結果 [日付, 値, status (省略時は final)]
// meds: 処方 [薬剤名, status (省略時は active)]
// orders: オーダー [日付, 内容, status]
const patients = [
  { k: [['2026-11-10', 4.1]], meds: [AMLODIPINE] },
  { k: [['2026-11-12', 4.4]], meds: [LOSARTAN, ATORVASTATIN] },
  { k: [['2026-11-20', 5.3]], meds: [LOSARTAN, AMLODIPINE] },
  { k: [['2026-10-05', 4.0], ['2026-11-16', 4.2]], meds: [ATORVASTATIN] },
  { k: [['2026-12-01', 6.3]], meds: [AMLODIPINE], orders: [['2026-12-01', 'カリウム再検査', 'active']] },
  { k: [['2026-11-18', 4.6]], meds: [ENALAPRIL] },
  { k: [['2026-10-20', 5.0], ['2026-12-03', 6.7]], meds: [LOSARTAN, SPIRONOLACTONE] },
  { k: [['2026-11-25', 3.9]], meds: [LANSOPRAZOLE] },
  { k: [['2026-11-11', 4.3]], meds: [AMLODIPINE, ATORVASTATIN] },
  { k: [['2026-11-28', 5.4]], meds: [AMLODIPINE] },
  { k: [['2026-11-05', 6.4], ['2026-11-07', 4.5]], meds: [AMLODIPINE], orders: [['2026-11-05', 'カリウム再検査', 'completed']] },
  { k: [['2026-11-13', 4.0]], meds: [LANSOPRAZOLE, ATORVASTATIN] },
  { k: [['2026-11-26', 5.6]], meds: [ENALAPRIL, SPIRONOLACTONE] },
  { k: [['2026-11-17', 3.8]], meds: [AMLODIPINE] },
  { k: [['2026-12-02', 6.2]], meds: [ATORVASTATIN], orders: [['2026-12-02', 'カリウム再検査', 'revoked']] },
  { k: [['2026-11-19', 4.5]], meds: [LOSARTAN] },
  { k: [['2026-11-30', 6.0]], meds: [AMLODIPINE, LANSOPRAZOLE] },
  { k: [['2026-10-15', 4.5], ['2026-12-04', 6.5, 'preliminary']], meds: [LOSARTAN] },
  { k: [['2026-11-14', 4.2]], meds: [ATORVASTATIN] },
  { k: [['2026-12-05', 6.1]], meds: [ENALAPRIL, AMLODIPINE], orders: [['2026-12-05', 'カリウム再検査', 'active']] },
  { k: [['2026-11-21', 4.1]], meds: [AMLODIPINE] },
  { k: [['2026-11-24', 5.5]], meds: [[LOSARTAN, 'stopped'], AMLODIPINE] },
  { k: [['2026-11-15', 4.7]], meds: [SPIRONOLACTONE] },
  { k: [['2026-11-04', 6.6], ['2026-11-06', 4.8]], meds: [LANSOPRAZOLE] },
  { k: [['2026-11-22', 4.3]], meds: [ATORVASTATIN, AMLODIPINE] },
  { k: [['2026-12-06', 6.9]], meds: [LANSOPRAZOLE, AMLODIPINE], orders: [['2026-12-06', '腹部超音波検査', 'active']] },
  { k: [['2026-11-23', 4.0]], meds: [AMLODIPINE] },
  { k: [['2026-10-25', 4.6], ['2026-11-27', 5.1]], meds: [SPIRONOLACTONE, ATORVASTATIN] },
  { k: [['2026-11-09', 4.4]], meds: [LANSOPRAZOLE] },
  { k: [['2026-11-29', 4.2]], meds: [AMLODIPINE, ATORVASTATIN] },
];

const families = ['架空', '仮名', '見本', '例示', '試験'];
const givens = [['一郎', 'male'], ['花子', 'female'], ['次郎', 'male'], ['桜子', 'female'], ['三郎', 'male'], ['梅子', 'female']];

const entry = [];
const add = (resource, uuid = `00000000-0000-4000-9000-${String(entry.length).padStart(12, '0')}`) => {
  entry.push({ fullUrl: `urn:uuid:${uuid}`, resource, request: { method: 'POST', url: resource.resourceType } });
};
const at = (date, time = '09:00:00') => `${date}T${time}+09:00`;
const quantity = value => ({ value, unit: 'mmol/L', system: 'http://unitsofmeasure.org', code: 'mmol/L' });

patients.forEach(({ k, meds, orders = [] }, i) => {
  const number = 1001 + i;
  const [given, gender] = givens[i % givens.length];
  const family = families[Math.floor(i / givens.length)];
  const uuid = `00000000-0000-4000-8000-00000000${number}`;
  const subject = { reference: `urn:uuid:${uuid}` };

  add({
    resourceType: 'Patient',
    identifier: [{ system: 'http://example.org/fhir/sid/patient-id', value: `demo-${number}` }],
    name: [{ use: 'official', text: `${family} ${given}`, family, given: [given] }],
    gender,
    birthDate: `${1940 + ((i * 7) % 45)}-0${1 + (i % 9)}-15`,
  }, uuid);

  for (const [date, value, status = 'final'] of k) {
    add({
      resourceType: 'Observation',
      status,
      code: { coding: [{ system: JLAC10, code: POTASSIUM }], text: 'カリウム' },
      subject,
      effectiveDateTime: at(date),
      valueQuantity: quantity(value),
      referenceRange: [{ low: quantity(3.6), high: quantity(4.8) }],
    });
  }
  for (const med of meds) {
    const [text, status] = Array.isArray(med) ? med : [med, 'active'];
    add({
      resourceType: 'MedicationRequest',
      status,
      intent: 'order',
      medicationCodeableConcept: { text },
      subject,
      authoredOn: at('2026-10-01'),
    });
  }
  for (const [date, text, status] of orders) {
    add({ resourceType: 'ServiceRequest', status, intent: 'order', code: { text }, subject, authoredOn: at(date, '15:00:00') });
  }
});

console.log(JSON.stringify({ resourceType: 'Bundle', type: 'transaction', entry }, null, 2));
