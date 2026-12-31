import { WASI, File, OpenFile, ConsoleStdout, PreopenDirectory } from "./wasi/index.js";
onmessage = async (e) => {
  const { wasm, stdin } = e.data,
    d = new TextDecoder();
  let n = 0;
  const out = new ConsoleStdout((b) => {
    if ((n += b.length) < 200000) postMessage({ text: d.decode(b, { stream: true }) });
  });
  const wasi = new WASI(
    ["a"],
    [],
    [
      new OpenFile(new File(new TextEncoder().encode(stdin))),
      out,
      out,
      new PreopenDirectory(".", new Map()),
    ],
  );
  try {
    const { instance } = await WebAssembly.instantiate(wasm, {
      wasi_snapshot_preview1: wasi.wasiImport,
    });
    postMessage({ done: "exit code " + wasi.start(instance) });
  } catch (x) {
    postMessage({ done: "crashed: " + x.message });
  }
};
