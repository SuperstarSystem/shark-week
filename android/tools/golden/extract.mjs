// Takes one named function or constant out of the web app's source, so that the golden data comes
// from the app's own code. It matches brackets from the declaration, stepping over strings,
// template literals, comments and regular expressions.

import { fail } from './common.mjs';

const OPENERS = { '(': ')', '[': ']', '{': '}' };
// After one of these (or at the start) a slash begins a regular expression; otherwise it divides.
const BEFORE_REGEX = /(^|[(,=:[!&|?{};+\-*%<>~^]|\b(return|typeof|case|in|of|new|delete|void|throw|else|do))$/;

// The index after the string or regular expression that starts at `i` and ends with `close`.
function skipLiteral(source, i, close) {
  let inClass = false; // a slash inside [...] does not end a regular expression
  for (i++; i < source.length && source[i] !== '\n'; i++) {
    if (source[i] === '\\') i++;
    else if (close === '/' && source[i] === '[') inClass = true;
    else if (close === '/' && source[i] === ']') inClass = false;
    else if (source[i] === close && !inClass) return i + 1;
  }
  throw new Error('a literal that does not end');
}

// The index after the template literal that starts at `i`.
function skipTemplate(source, i) {
  for (i++; i < source.length; i++) {
    if (source[i] === '\\') i++;
    else if (source[i] === '`') return i + 1;
    else if (source.startsWith('${', i)) i = scan(source, i + 1, c => c === '}') - 1;
  }
  throw new Error('a template literal that does not end');
}

// Reads code from `i`. Returns the index after the first character outside every bracket opened
// since `i` for which `done` is true. A bracket counts when it closes the one opened at `i`, too.
function scan(source, i, done) {
  const open = [];
  let before = ''; // the code so far, comments and literals left out: enough to read a slash
  while (i < source.length) {
    const c = source[i];
    if (source.startsWith('//', i)) {
      const end = source.indexOf('\n', i);
      i = end < 0 ? source.length : end;
    } else if (source.startsWith('/*', i)) {
      const end = source.indexOf('*/', i + 2);
      if (end < 0) throw new Error('a comment that does not end');
      i = end + 2;
    } else if (c === "'" || c === '"' || (c === '/' && BEFORE_REGEX.test(before.trimEnd()))) {
      i = skipLiteral(source, i, c);
      before += '0';
    } else if (c === '`') {
      i = skipTemplate(source, i);
      before += '0';
    } else {
      if (OPENERS[c]) open.push(OPENERS[c]);
      else if (c === ')' || c === ']' || c === '}') {
        if (open.pop() !== c) throw new Error('brackets that do not match');
      }
      i++;
      before = (before + c).slice(-20);
      if (!open.length && done(c)) return i;
    }
  }
  throw new Error('no end');
}

// The source of `function name` or `const name`, declared at the start of a line in `file`.
export function extract(source, file, name) {
  const exact = name.replaceAll('$', '\\$');
  const declaration = new RegExp('^(?:(?:async )?function ' + exact + '\\(|const ' + exact + ' =)', 'gm');
  const found = [...source.matchAll(declaration)];
  if (found.length !== 1) {
    fail(file + ' has ' + (found.length || 'no') + ' declarations of ' + name + '; expected one');
  }
  const from = found[0].index;
  const isFunction = !found[0][0].startsWith('const ');
  try {
    // A function ends with its body's brace, a constant with its semicolon.
    const text = source.slice(from, scan(source, from, c => c === (isFunction ? '}' : ';')));
    new Function(text); // fails if the cut is wrong
    return text;
  } catch (e) {
    return fail('cannot take ' + name + ' out of ' + file + ': ' + e.message);
  }
}
