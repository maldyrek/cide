// Builds assets/pre.pch, the precompiled C++ headers that make Run fast.
// The header list and flags must match assets/cc-worker.js.
import fs from 'fs';
import { commands } from '@yowasp/clang';

const headers = ['iostream', 'vector', 'string', 'map', 'algorithm', 'cmath'];
const source = headers.map((h) => `#include <${h}>\n`).join('');
const flags = ['-std=c++20', '-fno-exceptions', '-Wall', '-x', 'c++-header'];
const result = await commands['clang++']([...flags, 'pre.h', '-o', 'pre.pch'], { 'pre.h': source });
fs.writeFileSync('assets/pre.pch', result['pre.pch']);
