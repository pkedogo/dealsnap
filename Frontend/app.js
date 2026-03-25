/**
 * app.js — Main UI logic
 *
 * This file is the glue between the HTML and the Java backend.
 * It is responsible for:
 *
 *   1. Initialising the page (location, event listeners)
 *   2. Handling the search flow (text and image)
 *   3. Sending requests to the Spring Boot backend at /api/search
 *      (NOT directly to Anthropic — the backend handles that)
 *   4. Rendering deal cards into the DOM
 *   5. Filtering and sorting deals client-side (no extra server round-trips)
 *   6. Showing/hiding loading states, AI analysis cards, toasts
 *
 * Why call /api/search on our own backend instead of Anthropic directly?
 *   - Security: the API key stays on the server, never in browser memory
 *   - Control: we can add caching, logging, rate-limiting server-side later
 *   - Clean separation: the frontend doesn't need to know about Anthropic at all
 */

// ── App state ──────────────────────────────────────────────────────
let userLocation = 'Warwick, RI';   // Updated when the user edits it
let currentDeals = [];               // Full list from the last API response
let activeFilter = 'all';            // Current filter chip selection

// ── Init ───────────────────────────────────────────────────────────
// Runs once when the page loads.
document.addEventListener('DOMContentLoaded', () => {
  initLocation();
  initEventListeners();
  checkServerHealth();
});

// ── Server health check ────────────────────────────────────────────
/**
 * Ping the backend health endpoint on page load.
 * If the server isn't running, we tell the user immediately
 * rather than letting them try a search and get a confusing error.
 */
async function checkServerHealth() {
  try {
    const res = await fetch('/api/health');
    if (!res.ok) throw new Error('Not OK');
    console.log('Backend is healthy ✓');
  } catch (e) {
    showToast('⚠️ Backend not responding. Is Spring Boot running?');
    console.warn('Backend health check failed:', e);
  }
}

// ── Location ───────────────────────────────────────────────────────
/**
 * Try to get the user's location from the browser.
 * On success, we update the location pill text.
 * On failure (denied, unavailable), we fall back to the default.
 * The user can always click the pill to edit manually.
 */
function initLocation() {
  const pill = document.getElementById('locationPill');
  const txt  = document.getElementById('locationText');

  // Show the default immediately — don't leave the user waiting
  txt.textContent = userLocation;

  if (navigator.geolocation) {
    navigator.geolocation.getCurrentPosition(
      () => { txt.textContent = userLocation; },
      () => { txt.textContent = userLocation; } // Silently fall back
    );
  }

  // Allow manual editing by clicking the pill
  pill.addEventListener('click', () => {
    const loc = prompt('Enter your city or zip code:', userLocation);
    if (loc && loc.trim()) {
      userLocation = loc.trim();
      txt.textContent = userLocation;
    }
  });
}

// ── Event listeners ─────────────────────────────────────────────────
/**
 * Wire up all buttons and inputs.
 * We set these up here rather than using inline onclick= in the HTML
 * because it keeps behaviour separate from markup and is easier to test.
 */
function initEventListeners() {
  // Search button
  document.getElementById('searchBtn').addEventListener('click', runTextSearch);

  // Enter key in search input
  document.getElementById('searchInput').addEventListener('keydown', (e) => {
    if (e.key === 'Enter') runTextSearch();
  });

  // Analyze button (image mode)
  document.getElementById('analyzeBtn').addEventListener('click', runImageSearch);

  // Clear image button
  document.getElementById('clearImgBtn').addEventListener('click', clearImage);

  // Filter chips — event delegation on the parent
  document.querySelector('.filters').addEventListener('click', (e) => {
    const chip = e.target.closest('.filter-chip');
    if (!chip) return;
    document.querySelectorAll('.filter-chip').forEach(c => c.classList.remove('active'));
    chip.classList.add('active');
    activeFilter = chip.dataset.filter;
    if (currentDeals.length) renderDeals(applyFilter(currentDeals));
  });

  // Quick pick buttons — event delegation
  document.querySelector('.quick-picks').addEventListener('click', (e) => {
    const btn = e.target.closest('.quick-pick');
    if (!btn) return;
    document.getElementById('searchInput').value = btn.dataset.query;
    switchMode('text');
    runTextSearch();
  });
}

// ── Mode switching ─────────────────────────────────────────────────
/**
 * Toggle between "text search" and "image upload" modes.
 * Swaps the visible input area and updates the tab states.
 */
function switchMode(mode) {
  const isImage = mode === 'image';

  document.getElementById('tabText').classList.toggle('active', !isImage);
  document.getElementById('tabImage').classList.toggle('active', isImage);
  document.getElementById('tabText').setAttribute('aria-selected', String(!isImage));
  document.getElementById('tabImage').setAttribute('aria-selected', String(isImage));

  document.getElementById('textSearch').classList.toggle('hidden', isImage);
  document.getElementById('imageUpload').classList.toggle('active', isImage);
  document.getElementById('imageUpload').setAttribute('aria-hidden', String(!isImage));

  // Reset the image when switching away from image mode
  if (!isImage) clearImage();
}

// ── Text search ────────────────────────────────────────────────────
/**
 * Read the search input, send a POST to /api/search, render results.
 */
async function runTextSearch() {
  const query = document.getElementById('searchInput').value.trim();
  if (!query) {
    showToast('⚠️ Please enter an item to search');
    return;
  }

  showLoading(`Hunting deals for "${query}"…`, `Searching stores near ${userLocation}`);
  hideAiAnalysis();

  const requestBody = {
    query:       query,
    location:    userLocation,
    imageBase64: null
  };

  try {
    // POST to our Spring Boot backend — it calls Anthropic internally
    const response = await fetch('/api/search', {
      method:  'POST',
      headers: { 'Content-Type': 'application/json' },
      body:    JSON.stringify(requestBody)
    });

    const data = await response.json();

    hideLoading();

    if (!data.success) {
      showToast(`⚠️ ${data.errorMessage || 'Search failed'}`);
      return;
    }

    currentDeals = data.deals || [];
    renderDeals(applyFilter(currentDeals), data.query);

  } catch (e) {
    hideLoading();
    showToast('⚠️ Could not reach the server. Is Spring Boot running?');
    console.error('Search request failed:', e);
  }
}

// ── Image search ───────────────────────────────────────────────────
/**
 * Get the uploaded base64 image (from upload.js), send it to /api/search,
 * render the AI analysis card and then the deal results.
 */
async function runImageSearch() {
  const imageBase64 = getUploadedImageBase64(); // Defined in upload.js
  if (!imageBase64) {
    showToast('⚠️ Please upload an image first');
    return;
  }

  showLoading('Analyzing your image with AI…', 'Identifying product and searching for deals');

  const requestBody = {
    query:       null,
    location:    userLocation,
    imageBase64: imageBase64
  };

  try {
    const response = await fetch('/api/search', {
      method:  'POST',
      headers: { 'Content-Type': 'application/json' },
      body:    JSON.stringify(requestBody)
    });

    const data = await response.json();

    hideLoading();

    if (!data.success) {
      showToast(`⚠️ ${data.errorMessage || 'Analysis failed'}`);
      return;
    }

    // Show the AI analysis card (only available for image searches)
    if (data.aiTitle) {
      showAiAnalysis(data.aiTitle, data.aiDescription, data.aiTags || []);
    }

    currentDeals = data.deals || [];
    renderDeals(applyFilter(currentDeals), data.query);

  } catch (e) {
    hideLoading();
    showToast('⚠️ Could not reach the server. Is Spring Boot running?');
    console.error('Image search failed:', e);
  }
}

// ── Filtering ──────────────────────────────────────────────────────
/**
 * Filter the deals array based on the active filter chip.
 * This runs client-side on already-fetched data — no extra API call needed.
 */
function applyFilter(deals) {
  switch (activeFilter) {
    case 'nearby': return deals.filter(d => d.type === 'store');
    case 'online': return deals.filter(d => d.type === 'online');
    case 'today':  return deals.filter(d => d.expiry === 'Today');
    case '50off':  return deals.filter(d => d.discountPct >= 50);
    default:       return deals;
  }
}

// ── Sorting ────────────────────────────────────────────────────────
/**
 * Sort the current deals by a given criterion and re-render.
 * Called by the sort buttons rendered inside the results section.
 * We sort a copy so `currentDeals` always holds the original order.
 */
function sortDeals(by, btn) {
  document.querySelectorAll('.sort-btn').forEach(b => b.classList.remove('active'));
  btn.classList.add('active');

  const sorted = [...applyFilter(currentDeals)];

  switch (by) {
    case 'discount':
      sorted.sort((a, b) => b.discountPct - a.discountPct);
      break;
    case 'price':
      sorted.sort((a, b) => a.priceNow - b.priceNow);
      break;
    case 'nearby':
      sorted.sort((a, b) => {
        const da = parseFloat(a.distance) || 999;
        const db = parseFloat(b.distance) || 999;
        return da - db;
      });
      break;
    case 'expiry': {
      const order = { 'Today': 0, '1 day': 1, '2 days': 2, '3 days': 3, 'This week': 4 };
      sorted.sort((a, b) => (order[a.expiry] ?? 99) - (order[b.expiry] ?? 99));
      break;
    }
  }

  const grid = document.getElementById('dealsGrid');
  if (grid) {
    grid.innerHTML = sorted.map((d, i) => dealCardHTML(d, i === 0 && by === 'discount')).join('');
  }
}

// ── Rendering ──────────────────────────────────────────────────────
/**
 * Inject deal cards into the DOM.
 * The best deal (highest discount) gets a special ribbon.
 */
function renderDeals(deals, query = '') {
  const container = document.getElementById('dealsContainer');

  if (!deals || deals.length === 0) {
    container.innerHTML = `
      <div class="empty-state">
        <div class="empty-icon">🔍</div>
        <div class="empty-title">No deals found for this filter</div>
        <div class="empty-sub">Try changing filters or searching something else</div>
      </div>`;
    return;
  }

  // Find the index of the deal with the highest discount
  const bestIdx = deals.reduce(
    (bi, d, i) => d.discountPct > deals[bi].discountPct ? i : bi, 0
  );

  const title = query ? `Deals for "${query}"` : 'Deals Found';

  container.innerHTML = `
    <div class="results-header">
      <div class="results-title">${title.toUpperCase()}</div>
      <div class="results-count">${deals.length} RESULTS</div>
    </div>

    <div class="sort-bar">
      <span class="sort-label">Sort by:</span>
      <button class="sort-btn active" onclick="sortDeals('discount', this)">Best Discount</button>
      <button class="sort-btn" onclick="sortDeals('price', this)">Lowest Price</button>
      <button class="sort-btn" onclick="sortDeals('nearby', this)">Nearest</button>
      <button class="sort-btn" onclick="sortDeals('expiry', this)">Ending Soon</button>
    </div>

    <div class="deals-grid" id="dealsGrid">
      ${deals.map((d, i) => dealCardHTML(d, i === bestIdx)).join('')}
    </div>`;
}

/**
 * Build the HTML string for one deal card.
 * Returns a string (not a DOM node) for fast bulk injection via innerHTML.
 *
 * @param {Object}  deal   - A DealResult object from the backend
 * @param {boolean} isBest - Whether to show the "BEST DEAL" ribbon
 */
function dealCardHTML(deal, isBest) {
  const discClass  = deal.discountPct >= 50 ? 'discount-high'
                   : deal.discountPct >= 25 ? 'discount-mid'
                   : 'discount-low';

  const savings    = (deal.priceWas - deal.priceNow).toFixed(2);

  // Stagger the fade-up animation so cards don't all appear at once
  const delay      = Math.random() * 0.3;

  return `
    <div class="deal-card${isBest ? ' best-deal' : ''}"
         style="animation-delay:${delay}s">

      ${isBest ? '<div class="best-deal-ribbon">BEST DEAL</div>' : ''}

      <div class="deal-card-top">
        <div class="store-badge">
          <div class="store-dot" style="background:${deal.storeColor || '#7c6bff'}"></div>
          ${escapeHtml(deal.store)}
        </div>
        <span class="discount-badge ${discClass}">-${deal.discountPct}%</span>
      </div>

      <div class="deal-card-body">
        <div class="deal-name">${escapeHtml(deal.name)}</div>
        <div class="deal-desc">${escapeHtml(deal.description)}</div>

        <div class="price-row">
          <span class="price-now">$${Number(deal.priceNow).toFixed(2)}</span>
          <span class="price-was">$${Number(deal.priceWas).toFixed(2)}</span>
          <span class="price-save">Save $${savings}</span>
        </div>

        <div class="deal-meta">
          <span class="meta-item">${deal.type === 'store' ? '📍' : '🌐'} ${escapeHtml(deal.distance)}</span>
          <span class="meta-item">⭐ ${escapeHtml(deal.rating)}</span>
          <span class="meta-item">${deal.inStock ? '✅ In Stock' : '⚠️ Limited'}</span>
        </div>
      </div>

      <div class="deal-footer">
        <span class="expiry">⏱ Expires: ${escapeHtml(deal.expiry)}</span>
        <button class="view-deal-btn"
                onclick="viewDeal('${escapeAttr(deal.store)}', '${escapeAttr(deal.name)}')">
          View Deal →
        </button>
      </div>

    </div>`;
}

// ── UI helpers ─────────────────────────────────────────────────────

function showLoading(text, sub) {
  document.getElementById('loadingText').textContent = text;
  document.getElementById('loadingSub').textContent = sub;
  document.getElementById('loadingState').removeAttribute('hidden');
  document.getElementById('dealsContainer').innerHTML = '';
}

function hideLoading() {
  document.getElementById('loadingState').setAttribute('hidden', '');
}

function showAiAnalysis(title, desc, tags) {
  document.getElementById('aiTitle').textContent = title;
  document.getElementById('aiDesc').textContent  = desc;
  document.getElementById('aiTags').innerHTML = tags
    .map(t => `<span class="ai-tag">${escapeHtml(t)}</span>`)
    .join('');
  document.getElementById('aiAnalysis').removeAttribute('hidden');
}

function hideAiAnalysis() {
  document.getElementById('aiAnalysis').setAttribute('hidden', '');
}

function showToast(msg) {
  const toast = document.getElementById('toast');
  document.getElementById('toastMsg').textContent = msg;
  toast.classList.add('show');
  clearTimeout(toast._timeout);
  toast._timeout = setTimeout(() => toast.classList.remove('show'), 3500);
}

function viewDeal(store, name) {
  showToast(`🔗 Opening deal at ${store}`);
  // In production: window.open(deal.url, '_blank')
  // For now we show a toast since we don't have real URLs
}

// ── Security helpers ───────────────────────────────────────────────
/**
 * Escape user-provided data before injecting into HTML.
 * Prevents XSS if Claude returns anything unexpected.
 */
function escapeHtml(str) {
  if (str == null) return '';
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

/**
 * Escape for use inside HTML attribute values (single-quoted onclick= strings).
 */
function escapeAttr(str) {
  if (str == null) return '';
  return String(str).replace(/'/g, "\\'").replace(/"/g, '\\"');
}