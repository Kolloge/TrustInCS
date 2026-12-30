import fs from 'node:fs';
import path from 'node:path';
import MarkdownIt from 'markdown-it';

const md = new MarkdownIt({ linkify: false });
const escape = md.utils.escapeHtml;
const read = file => fs.readFileSync(file, 'utf8');
const home = read('README.md');
const entries = [...home.matchAll(/^(?:### (.+)|- \[(.+?)\]\((docs\/.+?\.md)\))$/gm)];
const pages = [{ file: 'README.md', title: 'TrustInCS', group: '首页' }];
let group;
for (const [, section, title, file] of entries) {
  if (section) group = section;
  else pages.push({ file, title, group });
}
const output = file => file === 'README.md' ? 'index.html' : file.replace(/\.md$/, '.html');
const known = new Set(pages.map(p => p.file));
if (known.size !== pages.length || known.size !== 1 + fs.globSync('docs/**/*.md').length)
  throw Error('README inventory mismatch');

const index = [];
const out = 'site';
fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(out);
for (const asset of ['style.css', 'search.js']) fs.copyFileSync('scripts/' + asset, out + '/' + asset);
for (const { file, title, group } of pages) {
  const dir = path.dirname(file);
  const prefix = path.relative(dir, '.') || '.';
  const url = output(file);
  fs.mkdirSync(path.join(out, dir), { recursive: true });
  md.renderer.rules.link_open = (tokens, i, opts, env, renderer) => {
    const link = tokens[i].attrGet('href');
    if (!/^(?:[a-z]+:|#|\/)/i.test(link)) {
      const target = path.normalize(path.join(dir, link));
      tokens[i].attrSet('href', known.has(target) ? path.relative(dir, output(target))
        : 'https://github.com/Kolloge/TrustInCS/blob/main/' + target);
    }
    return renderer.renderToken(tokens, i, opts);
  };
  md.renderer.rules.image = (tokens, i) => {
    const src = tokens[i].attrGet('src');
    const target = path.join(dir, src);
    if (!target.startsWith('docs/') || !/\.(png|webp|jpg)$/i.test(target)) throw Error(src);
    fs.mkdirSync(path.join(out, path.dirname(target)), { recursive: true });
    fs.copyFileSync(target, path.join(out, target));
    return '<img loading="lazy" alt="' + escape(tokens[i].content) + '" src="' + escape(src) + '">';
  };
  const body = read(file);
  const html = md.render(body);
  if (file !== 'README.md') index.push({ title, group, url, text: body.replace(/\s+/g, ' ') });
  const related = pages.filter(p => p.group === group && p.file !== file)
    .map(p => '<a href="' + prefix + '/' + output(p.file) + '">' + escape(p.title) + '</a>').join('');
  fs.writeFileSync(path.join(out, url), `<!doctype html>
<html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>${escape(title)} · TrustInCS</title><link rel="stylesheet" href="${prefix}/style.css">
<header><a href="${prefix}/index.html">TrustInCS</a><span>${group}</span>
<input type="search" placeholder="搜索全文…" aria-label="搜索全文"></header>
<main><section hidden aria-live="polite"></section><article>${html}</article>
${related ? '<nav><strong>同专题阅读</strong>' + related + '</nav>' : ''}</main>
<script src="${prefix}/index.js"></script><script src="${prefix}/search.js"></script></html>`);
}
fs.writeFileSync(out + '/index.js', 'const articles = ' + JSON.stringify(index) + ';');
console.log(index.length, 'articles indexed');
