// sheet.mjs: contact sheet of a recorded clip.  node sheet.mjs <clip> [count=8 | t1,t2,...]
import { readFileSync, copyFileSync, mkdirSync, rmSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
const [, , name, arg = '8'] = process.argv;
const dir = `out/clips/${name}`, c = JSON.parse(readFileSync(`${dir}/clip.json`, 'utf8'));
const times = arg.includes(',') ? arg.split(',').map(Number) : Array.from({ length: +arg }, (_, i) => (c.duration * (i + 0.5)) / +arg);
const at = (t) => c.frames.filter((f) => f.t <= t).pop() ?? c.frames[0];
const OUT = `${dir}/sheet-${Date.now() % 100000}.jpg`;
const tmp = `${dir}/_sheet`; rmSync(tmp, { recursive: true, force: true }); mkdirSync(tmp);
times.forEach((t, i) => execFileSync('ffmpeg', ['-v', 'error', '-y', '-i', `${dir}/${at(t).f}`, '-vf', 'scale=300:650', `${tmp}/${String(i).padStart(3, '0')}.png`]));
const cols = Math.min(6, times.length), rows = Math.ceil(times.length / cols);
execFileSync('ffmpeg', ['-v', 'error', '-y', '-framerate', '1', '-i', `${tmp}/%03d.png`, '-vf', `tile=${cols}x${rows}:padding=4:color=gray`, '-frames:v', '1', OUT]);
rmSync(tmp, { recursive: true });
console.log(OUT, times.map((t) => t.toFixed(1)).join(' '), 'marks:', c.marks.map((m) => `${m.name}@${m.t}`).join(' '));
