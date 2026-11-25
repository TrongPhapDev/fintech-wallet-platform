import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { parse } from '@babel/parser';
import babelTraverse from '@babel/traverse';

const traverse = babelTraverse.default;
const browserGlobals = new Set([
  'window', 'document', 'navigator', 'localStorage', 'sessionStorage', 'Image',
  'requestAnimationFrame', 'cancelAnimationFrame', 'ResizeObserver', 'matchMedia',
]);
const files = readdirSync('src', { recursive: true })
  .filter(file => /\.jsx?$/.test(file))
  .map(file => join('src', file));
files.push('vite.config.js');

const errors = [];
for (const file of files) {
  const ast = parse(readFileSync(file, 'utf8'), { sourceFilename: file, sourceType: 'module', plugins: ['jsx'] });

  function check(path, name) {
    if (path.scope.hasBinding(name) || browserGlobals.has(name) || name in globalThis) return;
    errors.push(`${file}:${path.node.loc.start.line} Undefined identifier ${name}`);
  }

  traverse(ast, {
    ReferencedIdentifier(path) {
      check(path, path.node.name);
    },
    JSXOpeningElement(path) {
      let name = path.node.name;
      while (name.type === 'JSXMemberExpression') name = name.object;
      if (name.type === 'JSXIdentifier' && /^[A-Z]/.test(name.name)) check(path, name.name);
    },
  });
}

if (errors.length) {
  console.error(errors.join('\n'));
  process.exitCode = 1;
} else {
  console.log(`Lint passed for ${files.length} JavaScript and JSX files.`);
}
