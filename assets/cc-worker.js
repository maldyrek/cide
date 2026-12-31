import { commands } from "./cc/bundle.js";
const inc = {};
for (const h of ["Arduino", "WiFi", "Wire", "Arduino_LED_Matrix"])
  inc[h + ".h"] = await (await fetch("inc/" + h + ".h")).text();
const F = ["-std=c++20", "-fno-exceptions", "-Wall"];
const PRE = ["iostream", "vector", "string", "map", "algorithm", "cmath"],
  preh = PRE.map((h) => `#include <${h}>\n`).join("");
const pch = new Uint8Array(await (await fetch("pre.pch")).arrayBuffer());
let last;
async function job({ id, type, name, src, line, col }) {
  const c = /\.c$/i.test(name),
    sketch = /void\s+setup\s*\(/.test(src) && /void\s+loop\s*\(/.test(src),
    file = c ? "main.c" : "main.cpp";
  const args = c ? ["-std=c99"] : ["-std=c++20", "-fno-exceptions"];
  args.push("-Wall", "-fno-color-diagnostics");
  const used = [...src.matchAll(/^\s*#\s*include\s*[<"]([^>"]+)/gm)].map((m) => m[1]);
  const fast =
    !c &&
    !sketch &&
    used.includes("iostream") &&
    used.every((h) => PRE.includes(h)) &&
    !/^\s*#\s*define/m.test(src);
  if (fast) args.push("-include-pch", "pre.pch", "-Xclang", "-fno-validate-pch");
  const key = file + src;
  if (type == "run" && last && last.key == key) return postMessage({ ...last.res, id });
  if (sketch) args.push("-I.", "-include", "Arduino.h");
  if (type == "run") args.push(file, "-o", "a.wasm");
  else args.push("-fsyntax-only", file);
  if (type == "complete") args.push("-Xclang", `-code-completion-at=${file}:${line}:${col}`);
  let out = "",
    files = {};
  const d = new TextDecoder(),
    w = (b) => {
      if (b) out += d.decode(b, { stream: true });
    };
  try {
    files = await commands[c ? "clang" : "clang++"](
      args,
      { ...inc, [file]: src, ...(fast ? { "pre.h": preh, "pre.pch": pch } : {}) },
      { stdout: w, stderr: w },
    );
  } catch (e) {
    if (e.code === undefined) out += String(e);
  }
  const res = { id, out, sketch, wasm: files["a.wasm"] };
  if (res.wasm) last = { key, res };
  postMessage(res);
}
const queue = [];
let busy = false;
async function pump() {
  if (busy) return;
  busy = true;
  while (queue.length) {
    const m = queue.shift();
    try {
      await job(m);
    } catch (x) {
      postMessage({ id: m.id, out: String(x) });
    }
  }
  busy = false;
}
// Run goes first; only the newest lint and completion request is kept
onmessage = (e) => {
  const m = e.data,
    i = queue.findIndex((q) => q.type == m.type);
  if (i >= 0) queue.splice(i, 1);
  m.type == "run" ? queue.unshift(m) : queue.push(m);
  pump();
};
await commands["clang++"](["--version"], {}, { stdout() {}, stderr() {} });
postMessage({ ready: 1 });
