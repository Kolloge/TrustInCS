import hljs from 'highlight.js';
import {layout, icon} from './layout.mjs';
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
for (const asset of ['style.css', 'search.js', 'stack.svg']) fs.copyFileSync('scripts/' + asset, out + '/' + asset);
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
    if (!target.startsWith('docs/') || !/\.(png|webp|jpg|svg)$/i.test(target)) throw Error(src);
    fs.mkdirSync(path.join(out, path.dirname(target)), { recursive: true });
    fs.copyFileSync(target, path.join(out, target));
    const diagram = src.endsWith('.svg');
    const img = '<img loading="lazy" alt="' + escape(tokens[i].content) + '" src="' + escape(src) + '">';
    return diagram ? '<a class="diagram" href="' + escape(src) + '" target="_blank" rel="noopener">' + img + '<span>在新窗口查看大图 ↗</span></a>' : img;
  };
  const body = read(file).replace(/\n---\s*\[返回 TrustInCS 目录\].*\s*$/, '');
  const toc = [];
  md.renderer.rules.heading_open = (tokens, i, opts, env, renderer) => {
    const level = Number(tokens[i].tag[1]);
    if (level >= 2 && level <= 4) {
      const id = 'section-' + (toc.length + 1);
      tokens[i].attrSet('id', id);
      toc.push({id, level, text: tokens[i+1].content.replace(/\x60/g, '')});
    }
    return renderer.renderToken(tokens, i, opts);
  };
  md.renderer.rules.fence = (tokens, i) => {
    const {content,info} = tokens[i];
    const lang = info.trim().split(/\s/)[0] || 'text';
    const language = lang==='shell' ? 'bash' : lang;
    const code = hljs.getLanguage(language) ? hljs.highlight(content,{language}).value : escape(content);
    return '<div class="snippet"><div>'+escape(lang)+'<button class="copy">'+icon('Copy')+'复制</button></div><pre><code>'+code+'</code></pre></div>';
  };
  const html = md.render(body);
  if (file !== 'README.md') index.push({ title, group, url, text: body.replace(/\s+/g, ' ') });
  const routes = home.split('\n').filter(line=>line.startsWith('| ') && line.includes(']('))
    .map(line=>[line.split('|')[1].trim(), ...Array.from(line.matchAll(/\[(.*?)\]\((.*?)\)/g),m=>m.slice(1))]);
  const minutes = Math.ceil(body.length / 480);
  fs.writeFileSync(path.join(out, url),layout({pages,prefix,file,group,title,html,toc,minutes,routes}));
}
fs.writeFileSync(out + '/index.js', 'const articles = ' + JSON.stringify(index) + ';');
fs.appendFileSync(out + '/style.css',read('node_modules/highlight.js/styles/github-dark.min.css'));
console.log(index.length, 'articles indexed');
