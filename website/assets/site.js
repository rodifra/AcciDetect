/* Shared script of all language versions. The texts are in window.ACCI on each page. */
(() => {
  const T = window.ACCI;

  // Copy buttons of the integration lines
  for (const b of document.querySelectorAll('.copy')) {
    b.addEventListener('click', async () => {
      const text = b.previousElementSibling.textContent;
      try { await navigator.clipboard.writeText(text); } catch { return; }
      b.textContent = T.copied;
      setTimeout(() => { b.textContent = T.copy; }, 2000);
    });
  }

  // Tables on narrow screens: column header as the label of each cell.
  const labelCells = () => {
    for (const c of document.querySelectorAll('.stack td:not([data-l])')) {
      let i = 0, p = c;
      while ((p = p.previousElementSibling)) i += p.colSpan;
      c.dataset.l = c.closest('table').rows[0].cells[i]?.textContent || '';
    }
  };

  // Forest in the picture
  let f = '';
  for (let i = 0; i < 26; i++) {
    const x = 470 + i * 16 + (i % 3) * 3, base = 430 + Math.sin(i * 1.7) * 8 + i * 1.2, h = 34 + (i * 7) % 16;
    f += `M${x} ${base} L${x + 9} ${base - h} L${x + 18} ${base}Z `;
  }
  for (let i = 0; i < 9; i++) {
    const x = 1240 + i * 22, base = 452 - i * 1.5, h = 30 + (i * 5) % 12;
    f += `M${x} ${base} L${x + 10} ${base - h} L${x + 20} ${base}Z `;
  }
  document.getElementById('forest').setAttribute('d', f);

  // Messages next to the landing point
  const x0 = 870, y0 = 268;
  let g = `<path d="M836 444 L${x0 - 6} ${y0 + 4 * 38 + 18}" stroke="var(--ink)" stroke-width="1.5" opacity=".5"/>`;
  T.tags.forEach(([t, l, hot], i) => {
    const y = y0 + i * 38, w = 64 + l.length * 10.5;
    const c = hot ? 'var(--bg)' : 'var(--ink)';
    g += `<rect x="${x0}" y="${y}" width="${w}" height="30" rx="6" fill="${hot ? 'var(--reddeep)' : 'var(--bg)'}" opacity=".96"/>` +
      `<text x="${x0 + 12}" y="${y + 21}" font-size="16" font-weight="700" fill="${c}">${t}</text>` +
      `<text x="${x0 + 58}" y="${y + 21}" font-size="16" fill="${c}">${l}</text>`;
  });
  g += `<text x="340" y="232" font-size="16" font-weight="700" fill="#fff" stroke="#000" stroke-opacity=".45" stroke-width="3" paint-order="stroke">${T.start}</text>`;
  document.getElementById('tags').innerHTML = g;

  // Escalation levels
  const ic = {
    w: '<circle cx="11" cy="11" r="9" fill="none" stroke="currentColor" stroke-width="2"/><path d="M11 5v6l4 3" fill="none" stroke="currentColor" stroke-width="2"/>',
    q: '<path d="M3 4h16v11H9l-4 4v-4H3z" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/>',
    s: '<path d="M4 8h4l5-4v14l-5-4H4z" fill="currentColor"/><path d="M16 7q3 4 0 8" fill="none" stroke="currentColor" stroke-width="2"/>',
    c: '<circle cx="11" cy="7" r="4" fill="currentColor"/><path d="M3 20q8-10 16 0" fill="currentColor"/>',
  };
  document.getElementById('steps').innerHTML = T.steps.map(([k, a, b, s, l]) =>
    `<div class="step"><div class="lab"><svg width="22" height="22" viewBox="0 0 22 22" aria-hidden="true">${ic[k]}</svg><span>${a}<small class="soft">${b}</small></span></div><div><div class="b" style="width:${Math.max(14, s / 180 * 100)}%">${l}</div></div></div>`).join('');

  // Sensor levels
  const pic = [
    '<circle cx="22" cy="18" r="9" fill="none" stroke="currentColor" stroke-width="2.5"/><path d="M22 27v12M14 39h16" stroke="currentColor" stroke-width="2.5" stroke-linecap="round"/><circle cx="22" cy="18" r="3" fill="var(--red)"/><path d="M8 9q-3 9 0 18M36 9q3 9 0 18" fill="none" stroke="var(--red)" stroke-width="2.5" stroke-linecap="round"/>',
    '<rect x="14" y="4" width="16" height="36" rx="4" fill="none" stroke="currentColor" stroke-width="2.5"/><path d="M6 14q-3 8 0 16M38 14q3 8 0 16" fill="none" stroke="var(--red)" stroke-width="2.5" stroke-linecap="round"/><circle cx="22" cy="12" r="3" fill="var(--red)"/>',
    '<circle cx="22" cy="24" r="17" fill="none" stroke="currentColor" stroke-width="2.5"/><path d="M22 24l9-8" stroke="var(--red)" stroke-width="3" stroke-linecap="round"/><path d="M10 30h24" stroke="currentColor" stroke-width="2" opacity=".5"/>',
    '<path d="M4 10l11-5 14 5 11-5v29l-11 5-14-5-11 5z" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linejoin="round"/><path d="M15 5v29M29 10v29" stroke="currentColor" stroke-width="1.5" opacity=".5"/><circle cx="22" cy="21" r="4" fill="var(--red)"/>',
    '<circle cx="22" cy="22" r="18" fill="none" stroke="currentColor" stroke-width="2" opacity=".5"/><circle cx="22" cy="22" r="10" fill="none" stroke="currentColor" stroke-width="2"/><path d="M22 22L36 10" stroke="var(--red)" stroke-width="2.5"/><circle cx="31" cy="30" r="3" fill="var(--red)"/>',
  ];
  document.getElementById('tiers').innerHTML = T.tiers.map(([a, b], i) =>
    `<div><svg viewBox="0 0 44 44" aria-hidden="true">${pic[i]}</svg><b>${a}</b><span>${b}</span></div>`).join('');

  // Modules per sensor level: 0 = not possible, 1 = limited, 2 = full
  const levels = {
    P1: [1, 1, 1, 2, 2], P2: [1, 1, 2, 2, 2], C1: [1, 2, 2, 2, 2], C2: [2, 2, 2, 2, 2], E1: [0, 2, 2, 2, 2], N1: [2, 2, 2, 2, 2],
    M1: [0, 0, 2, 2, 2], E5: [0, 2, 2, 2, 2], F1: [0, 1, 1, 2, 2], E6: [0, 2, 2, 2, 2], E7: [2, 2, 2, 2, 2],
    F2: [0, 1, 1, 2, 2], F3: [0, 1, 2, 2, 2], F4: [0, 0, 0, 0, 2],
    H2: [0, 1, 2, 2, 2], E2: [0, 0, 0, 2, 2], E3: [0, 0, 0, 2, 2], E4: [0, 0, 0, 2, 2], M2: [0, 0, 0, 2, 2], H1: [0, 2, 2, 2, 2],
  };
  const done = new Set(['P1', 'P2', 'C1', 'C2', 'E1', 'N1', 'M1', 'E5', 'F1', 'E6', 'E7']);
  const sym = ['–', '<svg class="dot" viewBox="0 0 14 14" aria-hidden="true"><circle cx="7" cy="7" r="5.25" fill="none" stroke="currentColor" stroke-width="1.5"/><path d="M7 1a6 6 0 0 0 0 12z" fill="currentColor"/></svg>', '<svg class="dot" viewBox="0 0 14 14" aria-hidden="true"><circle cx="7" cy="7" r="6" fill="currentColor"/></svg>'], cls = ['no', 'half', 'on'];
  const rows = T.rows;
  document.getElementById('matrix').innerHTML =
    `<thead><tr><th>${T.head}</th>${T.tiers.map(([a]) => `<th>${a}</th>`).join('')}</tr></thead><tbody>` +
    rows.map(([id, n, k], i) => {
      const d = done.has(id), nextPlanned = rows[i + 1] && !done.has(rows[i + 1][0]);
      return `<tr class="${d ? '' : 'plan'}${d && nextPlanned ? ' sep' : ''}"><td>${id} ${n}<span class="kind">${k}${d ? '' : T.planned}</span></td>` +
        levels[id].map((c) => `<td class="${cls[c]}">${sym[c]}</td>`).join('') + '</tr>';
    }).join('') + '</tbody>';
  labelCells();

})();
