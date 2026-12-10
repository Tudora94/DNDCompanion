// Browser test for the portal (sign-in, landing page, account deletion). Run through run.sh, which starts
// mock_server.py first.
const { chromium, devices } = require('playwright');
const BASE = 'http://127.0.0.1:' + process.argv[2];
const P = BASE + '/portal/';
const SHOTS = process.argv[3];
let failures = 0;
function check(cond, msg) { console.log((cond ? 'PASS ' : 'FAIL ') + msg); if (!cond) failures++; }

async function newPage(browser, options) {
  const ctx = await browser.newContext(options || { viewport: { width: 1100, height: 900 }, deviceScaleFactor: 2 });
  const page = await ctx.newPage();
  page.problems = [];
  // "Failed to load resource" is the browser logging the errors this test causes on purpose.
  page.on('console', m => { if (m.type() === 'error' && !m.text().startsWith('Failed to load resource')) page.problems.push(m.text()); });
  page.on('pageerror', e => page.problems.push(e.message));
  await page.addInitScript(() => document.addEventListener('securitypolicyviolation',
    e => console.error('CSP violation: ' + e.violatedDirective + ' ' + e.blockedURI)));
  return page;
}

const stored = page => page.evaluate(() => ({
  session: sessionStorage.getItem('portal.session'),
  local: localStorage.length,
  cookie: document.cookie
}));

async function signIn(page, user, password) {
  await page.waitForFunction(() => !document.getElementById('signin-button').disabled);
  await page.fill('#username', user);
  await page.fill('#password', password);
  await page.click('#signin-button');
}

(async () => {
  const browser = await chromium.launch();
  const allProblems = [];

  // ---------------- Sign-in and landing page ----------------
  const page = await newPage(browser);

  let resp = await page.goto(BASE + '/portal');
  check(page.url() === P, 'no-slash /portal redirects to /portal/');
  check(!!resp.headers()['content-security-policy'] && resp.headers()['x-frame-options'] === 'DENY', 'security headers on the sign-in page');
  check(/max-age=\d{8,}/.test(resp.headers()['strict-transport-security'] || ''), 'HSTS header on the sign-in page (#254)');
  await page.waitForFunction(() => !document.getElementById('signin-button').disabled);
  check((await page.title()) === 'Sign in – TTRPG Digital Companion', 'sign-in page title from config');
  check(await page.isVisible('a[href="account-deletion/"]'), 'sign-in page links to account deletion');
  await page.screenshot({ path: SHOTS + '/1-signin.png', fullPage: true });

  await page.click('#signin-button');
  check((await page.textContent('#signin-error')).includes('Enter your username'), 'empty sign-in shows an error');
  await signIn(page, 'alice', 'wrong');
  await page.waitForSelector('#signin-error:has-text("don\'t match")');
  check(await page.inputValue('#password') === '', 'password cleared after failed sign-in');

  await signIn(page, 'alice', 'pw');
  await page.waitForURL(P + 'home/');
  check(true, 'successful sign-in goes to home/');
  await page.waitForSelector('#content:not([hidden])');
  check((await page.textContent('#welcome-name')) === 'alice', 'landing page welcomes the user by name (from the token)');
  let s = await stored(page);
  const session = JSON.parse(s.session || '{}');
  check(session.token && session.userId === 42 && session.username === 'alice' && session.expiresAt > Date.now(),
    'session (token, userId, username, expiry) in sessionStorage');
  check(s.local === 0 && s.cookie === '', 'nothing in localStorage or cookies');
  await page.screenshot({ path: SHOTS + '/2-home.png', fullPage: true });

  await page.reload();
  await page.waitForSelector('#content:not([hidden])');
  check(page.url() === P + 'home/', 'still signed in after a reload');

  await page.goto(P);
  await page.waitForURL(P + 'home/');
  check(true, 'sign-in page skips to home/ when already signed in');

  // Account removed or token rejected by the server -> back to sign-in.
  await page.request.get(BASE + '/__revoke/42');
  await page.goto(P + 'home/');
  await page.waitForURL(/\/portal\/\?/);
  check(page.url().includes('reason=expired') && page.url().includes('next=home%2F'), 'server-rejected token sends you to sign in, keeping next=home/');
  check(await page.isVisible('#reason') && (await page.textContent('#reason')).includes('session has ended'), 'explains the session ended');
  check((await stored(page)).session === null, 'rejected session cleared');

  // Signed out, visiting home/ directly.
  await page.goto(P + 'home/');
  await page.waitForURL(/\/portal\/\?next=home%2F/);
  check(true, 'home/ without a session redirects to sign in with next=home/');
  await signIn(page, 'alice', 'pw');
  await page.waitForURL(P + 'home/');
  check(true, 'after sign-in, returns to next');

  // Sign out.
  await page.waitForSelector('#content:not([hidden])');
  await page.click('#signout-button');
  await page.waitForURL(/reason=signedout/);
  check((await stored(page)).session === null, 'sign out clears the session');
  check((await page.textContent('#reason')).includes('signed out'), 'sign-out message shown');

  // Open-redirect protection.
  await page.goto(P + '?next=' + encodeURIComponent('https://evil.example/'));
  await signIn(page, 'alice', 'pw');
  await page.waitForURL(P + 'home/');
  check(true, 'an off-site ?next= is ignored');
  await page.waitForSelector('#content:not([hidden])');
  await page.click('#signout-button');
  await page.waitForURL(/reason=signedout/);

  // Expired token in storage is discarded on read.
  const expired = (await (await page.request.get(BASE + '/__expired_token')).json()).token;
  await page.evaluate(t => sessionStorage.setItem('portal.session',
    JSON.stringify({ token: t, userId: 42, username: 'alice', expiresAt: Date.now() - 10000 })), expired);
  await page.goto(P + 'home/');
  await page.waitForURL(/\/portal\/\?next=home%2F/);
  check((await stored(page)).session === null, 'expired session discarded and user sent to sign in');

  // ---------------- Deletion while signed in to the portal ----------------
  await signIn(page, 'alice', 'pw');
  await page.waitForURL(P + 'home/');
  await page.waitForSelector('#content:not([hidden])');
  await page.click('a[href="../account-deletion/"]');
  await page.waitForURL(P + 'account-deletion/');
  await page.waitForSelector('#step-confirm:not([hidden])');
  check((await page.textContent('#signed-in-as')) === 'alice', 'deletion page reuses the portal session (no second sign-in)');
  check(await page.locator('#data-deleted li').count() === 5, 'disclosures rendered');
  check(await page.isDisabled('#delete-button'), 'delete disabled before typing');
  await page.fill('#confirm-input', 'delete');
  check(await page.isDisabled('#delete-button'), 'lowercase "delete" does not enable');
  await page.fill('#confirm-input', 'DELETE');
  check(await page.isEnabled('#delete-button'), '"DELETE" enables the button');
  await page.screenshot({ path: SHOTS + '/3-delete-confirm.png', fullPage: true });

  await page.click('#cancel-button');
  await page.waitForURL(P + 'home/');
  check((await stored(page)).session !== null, 'Cancel returns to home/ still signed in');

  await page.goto(P + 'account-deletion/');
  await page.waitForSelector('#step-confirm:not([hidden])');
  await page.click('#switch-account');
  await page.waitForSelector('#step-signin:not([hidden])');
  check((await stored(page)).session === null, '"Not you? Sign out" clears the session and shows sign-in');

  // Sign in on the deletion page itself (as someone arriving from the Play link would).
  await signIn(page, 'alice', 'pw');
  await page.waitForSelector('#step-confirm:not([hidden])');
  check((await stored(page)).session !== null, 'signing in on the deletion page also signs in to the portal');
  await page.fill('#confirm-input', 'DELETE');

  await page.request.get(BASE + '/__set_delete_status/500');
  await page.click('#delete-button');
  await page.waitForSelector('#delete-error:not([hidden])');
  check((await page.textContent('#delete-error')).includes('has not been deleted') && await page.isVisible('#step-confirm'),
    '500: error shown, still on confirm step');

  await page.route('**/DeleteAccount/**', r => r.abort('failed'));
  await page.click('#delete-button');
  await page.waitForSelector('#delete-error:has-text("couldn\'t reach")');
  check(true, 'network failure shows a connection message');
  await page.unroute('**/DeleteAccount/**');

  await page.request.get(BASE + '/__set_delete_status/200');
  await page.click('#delete-button');
  await page.waitForSelector('#step-done:not([hidden])');
  check(await page.evaluate(() => document.activeElement.id) === 'done-heading', 'deleted: confirmation shown and focused');
  check((await stored(page)).session === null, 'deleting clears the portal session');
  await page.screenshot({ path: SHOTS + '/4-deleted.png', fullPage: true });

  const state = await (await page.request.get(BASE + '/__state')).json();
  check(state.deleted.includes(42), 'mock API recorded the deletion');
  check(state.calls.filter(c => c[0] === 'DELETE').every(c => c[1] === '/DndServer/api/auth/DeleteAccount/42' && /^Bearer /.test(c[2])),
    'DELETE used /DndServer/api/auth/DeleteAccount/42 with a bearer token');
  check(state.calls.some(c => c[0] === 'GET' && c[1] === '/DndServer/api/auth/validateToken/42'), 'landing page checked the token with validateToken');
  check(state.calls.every(c => !c[3]), 'no cookies sent to the API');

  await page.goto(P + 'home/');
  await page.waitForURL(/\/portal\/\?next=home%2F/);
  await signIn(page, 'alice', 'pw');
  await page.waitForSelector('#signin-error:not([hidden])');
  check(true, 'deleted account can no longer sign in');
  allProblems.push(...page.problems);

  // ---------------- Privacy policy (public, for Google Play) ----------------
  const pp = await newPage(browser);
  resp = await pp.goto(P + 'privacy/');
  check(resp.status() === 200 && pp.url() === P + 'privacy/', 'privacy policy loads at /portal/privacy/ without signing in');
  check(!!resp.headers()['content-security-policy'], 'security headers on the privacy policy');
  check((await pp.title()) === 'Privacy policy – TTRPG Digital Companion', 'privacy policy title');
  check((await stored(pp)).session === null, 'privacy policy needs no session');
  const ppText = await pp.textContent('main');
  for (const phrase of ['What we collect', 'Email address', 'only a secure one-way hash', "don't sell, rent, trade or share",
    'People in your campaigns', 'How long we keep it', 'Children', 'Contact us'])
    check(ppText.includes(phrase), 'privacy policy covers: ' + phrase);
  check(await pp.isHidden('#contact-email'), 'no contact email shown while supportEmail is empty');
  check(await pp.isVisible('main a[href="../account-deletion/"]'), 'privacy policy links to account deletion');
  await pp.screenshot({ path: SHOTS + '/7-privacy.png', fullPage: true });

  // With supportEmail set, the contact email is added.
  await pp.route('**/config.json', async r => {
    const cfg = await (await r.fetch()).json();
    await r.fulfill({ json: { ...cfg, supportEmail: 'help@example.test' } });
  });
  await pp.reload();
  await pp.waitForSelector('#contact-email:not([hidden])');
  check((await pp.getAttribute('#contact-link', 'href')).startsWith('mailto:help@example.test?subject='), 'contact email from config.json');
  await pp.unroute('**/config.json');

  // Linked from the other pages.
  for (const path of ['', 'account-deletion/']) {
    await pp.goto(P + path);
    check(await pp.isVisible('a[href$="privacy/"]'), 'privacy policy linked from /portal/' + path);
  }
  allProblems.push(...pp.problems);

  // Readable with JavaScript off (it's a plain page, not one built by script).
  const noJs = await browser.newContext({ javaScriptEnabled: false });
  const nj = await noJs.newPage();
  await nj.goto(P + 'privacy/');
  check((await nj.textContent('main')).includes('What we collect') && await nj.isVisible('#collect-heading'),
    'privacy policy readable with JavaScript turned off');
  await noJs.close();

  // ---------------- Phone layout ----------------
  const phone = await newPage(browser, { ...devices['Pixel 7'] });
  for (const [path, name] of [['', '5-phone-signin'], ['account-deletion/', '6-phone-delete']]) {
    await phone.goto(P + path);
    await phone.waitForFunction(() => !document.getElementById('signin-button').disabled);
    check(!(await phone.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)), 'no horizontal scroll on a phone: /portal/' + path);
    await phone.screenshot({ path: SHOTS + '/' + name + '.png', fullPage: true });
  }
  await phone.goto(P + 'privacy/');
  check(!(await phone.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)), 'no horizontal scroll on a phone: /portal/privacy/');
  await phone.screenshot({ path: SHOTS + '/8-phone-privacy.png', fullPage: true });
  allProblems.push(...phone.problems);

  check(allProblems.length === 0, 'no console errors or CSP violations' + (allProblems.length ? ': ' + allProblems.join(' | ') : ''));
  await browser.close();
  console.log(failures ? `\n${failures} FAILED` : '\nALL PASSED');
  process.exit(failures ? 1 : 0);
})();
