const root = new URL('.', document.currentScript.src);
const input = document.querySelector('input');
const results = document.querySelector('section');
input.addEventListener('input', () => {
  const terms = input.value.trim().toLowerCase().split(/\s+/).filter(Boolean);
  results.replaceChildren();
  if (!terms.length) {
    results.textContent = '输入关键词搜索全部 ' + articles.length + ' 篇文章';
    return;
  }
  const matches = [];
  for (const article of articles) {
    const text = article.text.toLowerCase();
    const title = article.title.toLowerCase();
    if (!terms.every(t => text.includes(t) || title.includes(t))) continue;
    matches.push({ article, rank: terms.filter(t => title.includes(t)).length,
      start: Math.max(0, text.indexOf(terms[0]) - 32) });
  }
  results.textContent = matches.length ? matches.length + ' 篇匹配' : '没有找到结果，试试更短的关键词';
  for (const { article, start } of matches.sort((a,b) => b.rank - a.rank)) {
    const link = document.createElement('a');
    link.href = new URL(article.url, root);
    link.textContent = article.group + ' / ' + article.title;
    const preview = document.createElement('small');
    preview.textContent = article.text.slice(start, start + 115);
    link.append(preview);
    results.append(link);
  }
});
const dialog = document.querySelector('dialog');
const menu = document.querySelector('.menu');
const mobile = matchMedia('(max-width: 900px)');
function drawer(open) {
  document.body.classList.toggle('drawer', open);
  menu.setAttribute('aria-expanded', String(open));
  menu.setAttribute('aria-label', open ? '关闭目录' : '打开目录');
  document.querySelector('main').inert = open;
}
menu.onclick = () => drawer(!document.body.classList.contains('drawer'));
mobile.onchange = () => drawer(false);
document.querySelector('.shade').onclick = () => drawer(false);
document.querySelectorAll('#sidebar a').forEach(link => link.onclick = () => drawer(false));
const find = document.querySelector('.find');
find.onclick = () => {
  drawer(false);
  dialog.showModal();
  input.select();
  input.dispatchEvent(new Event('input'));
};
if (!/Mac/.test(navigator.platform)) find.querySelector('kbd').textContent = 'Ctrl K';
dialog.querySelector('button').onclick = () => dialog.close();
dialog.onclick = e => { if (e.target === dialog) dialog.close(); };
document.addEventListener('keydown', e => {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault();
    find.click();
  }
  if (e.key === 'Escape') drawer(false);
  if (e.target === input && e.key === 'Enter' && !e.isComposing) results.querySelector('a')?.click();
});
document.querySelectorAll('.copy').forEach(button => {
  const label = button.innerHTML;
  button.onclick = async () => {
    try {
      await navigator.clipboard.writeText(button.closest('.snippet').querySelector('code').textContent);
      button.textContent = '已复制';
    } catch {
      button.textContent = '请手动复制';
    }
    setTimeout(() => { button.innerHTML = label; }, 1600);
  };
});
const headings = [...document.querySelectorAll('article [id]')];
const links = [...document.querySelectorAll('.outline a')];
const progress = document.querySelector('#progress');
let current = -1;
function update() {
  const distance = document.documentElement.scrollHeight - innerHeight;
  progress.style.width = (distance > 0 ? scrollY / distance * 100 : 0) + '%';
  const active = headings.findLastIndex(h => h.getBoundingClientRect().top <= 115);
  if (active === current) return;
  links[current]?.classList.remove('active');
  current = active;
  const item = links[current];
  if (item) {
    item.classList.add('active');
    const rail = item.parentElement;
    if (item.offsetTop < rail.scrollTop || item.offsetTop + item.offsetHeight > rail.scrollTop + rail.clientHeight)
      rail.scrollTop = item.offsetTop - 50;
  }
}
document.querySelectorAll('.compact a').forEach(link => link.onclick = () => { link.parentElement.open = false; });
const selected = document.querySelector('#sidebar [aria-current]');
if (selected) selected.parentElement.closest('nav').scrollTop = selected.offsetTop - 180;
addEventListener('scroll', update, {passive:true});
addEventListener('resize', update);
update();
