import { createRequire } from 'node:module';
import MarkdownIt from 'markdown-it';

const icons = createRequire(import.meta.url)('lucide');
const escape = new MarkdownIt().utils.escapeHtml;
const repo = 'https://github.com/Kolloge/TrustInCS';
const topics = new Map([
  ['MySQL 与 InnoDB 源码', ['Database', '索引 · MVCC · 日志 · 复制 · SQL']],
  ['JVM 与 HotSpot 源码', ['Cpu', '内存 · G1 · ZGC · JIT · 调优']],
  ['Spring 源码分析', ['Leaf', 'IoC · AOP · 事务 · MVC · Boot']],
  ['Java 并发编程', ['Workflow', 'AQS · 锁 · 线程池 · JUC']],
  ['现代 Java', ['Coffee', '虚拟线程 · 结构化并发']],
  ['分布式系统', ['Network', '一致性协议 · 事件回放']],
  ['AI 工程', ['BrainCircuit', 'RAG · Agent · 模型评测']],
  ['生产实践', ['Activity', '慢 SQL · 内存与流量']],
  ['系统设计实战', ['Blocks', '订单状态 · 事务补偿']],
  ['Java 与 Spring', ['Layers', '集合源码 · IoC · Spring']],
  ['中间件', ['Boxes', 'Redis · RocketMQ · 搜索']],
  ['微服务与容器', ['Cloud', '服务治理 · Docker · RPC']],
  ['设计模式与领域建模', ['Shapes', '设计模式 · DDD']],
  ['Git', ['GitBranch', '分支管理 · 提交身份']],
  ['项目管理', ['ClipboardList', '敏捷开发 · 团队协作']],
]);

function svg([tag, attrs, children]) {
  return '<'+tag+' '+Object.entries(attrs).map(([k,v])=>k+'="'+escape(String(v))+'"').join(' ')+'>'+
    (children || []).map(svg).join('')+'</'+tag+'>';
}
export const icon = name => svg(icons[name]).replace('<svg ', '<svg aria-hidden="true" ');

export function layout({pages, prefix, file, group, title, html, toc, minutes, routes}) {
  const home = file === 'README.md';
  const docs = pages.slice(1);
  const groups = [...new Set(docs.map(p => p.group))];
  const url = p => prefix+'/'+p.file.replace(/\.md$/,'.html');
  const start = prefix+'/index.html';
  const nav = groups.map((name,i) => {
    const items = docs.filter(p => p.group === name);
    const links = items.map(p => `<a href="${url(p)}" ${file===p.file?'aria-current="page"':''}>${escape(p.title)}</a>`).join('');
    const [symbol, description] = topics.get(name) ?? ['Book', ''];
    return {name,items,links,logo:icon(symbol),description,color:i%6};
  });
  const sidebar = nav.map(({name,links,logo})=>`<details ${group===name?'open':''}><summary>${logo}${name}${icon('ChevronRight')}</summary>${links}</details>`).join('');
  const cards = nav.map(({name,items,logo,color,description})=>`<a class="card c${color}" href="${url(items[0])}">
    <span class="tile">${logo}</span><small>${items.length} 篇</small><strong>${name}</strong><span>${description}</span></a>`).join('');
  const paths = routes.map(([question,...steps],i)=>`<div class="path"><b>0${i+1}</b><div><strong>${escape(question)}</strong><div>${steps.map(([label,href])=>`<a href="${href.endsWith('.md')?href.replace(/\.md$/,'.html'):repo+'/blob/main/'+href}">${label}</a>`).join(icon('ArrowRight'))}</div></div></div>`).join('');
  const landing = `<div class="hero"><div><div class="eyebrow">TRUST IN COMPUTER SCIENCE</div>
    <h1>后端技术知识库</h1><p>从 Java 源码到分布式系统，用实验验证工程判断。</p>
    <div class="actions"><a href="#paths">按问题阅读 ${icon('ArrowRight')}</a><a href="#topics">浏览专题</a></div></div>
    <img src="${prefix}/stack.svg" alt=""></div>
    <h2 id="topics">专题索引 <small>${groups.length} 个专题　/　${docs.length} 篇文章</small></h2><div class="cards">${cards}</div>
    <h2 id="paths">阅读路线</h2>${paths}`;
  const n = docs.findIndex(p=>p.file===file);
  const adjacent = [docs[n-1],docs[n+1]].map((p,i)=>p?`<a href="${url(p)}"><small>${i?'下一篇 →':'← 上一篇'} · ${p.group}</small>${escape(p.title)}</a>`:'<span></span>').join('');
  const outline = toc.map(({id,text,level})=>`<a class="level${level}" href="#${id}">${escape(text)}</a>`).join('');
  const reading = `<div class="reading"><div class="crumb"><a href="${start}">首页</a> / ${group} <span>约 ${minutes} 分钟</span></div>
    ${outline?'<details class="compact"><summary>本页目录</summary>'+outline+'</details>':''}
    <article>${html}</article><a class="source" href="${repo}/blob/main/${file}">${icon('FileText')} 查看原文</a>
    <nav class="adjacent" aria-label="文章翻页">${adjacent}</nav></div>
    <aside class="outline">${outline?'<strong>本页目录</strong>'+outline:''}<a href="#top">↑ 返回顶部</a></aside>`;
  return `<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>${home?'TrustInCS · 后端技术知识库':escape(title)+' · TrustInCS'}</title>
<link rel="stylesheet" href="${prefix}/style.css"></head>
<body id="top"><header><div class="bar">
<button class="menu" aria-label="打开目录" aria-controls="sidebar" aria-expanded="false">${icon('Menu')}</button>
<a class="brand" href="${start}"><i>${icon('Layers')}</i>TrustInCS</a>
<button class="find">${icon('Search')}<span>搜索知识库</span><kbd>⌘ K</kbd></button>
<a class="git" href="${repo}" aria-label="GitHub">${icon('Github')}<span>GitHub</span></a>
</div><div id="progress"></div></header>
<div class="shell"><div class="shade"></div><nav id="sidebar" aria-label="知识库目录">
<a class="overview" href="${start}" ${home?'aria-current="page"':''}>${icon('House')}知识库首页</a>
<a class="overview" href="${start}#paths">${icon('Route')}阅读路线</a><h3>专题目录</h3>${sidebar}</nav>
<main class="${home?'landing':'page'}">${home?landing:reading}</main></div>
<dialog aria-label="全文搜索"><div class="query">${icon('Search')}<input type="search" placeholder="搜索标题或正文，空格分隔关键词" aria-label="搜索全文"><button>关闭</button></div><section aria-live="polite"></section></dialog>
<script defer src="${prefix}/index.js"></script><script defer src="${prefix}/search.js"></script></body></html>`;
}
