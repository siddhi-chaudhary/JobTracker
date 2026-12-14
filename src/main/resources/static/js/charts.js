'use strict';
/* Thin Chart.js wrappers. Charts are destroyed before re-render so filters never stack canvases. */
const Charts = { _c: {},
  draw(id, type, labels, data, label) {
    const el = document.getElementById(id); if (!el || typeof Chart === 'undefined') return;
    if (this._c[id]) this._c[id].destroy();
    const palette = ['#2563eb', '#16a34a', '#d97706', '#dc2626', '#7c3aed', '#0891b2', '#64748b', '#db2777', '#65a30d', '#ea580c'];
    this._c[id] = new Chart(el, { type, data: { labels, datasets: [{ label: label || '', data, backgroundColor: type === 'line' ? 'rgba(37,99,235,.15)' : palette, borderColor: '#2563eb', fill: type === 'line', tension: .3 }] },
      options: { responsive: true, plugins: { legend: { display: type === 'doughnut' || type === 'pie' } }, scales: type === 'doughnut' || type === 'pie' ? {} : { y: { beginAtZero: true, ticks: { precision: 0 } } } } });
  } };
const rangeFilters = () => `<div class="filters"><div><label for="from">From</label><input type="date" id="from"></div><div><label for="to">To</label><input type="date" id="to"></div>
  <div style="flex:0 0 auto"><button id="apply" class="secondary">Apply</button> <button id="clear" class="secondary">Clear</button></div></div>`;
