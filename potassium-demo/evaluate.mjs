// AI に同じ質問を複数回して、answer.mjs で求めた正解と比べる。
// 使い方: node potassium-demo/evaluate.mjs [回数] [モデル]
import { execFile } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { promisify } from 'node:util';

const run = promisify(execFile);
const [count = '3', model] = process.argv.slice(2);
const config = process.env.MCP_CONFIG ?? 'configs/mcp-servers.json';
const question = readFileSync('potassium-demo/question.txt', 'utf8').trim();
const ids = { type: 'array', items: { type: 'string', pattern: '^demo-[0-9]+$' } };
const schema = { type: 'object', properties: { noFollowUp: ids, drugRisk: ids }, required: ['noFollowUp', 'drugRisk'] };

const answer = JSON.parse((await run('node', ['potassium-demo/answer.mjs'])).stdout);

async function ask() {
  const child = run('claude', [
    '-p', question,
    '--mcp-config', config, '--strict-mcp-config',
    '--tools', '',
    '--allowedTools', 'mcp__hapi__search-fhir-resources,mcp__hapi__read-fhir-resource',
    '--json-schema', JSON.stringify(schema),
    '--output-format', 'stream-json', '--verbose', '--no-session-persistence',
    ...(model ? ['--model', model] : []),
  ], { maxBuffer: 1 << 28, timeout: 300_000 });
  child.child.stdin.end();
  const messages = (await child).stdout.split('\n').filter(Boolean).map(line => JSON.parse(line));
  const queries = messages.flatMap(m => (m.type === 'assistant' ? m.message.content : []))
    .filter(c => c.type === 'tool_use' && c.name.startsWith('mcp__'))
    .map(c => `${c.input.resourceType}?${typeof c.input.query === 'object' ? JSON.stringify(c.input.query) : c.input.query ?? c.input.id}`);
  return { queries, result: messages.find(m => m.type === 'result') };
}

const outcomes = await Promise.allSettled(Array.from({ length: Number(count) }, ask));
outcomes.forEach(({ value, reason }, i) => {
  console.log(`--- ${i + 1} 回目`);
  if (reason) return console.log(`失敗: ${reason.message.slice(-500)}`);
  value.queries.forEach(q => console.log(`  ${q}`));
  const output = value.result.structured_output;
  if (!output) return console.log(`回答なし: ${value.result.subtype} ${value.result.result ?? ''}`);
  for (const key of Object.keys(answer)) {
    const missed = answer[key].filter(id => !output[key].includes(id));
    const extra = output[key].filter(id => !answer[key].includes(id));
    console.log(`${key}: 正解 ${answer[key].length} 人、見逃し ${missed.length} 人 [${missed}]、誤検出 ${extra.length} 人 [${extra}]`);
  }
  console.log(`時間: ${Math.round(value.result.duration_ms / 1000)} 秒`);
});
