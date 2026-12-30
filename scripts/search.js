const root = new URL('.', document.currentScript.src);
const input = document.querySelector('input');
const results = document.querySelector('section');
input.addEventListener('input', () => {
  const terms = input.value.trim().toLowerCase().split(/\s+/).filter(Boolean);
  results.replaceChildren();
  results.hidden = !terms.length;
  if (!terms.length) return;
  const matches = [];
  for (const article of articles) {
    const text = article.text.toLowerCase();
    const title = article.title.toLowerCase();
    if (!terms.every(t => text.includes(t) || title.includes(t))) continue;
    matches.push({ article, rank: terms.filter(t => title.includes(t)).length,
      start: Math.max(0, text.indexOf(terms[0]) - 32) });
  }
  results.textContent = matches.length + ' 篇匹配';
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
input.addEventListener('keydown', event => {
  if (event.key === 'Escape') {
    input.value = '';
    input.dispatchEvent(new Event('input'));
  }
});
