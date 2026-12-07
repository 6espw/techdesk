#!/usr/bin/env node
/*
 * TechDesk browser regression tests (no extra dependencies).
 *
 * Starts a completely isolated environment, runs the checks in headless Chrome via the Chrome
 * DevTools Protocol and removes everything again:
 *   - a throw-away PostgreSQL container (Docker), filled with synthetic demo data;
 *   - the backend jar with random in-memory passwords and E-MAIL DELIVERY FORCED OFF;
 *   - a small static server for frontend/dist that forwards /api to the backend.
 * It never reads .env and never touches the development database.
 *
 * Prerequisites: Docker, Java 21, Chrome/Chromium, a built backend jar and frontend:
 *   cd backend && ./mvnw package -DskipTests      cd frontend && npm run build
 * Usage:
 *   npm run test:e2e                              # run all checks
 *   npm run test:e2e -- --screenshots ../docs/screenshots   # also save README screenshots
 * Environment: CHROME_PATH (optional) to point at a Chrome/Chromium binary.
 */
import { execFileSync, spawn } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { existsSync, mkdirSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { readFile } from 'node:fs/promises';
import { createServer, request } from 'node:http';
import { createServer as createNetServer } from 'node:net';
import { dirname, extname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const FRONTEND = resolve(HERE, '..');
const BACKEND = resolve(FRONTEND, '..', 'backend');
const TMP = join(HERE, '.tmp');
const screenshotArg = process.argv.indexOf('--screenshots');
const SCREENSHOT_DIR = screenshotArg > 0 ? resolve(process.argv[screenshotArg + 1]) : null;
const CONTAINER = `techdesk-e2e-${randomBytes(3).toString('hex')}`;
const DB_PASSWORD = randomBytes(18).toString('base64url');
const DEMO_PASSWORD = randomBytes(12).toString('base64url');
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const cleanup = [];

function freePort() {
  return new Promise((resolvePort) => {
    const server = createNetServer().listen(0, '127.0.0.1', () => {
      const { port } = server.address();
      server.close(() => resolvePort(port));
    });
  });
}

function findChrome() {
  const candidates = [process.env.CHROME_PATH,
    'C:/Program Files/Google/Chrome/Application/chrome.exe', 'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
    '/usr/bin/google-chrome', '/usr/bin/google-chrome-stable', '/usr/bin/chromium', '/usr/bin/chromium-browser',
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'];
  const found = candidates.find((path) => path && existsSync(path));
  if (!found) throw new Error('Chrome not found. Set CHROME_PATH.');
  return found;
}

function findJar() {
  const dir = join(BACKEND, 'target');
  // The newest jar, in case older versions are still in target/.
  const jar = existsSync(dir) && readdirSync(dir).filter((name) => /^techdesk-backend-.*\.jar$/.test(name))
    .sort((a, b) => statSync(join(dir, b)).mtimeMs - statSync(join(dir, a)).mtimeMs)[0];
  if (!jar) throw new Error('Backend jar missing. Run: cd backend && ./mvnw package -DskipTests');
  return join(dir, jar);
}

async function startDatabase() {
  execFileSync('docker', ['run', '-d', '--rm', '--name', CONTAINER, '-e', 'POSTGRES_DB=techdesk', '-e', 'POSTGRES_USER=techdesk',
    '-e', `POSTGRES_PASSWORD=${DB_PASSWORD}`, '-p', '127.0.0.1::5432', 'postgres:17-alpine'], { stdio: 'ignore' });
  cleanup.push(() => execFileSync('docker', ['stop', CONTAINER], { stdio: 'ignore' }));
  const port = Number(execFileSync('docker', ['port', CONTAINER, '5432']).toString().trim().split(':').pop());
  for (let i = 0; i < 60; i++) {
    try {
      execFileSync('docker', ['exec', CONTAINER, 'pg_isready', '-h', '127.0.0.1', '-U', 'techdesk'], { stdio: 'ignore' });
      return port;
    } catch {
      await sleep(1000);
    }
  }
  throw new Error('PostgreSQL did not start');
}

async function startBackend(dbPort, port) {
  // Only a few system variables are passed on, so developer settings (e.g. a loaded .env) cannot leak in.
  const keep = ['PATH', 'Path', 'SYSTEMROOT', 'SystemRoot', 'JAVA_HOME', 'TEMP', 'TMP', 'HOME', 'USERPROFILE', 'LANG'];
  const env = Object.fromEntries(keep.filter((name) => process.env[name]).map((name) => [name, process.env[name]]));
  Object.assign(env, {
    POSTGRES_HOST: '127.0.0.1', POSTGRES_PORT: String(dbPort), POSTGRES_DB: 'techdesk', POSTGRES_USER: 'techdesk',
    POSTGRES_PASSWORD: DB_PASSWORD, SERVER_PORT: String(port), TECHDESK_DEMO_DATA_ENABLED: 'true', TECHDESK_DEMO_PASSWORD: DEMO_PASSWORD,
    TECHDESK_MAIL_ENABLED: 'false', TECHDESK_SMTP_HOST: '', TECHDESK_SMTP_USERNAME: '', TECHDESK_SMTP_PASSWORD: '',
    TECHDESK_MAIL_ALLOWED_RECIPIENTS: '', TECHDESK_LOCAL_ACCOUNTS: '', TECHDESK_ESCALATION_EMAIL_ENABLED: 'false',
  });
  const java = spawn('java', ['-jar', findJar()], { env, stdio: ['ignore', 'pipe', 'pipe'] });
  let log = '';
  java.stdout.on('data', (chunk) => { log += chunk; });
  java.stderr.on('data', (chunk) => { log += chunk; });
  cleanup.push(() => java.kill());
  for (let i = 0; i < 90; i++) {
    if (log.includes('Started TechDeskApplication')) return;
    if (java.exitCode !== null) throw new Error(`Backend stopped:\n${log.slice(-2000)}`);
    await sleep(1000);
  }
  throw new Error('Backend did not start');
}

function startStaticServer(port, apiPort) {
  const dist = join(FRONTEND, 'dist');
  if (!existsSync(join(dist, 'index.html'))) throw new Error('frontend/dist missing. Run: npm run build');
  const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.png': 'image/png' };
  const server = createServer(async (req, res) => {
    if (req.url.startsWith('/api')) {
      const proxy = request({ host: '127.0.0.1', port: apiPort, path: req.url, method: req.method, headers: req.headers }, (up) => {
        res.writeHead(up.statusCode, up.headers);
        up.pipe(res);
      });
      proxy.on('error', () => { res.writeHead(502); res.end(); });
      req.pipe(proxy);
      return;
    }
    const path = new URL(req.url, 'http://x').pathname.split('/').filter((part) => part && part !== '..').join('/');
    let file = join(dist, path || 'index.html');
    let body;
    try { body = await readFile(file); } catch { file = join(dist, 'index.html'); body = await readFile(file); }
    res.writeHead(200, { 'content-type': types[extname(file)] ?? 'application/octet-stream' });
    res.end(body);
  }).listen(port, '127.0.0.1');
  cleanup.push(() => server.close());
}

/** Minimal API client with cookie and CSRF handling (a second browser session for the tests). */
class ApiSession {
  constructor(base) { this.base = base; this.cookies = {}; }
  async call(method, path, body) {
    if (method !== 'GET' && !this.cookies['XSRF-TOKEN']) await this.call('GET', '/api/auth/csrf');
    const response = await fetch(this.base + path, {
      method,
      headers: { 'content-type': 'application/json', cookie: Object.entries(this.cookies).map(([k, v]) => `${k}=${v}`).join('; '),
        ...(method !== 'GET' ? { 'X-XSRF-TOKEN': this.cookies['XSRF-TOKEN'] } : {}) },
      body: body ? JSON.stringify(body) : undefined,
    });
    for (const cookie of response.headers.getSetCookie()) {
      const [pair] = cookie.split(';');
      const [name, value] = pair.split('=');
      if (value) this.cookies[name] = value; else delete this.cookies[name];
    }
    const text = await response.text();
    return { status: response.status, body: text ? JSON.parse(text) : null };
  }
  async login(email, password = DEMO_PASSWORD) {
    const result = await this.call('POST', '/api/auth/login', { email, password });
    await this.call('GET', '/api/auth/csrf');
    return result;
  }
}

async function runBrowserChecks(app) {
  const debugPort = await freePort();
  mkdirSync(TMP, { recursive: true });
  const chrome = spawn(findChrome(), ['--headless=new', `--remote-debugging-port=${debugPort}`, '--window-size=1440,900',
    `--user-data-dir=${join(TMP, 'chrome-profile')}`, '--no-first-run', '--no-sandbox', 'about:blank'], { stdio: 'ignore' });
  cleanup.push(() => chrome.kill());
  let target;
  for (let i = 0; i < 50 && !target; i++) {
    await sleep(200);
    try { target = (await (await fetch(`http://127.0.0.1:${debugPort}/json/list`)).json()).find((t) => t.type === 'page'); } catch { /* starting */ }
  }
  const ws = new WebSocket(target.webSocketDebuggerUrl);
  await new Promise((r) => ws.addEventListener('open', r));
  cleanup.push(() => ws.close());

  let nextId = 0;
  const pending = new Map();
  const problems = [];
  const failedRequests = [];
  const expectedFailures = ['401 /api/auth/me'];
  ws.addEventListener('message', ({ data }) => {
    const msg = JSON.parse(data);
    if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); }
    if (msg.method === 'Runtime.exceptionThrown') problems.push(`exception: ${msg.params.exceptionDetails.exception?.description ?? msg.params.exceptionDetails.text}`);
    if (msg.method === 'Runtime.consoleAPICalled' && ['error', 'warning'].includes(msg.params.type)) problems.push(`console.${msg.params.type}: ${msg.params.args.map((a) => a.value ?? a.description).join(' ')}`);
    if (msg.method === 'Network.responseReceived' && msg.params.response.status >= 400) {
      const entry = `${msg.params.response.status} ${msg.params.response.url.replace(app, '')}`;
      if (!expectedFailures.some((pattern) => entry.startsWith(pattern))) failedRequests.push(entry);
    }
  });
  const send = (method, params = {}) => new Promise((r) => { const id = ++nextId; pending.set(id, r); ws.send(JSON.stringify({ id, method, params })); });
  const evaluate = async (expression) => (await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })).result?.result?.value;
  await send('Runtime.enable');
  await send('Page.enable');
  await send('Network.enable');

  const results = [];
  const waitFor = async (expression, timeout = 10000) => {
    for (const start = Date.now(); Date.now() - start < timeout; await sleep(150)) if (await evaluate(expression)) return true;
    return false;
  };
  const check = async (name, expression, timeout) => {
    const ok = await waitFor(expression, timeout);
    results.push({ ok, name });
    console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}`);
  };
  const assert = (name, ok) => { results.push({ ok, name }); console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}`); };
  const text = (value) => `document.body.textContent.includes(${JSON.stringify(value)})`;
  const goto = async (path) => { await send('Page.navigate', { url: app + path }); await sleep(500); };
  const shot = async (name) => {
    if (!SCREENSHOT_DIR) return;
    await sleep(600);
    writeFileSync(join(SCREENSHOT_DIR, `${name}.png`), Buffer.from((await send('Page.captureScreenshot')).result.data, 'base64'));
  };
  const SET = `(selector, value) => { const el = document.querySelector(selector);
    const proto = el.tagName === 'SELECT' ? HTMLSelectElement : el.tagName === 'TEXTAREA' ? HTMLTextAreaElement : HTMLInputElement;
    Object.getOwnPropertyDescriptor(proto.prototype, 'value').set.call(el, value);
    el.dispatchEvent(new Event(el.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true })); }`;
  const clickButton = (label) => evaluate(`[...document.querySelectorAll('button')].find((b) => b.textContent.trim() === ${JSON.stringify(label)})?.click()`);
  const key = async (name, code, modifiers = 0) => {
    const vk = { Enter: 13, Escape: 27, Tab: 9, k: 75 }[name];
    await send('Input.dispatchKeyEvent', { type: 'keyDown', key: name, code, modifiers, windowsVirtualKeyCode: vk, text: name === 'Enter' ? '\r' : undefined });
    await send('Input.dispatchKeyEvent', { type: 'keyUp', key: name, code, modifiers, windowsVirtualKeyCode: vk });
  };
  const COUNT_WRITES = `(() => { if (!window.__writes) { window.__writes = []; const original = window.fetch;
    window.fetch = (url, options = {}) => { if (options.method && options.method !== 'GET') window.__writes.push(options.method + ' ' + url); return original(url, options); }; }
    window.__writes.length = 0; })()`;
  const login = async (email) => {
    await goto('/login');
    await waitFor(`!!document.querySelector('#email')`);
    await evaluate(`(${SET})('#email', ${JSON.stringify(email)}); (${SET})('#password', ${JSON.stringify(DEMO_PASSWORD)});`);
    await sleep(100);
    await evaluate(`document.querySelector('form button[type=submit]').click()`);
    await waitFor(`location.pathname !== '/login'`);
  };
  const logout = async () => {
    await evaluate(`[...document.querySelectorAll('aside button')].find((b) => b.textContent.includes('Sign out'))?.click()`);
    await waitFor(`location.pathname === '/login'`);
  };

  // Synthetic data from a second session: enough open tickets to page the Kanban column.
  const technician = new ApiSession(app);
  await technician.login('sam.taylor@example.com');
  for (let i = 1; i <= 26; i++) {
    await technician.call('POST', '/api/tickets', { title: `Synthetic board ticket ${i}`, description: 'Created by the regression test', priority: 'LOW', categoryId: 1 });
  }

  // --- Login page and session handling ---------------------------------------------------------
  await goto('/tickets');
  await check('protected route redirects to login', `location.pathname === '/login'`);
  await shot('login');
  await login('admin@example.com');

  // --- Dashboard ------------------------------------------------------------------------------
  await check('dashboard: KPIs, trend chart and range filter', `${text('Open tickets')} && ${text('Ticket trend')} && !!document.querySelector('[aria-label="Date range"]')`);
  await shot('dashboard');
  await clickButton('7 days');
  await check('dashboard: range filter updates URL', `location.search.includes('range=7')`);
  const resolvedKpi = await evaluate(`Number([...document.querySelectorAll('a')].find((a) => a.textContent.includes('Resolved') && a.getAttribute('href').includes('resolved')).querySelector('p.tabular-nums').textContent)`);
  await evaluate(`[...document.querySelectorAll('a')].find((a) => a.textContent.includes('Resolved') && a.getAttribute('href').includes('resolved')).click()`);
  await check('dashboard: Resolved KPI opens the tickets it counts', `location.search.includes('resolvedSince=') && ${text('Resolved since')}`);
  await check('dashboard: Resolved KPI count equals list size', `(document.querySelectorAll('tbody tr').length || (document.body.textContent.includes('No matching tickets') ? 0 : -1)) === ${resolvedKpi}`);
  await goto('/dashboard');
  await evaluate(`[...document.querySelectorAll('a')].find((a) => a.textContent.includes('Open tickets')).click()`);
  await check('dashboard: Open KPI opens unresolved tickets only', `location.search.includes('open=true') && document.querySelectorAll('tbody tr').length > 0 && ![...document.querySelectorAll('tbody tr')].some((tr) => /Resolved|Closed/.test(tr.innerText))`);
  await shot('tickets');

  // --- Kanban: confirmation, cancel, failure, load more -------------------------------------
  await goto('/tickets?view=kanban');
  await check('kanban: five status columns', `document.querySelectorAll('[aria-label="Ticket board"] > section').length === 5`);
  await check('kanban: "Load more" instead of a silent limit', `[...document.querySelectorAll('[aria-label="Ticket board"] button')].some((b) => b.textContent.includes('more'))`);
  const openColumnCount = () => evaluate(`document.querySelector('[aria-label="Ticket board"] > section[aria-label^="Open"]').querySelectorAll('li[draggable]').length`);
  const before = await openColumnCount();
  await evaluate(`[...document.querySelectorAll('[aria-label="Ticket board"] > section[aria-label^="Open"] button')].find((b) => b.textContent.includes('more')).click()`);
  await sleep(1500);
  assert('kanban: "Load more" shows further tickets', (await openColumnCount()) > before);
  await shot('kanban');
  const columnOf = (id) => `([...document.querySelectorAll('[aria-label="Ticket board"] > section')].find((s) => [...s.querySelectorAll('li a')].some((a) => a.getAttribute('href') === '/tickets/${id}'))?.getAttribute('aria-label') ?? '')`;
  const ticketId = await evaluate(`Number(document.querySelector('[aria-label="Ticket board"] > section[aria-label^="Open"] li a').getAttribute('href').split('/').pop())`);
  await evaluate(COUNT_WRITES);
  const drag = (id, to) => `(async () => { const pause = () => new Promise((r) => setTimeout(r, 80));
    const card = [...document.querySelectorAll('li[draggable=true]')].find((li) => li.querySelector('a').getAttribute('href') === '/tickets/${id}');
    const column = document.querySelector('[aria-label="Ticket board"] > section[aria-label^="${to}"]'); const dt = new DataTransfer();
    card.dispatchEvent(new DragEvent('dragstart', { bubbles: true, dataTransfer: dt })); await pause();
    column.dispatchEvent(new DragEvent('dragover', { bubbles: true, cancelable: true, dataTransfer: dt })); await pause();
    column.dispatchEvent(new DragEvent('drop', { bubbles: true, cancelable: true, dataTransfer: dt })); await pause(); })()`;
  await evaluate(drag(ticketId, 'In progress'));
  await check('kanban: drop asks for confirmation', `${text('Change ticket status?')} && ${columnOf(ticketId)}.startsWith('In progress')`);
  await clickButton('Cancel');
  await check('kanban: cancel restores card, nothing saved', `!${text('Change ticket status?')} && ${columnOf(ticketId)}.startsWith('Open') && window.__writes.length === 0`);
  await evaluate(`window.__realFetch = window.__realFetch ?? window.fetch; window.fetch = (url, options = {}) => options.method === 'PUT'
    ? Promise.resolve(new Response(JSON.stringify({ detail: 'Simulated failure' }), { status: 500, headers: { 'content-type': 'application/json' } }))
    : window.__realFetch(url, options);`);
  await evaluate(drag(ticketId, 'In progress'));
  await waitFor(text('Change ticket status?'));
  await clickButton('Move to In progress');
  await check('kanban: failed request restores card', `${text('was not moved')} && ${columnOf(ticketId)}.startsWith('Open')`);
  await evaluate(`window.fetch = window.__realFetch`);
  await evaluate(drag(ticketId, 'In progress'));
  await waitFor(text('Change ticket status?'));
  await clickButton('Move to In progress');
  await check('kanban: confirmed move is saved', `${text('moved to In progress')} && ${columnOf(ticketId)}.startsWith('In progress')`);

  // --- Ticket detail: Apply, unsaved changes, timeline ---------------------------------------
  await goto('/tickets/1');
  await waitFor(`!!document.querySelector('#assignee')`);
  await evaluate(COUNT_WRITES);
  const other = await evaluate(`[...document.querySelector('#assignee').options].map((o) => o.value).find((v) => v && v !== document.querySelector('#assignee').value)`);
  await evaluate(`(${SET})('#assignee', '${other}')`);
  await sleep(600);
  await check('detail: selecting a technician does not save', `window.__writes.length === 0 && !document.querySelector('[title="Save the selected changes"]').disabled`);
  await evaluate(`[...document.querySelectorAll('aside a')].find((a) => a.textContent.includes('Assets')).click()`);
  await check('detail: leaving with pending changes asks first', text('Discard unsaved changes?'));
  await clickButton('Cancel');
  await check('detail: cancel keeps page and selection', `location.pathname === '/tickets/1' && document.querySelector('#assignee').value === '${other}'`);
  await clickButton('Apply');
  await check('detail: Apply saves exactly once', `${text('Ticket #1 updated.')} && window.__writes.filter((w) => w.includes('/assignee')).length === 1`);
  await check('detail: timeline with internal note label', `${text('Internal note · staff only')} && ${text('Assignment')}`);
  await evaluate(`(${SET})('#body', 'Regression test: please restart the device')`);
  await sleep(100);
  await clickButton('Add comment');
  await check('detail: comment added', text('Comment added.'));
  await shot('ticket-detail');

  // --- Search, dialogs, theme -----------------------------------------------------------------
  await key('k', 'KeyK', 2);
  await waitFor(`!!document.querySelector('[role=combobox]')`);
  await evaluate(`(${SET})('[role=combobox]', '10.20.0.10')`);
  await check('search: asset found by IP address', `${text('TD-SRV-0001')} && ${text('Network: 10.20.0.10')}`);
  for (let i = 0; i < 6; i++) await key('Tab', 'Tab');
  await check('dialog: focus stays inside', `!!document.activeElement.closest('[role=dialog]')`);
  await key('Escape', 'Escape');
  await check('dialog: Escape closes', `!document.querySelector('[role=dialog]')`);
  await evaluate(`document.querySelector('[aria-label="Dark theme"]').click()`);
  await goto('/dashboard');
  await check('theme: dark mode persists after reload', `document.documentElement.classList.contains('dark')`);
  await waitFor(text('Ticket trend'));
  await shot('dashboard-dark');
  await evaluate(`document.querySelector('[aria-label="Light theme"]').click()`);
  await goto('/assets');
  await waitFor(text('TD-SWI-0001'));
  await shot('assets');

  // --- Automatic refresh ----------------------------------------------------------------------
  await goto('/tickets');
  await waitFor(`document.querySelectorAll('tbody tr').length > 0`);
  await technician.call('POST', '/api/tickets', { title: 'Regression polling ticket', description: 'Second session', priority: 'LOW', categoryId: 1 });
  await check('auto-refresh: list shows a ticket created elsewhere', text('Regression polling ticket'), 45000);
  await logout();

  // --- Regular user ---------------------------------------------------------------------------
  await login('riley.chen@example.com');
  await check('user: lands on own tickets', `location.pathname === '/tickets' && ${text('My tickets')}`);
  await check('user: bell shows unread notifications', `/Notifications, [1-9]/.test(document.querySelector('header [aria-haspopup]')?.getAttribute('aria-label') ?? '')`);
  await goto('/inbox');
  await check('notification center lists notifications', `document.querySelectorAll('main li').length > 0`);
  await shot('notifications');
  await goto('/tickets/1');
  await check('user: no internal notes, no workflow', `${text('Timeline')} && !${text('Internal note')} && !${text('Workflow')}`);
  expectedFailures.push('404 /api/tickets/2', '403 /api/dashboard');
  await goto('/tickets/2');
  await check("user: other user's ticket is not found", text('Ticket not found'));
  await goto('/dashboard');
  await check('user: dashboard restricted', text('Access restricted'));
  await send('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await goto('/tickets');
  await check('mobile: ticket cards instead of a wide table', `document.querySelectorAll('main ul li a[href^="/tickets/"]').length > 0 && document.documentElement.scrollWidth <= 392`);
  await send('Emulation.clearDeviceMetricsOverride');

  // --- Security regressions via the API -------------------------------------------------------
  const admin = new ApiSession(app);
  await admin.login('admin@example.com');
  const samId = (await admin.call('GET', '/api/users?search=sam.taylor')).body.content[0].id;
  const sam = new ApiSession(app);
  await sam.login('sam.taylor@example.com');
  await admin.call('PUT', `/api/users/${samId}`, { fullName: 'Sam Taylor', role: 'USER', department: 'IT', active: true });
  assert('security: role change ends existing sessions', (await sam.call('GET', '/api/auth/me')).status === 401);
  await admin.call('PUT', `/api/users/${samId}`, { fullName: 'Sam Taylor', role: 'TECHNICIAN', department: 'IT', active: true });
  await sam.login('sam.taylor@example.com');
  await admin.call('PUT', `/api/users/${samId}/password`, { password: DEMO_PASSWORD });
  assert('security: password reset ends existing sessions', (await sam.call('GET', '/api/auth/me')).status === 401);
  const guesser = new ApiSession(app);
  const attempts = [];
  for (let i = 0; i < 6; i++) attempts.push((await guesser.login('no-such-user@example.com', 'wrong-password')).status);
  assert('security: repeated failed logins are throttled (429), also for unknown accounts', attempts.slice(0, 5).every((s) => s === 401) && attempts[5] === 429);

  console.log(problems.length ? `PROBLEMS:\n${problems.join('\n')}` : 'No browser errors, warnings or exceptions.');
  console.log(failedRequests.length ? `UNEXPECTED FAILED REQUESTS:\n${failedRequests.join('\n')}` : 'No unexpected failed API requests.');
  return results.every((r) => r.ok) && problems.length === 0 && failedRequests.length === 0 ? results.length : -1;
}

let exitCode = 1;
try {
  if (SCREENSHOT_DIR) mkdirSync(SCREENSHOT_DIR, { recursive: true });
  const [apiPort, appPort] = [await freePort(), await freePort()];
  console.log('Starting isolated PostgreSQL, backend (e-mail disabled) and frontend…');
  const dbPort = await startDatabase();
  await startBackend(dbPort, apiPort);
  startStaticServer(appPort, apiPort);
  const passed = await runBrowserChecks(`http://127.0.0.1:${appPort}`);
  console.log(passed > 0 ? `\nAll ${passed} checks passed.` : '\nSome checks failed.');
  exitCode = passed > 0 ? 0 : 1;
} catch (error) {
  console.error(error.message);
} finally {
  for (const step of cleanup.reverse()) {
    try { step(); } catch { /* already stopped */ }
  }
  await sleep(500);
  rmSync(TMP, { recursive: true, force: true });
}
process.exit(exitCode);
