import { readFileSync } from 'node:fs'
const LIMIT_MS = 35
const SETS = ['16-rounds', '16-rounds-assigned', '16-rounds-one-role', '8-rounds', '32-rounds', '64-rounds']

const mean = (values) => values.reduce((a, b) => a + b, 0) / values.length
const median = (values) => { const v = [...values].sort((a, b) => a - b); return (v[(v.length - 1) >> 1] + v[v.length >> 1]) / 2 }
const percent = (share) => `${(100 * share).toFixed(1)} %`
const valid = (proof) => proof.median_rtt_ms <= LIMIT_MS
const wilson = (k, n, z = 1.96) => { const p = k / n, half = z * Math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)); return [-half, half].map((d) => percent((p + z * z / (2 * n) + d) / (1 + z * z / n))) }

function read(set) {
  const [head, ...lines] = readFileSync(new URL(`${set}.csv`, import.meta.url), 'utf8').trim().split('\n').map((line) => line.split(','))
  return lines.map((line) => Object.fromEntries(head.map((name, i) => [name, /_ms$|_s$|attempt|request/.test(name) ? Number(line[i]) : line[i]])))
}

function report(name, proofs) {
  const first = proofs.filter((p) => p.attempt === 1), count = first.filter(valid).length
  const key = (p) => [p.run, p.request, p.witness].join(), repaired = new Set(proofs.filter(valid).map(key))
  console.log(`${name.padEnd(20)} ${String(first.length).padStart(4)} proofs, valid ${percent(count / first.length)} (95 % CI ${wilson(count, first.length).join(' to ')}), after one repeat ${percent(repaired.size / first.length)}, median RTT ${median(first.map((p) => p.median_rtt_ms)).toFixed(1)} ms, duration ${(mean(first.map((p) => p.duration_ms)) / 1000).toFixed(2)} s`)
}

for (const set of SETS) report(set, read(set))
console.log('\n16 rounds by witness')
const proofs = read('16-rounds')
for (const phone of [...new Set(proofs.map((p) => p.witness))].sort()) report(phone, proofs.filter((p) => p.witness === phone))
