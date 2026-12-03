// Browser test for the account deletion page. Run through run.sh, which starts mock_server.py first.
const { chromium, devices } = require('playwright');
const BASE = 'http://127.0.0.1:' + process.argv[2];
const SHOTS = process.argv[3];
let failures = 0;
function check(cond, msg) { console.log((cond ? 'PASS ' : 'FAIL ') + msg); if (!cond) failures++; }

(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: 1100, height: 900 }, deviceScaleFactor: 2 });
  const page = await ctx.newPage();
  const problems = [];
  // "Failed to load resource" is the browser logging the 500 and dropped connection this test causes on purpose.
  page.on('console', m => { if (m.type() === 'error' && !m.text().startsWith('Failed to load resource')) problems.push('console: ' + m.text()); });
  page.on('pageerror', e => problems.push('pageerror: ' + e.message));
  await page.addInitScript(() => document.addEventListener('securitypolicyviolation', e => console.error('CSP violation: ' + e.violatedDirective + ' ' + e.blockedURI)));

  // 1. Landing loads under the sub-path without the trailing slash too.
  const resp = await page.goto(BASE + '/account-deletion');
  check(page.url().endsWith('/account-deletion/'), 'no-slash URL redirects to /account-deletion/');
  check(resp.headers()['content-security-policy'] !== undefined, 'CSP header present');
  check(resp.headers()['x-frame-options'] === 'DENY' && resp.headers()['x-content-type-options'] === 'nosniff', 'X-Frame-Options and nosniff present');
  await page.waitForFunction(() => document.querySelectorAll('#data-deleted li').length > 0);
  const h1 = await page.textContent('h1');
  check(h1.includes('TTRPG Digital Companion'), 'h1 shows app name: ' + h1.trim());
  check((await page.textContent('.byline')).includes('Tudor Enterprises'), 'developer name shown');
  check((await page.textContent('#retention-period')).startsWith('None stored'), 'retention period shown');
  check(await page.locator('#how-to-delete li').count() === 4, 'how-to-delete steps rendered');
  check(await page.isHidden('#support'), 'support section hidden when supportEmail is empty');
  check(await page.title() === 'Delete your TTRPG Digital Companion account – Tudor Enterprises', 'title from config');
  await page.screenshot({ path: SHOTS + '/1-landing-desktop.png', fullPage: true });

  // 2. Validation and wrong password.
  await page.waitForFunction(() => !document.getElementById('signin-button').disabled);
  await page.click('#signin-button');
  check((await page.textContent('#signin-error')).includes('Enter your username'), 'empty form shows an error');
  await page.fill('#username', 'alice'); await page.fill('#password', 'wrong');
  await page.click('#signin-button');
  await page.waitForSelector('#signin-error:has-text("don\'t match")');
  check(await page.inputValue('#password') === '', 'password cleared after failed sign-in');

  // 3. Sign in.
  await page.fill('#password', 'pw');
  await page.click('#signin-button');
  await page.waitForSelector('#step-confirm:not([hidden])');
  check((await page.textContent('#signed-in-as')) === 'alice', 'shows signed-in username');
  check(await page.isDisabled('#delete-button'), 'delete disabled before typing');
  await page.fill('#confirm-input', 'delete');
  check(await page.isDisabled('#delete-button'), 'lowercase "delete" does not enable');
  await page.fill('#confirm-input', 'DELETE');
  check(await page.isEnabled('#delete-button'), '"DELETE" enables the button');
  const storage = await page.evaluate(() => [localStorage.length, sessionStorage.length, document.cookie]);
  check(storage[0] === 0 && storage[1] === 0 && storage[2] === '', 'nothing in localStorage, sessionStorage or cookies');
  await page.screenshot({ path: SHOTS + '/2-confirm-desktop.png', fullPage: true });

  // 4. Cancel signs out.
  await page.click('#cancel-button');
  await page.waitForSelector('#step-signin:not([hidden])');
  check(await page.inputValue('#password') === '', 'cancel returns to sign-in');

  // 5. Server error on delete keeps the user on the confirm step.
  await page.fill('#username', 'alice'); await page.fill('#password', 'pw');
  await page.click('#signin-button');
  await page.waitForSelector('#step-confirm:not([hidden])');
  await page.fill('#confirm-input', 'DELETE');
  await page.request.get(BASE + '/__set_delete_status/500');
  await page.click('#delete-button');
  await page.waitForSelector('#delete-error:not([hidden])');
  check((await page.textContent('#delete-error')).includes('has not been deleted'), '500 shows an error and says nothing was deleted');
  check(await page.isVisible('#step-confirm'), 'still on confirm step after 500');

  // 6. Network failure.
  await page.route('**/DeleteAccount/**', r => r.abort('failed'));
  await page.click('#delete-button');
  await page.waitForSelector('#delete-error:has-text("couldn\'t reach")');
  check(true, 'network failure shows a connection message');
  await page.unroute('**/DeleteAccount/**');

  // 7. Successful delete.
  await page.request.get(BASE + '/__set_delete_status/200');
  await page.click('#delete-button');
  await page.waitForSelector('#step-done:not([hidden])');
  check(await page.isHidden('#step-confirm') && await page.isHidden('#step-signin'), 'form hidden after deletion');
  check(await page.evaluate(() => document.activeElement.id) === 'done-heading', 'focus moves to the confirmation heading');
  await page.screenshot({ path: SHOTS + '/3-done-desktop.png', fullPage: true });

  const state = await (await page.request.get(BASE + '/__state')).json();
  const dels = state.calls.filter(c => c[0] === 'DELETE');
  check(dels.every(c => c[1] === '/DndServer/api/auth/DeleteAccount/42' && c[2] === 'Bearer tok-alice'), 'DELETE went to /DndServer/api/auth/DeleteAccount/42 with the bearer token');
  check(state.calls.every(c => !c[3]), 'no cookies sent to the API');
  check(state.calls.find(c => c[0] === 'POST')[2].userName === 'alice', 'login body uses userName/password');
  check(state.deleted.includes(42), 'mock API recorded the deletion');

  // 8. Deleted account can't sign in again.
  await page.goto(BASE + '/account-deletion/');
  await page.waitForFunction(() => !document.getElementById('signin-button').disabled);
  await page.fill('#username', 'alice'); await page.fill('#password', 'pw');
  await page.click('#signin-button');
  await page.waitForSelector('#signin-error:not([hidden])');
  check(true, 'deleted account gets the "don\'t match" message');

  // 9. Phone layout.
  const phone = await browser.newContext({ ...devices['Pixel 7'] });
  const p2 = await phone.newPage();
  await p2.goto(BASE + '/account-deletion/');
  await p2.waitForFunction(() => document.querySelectorAll('#data-deleted li').length > 0);
  const overflow = await p2.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
  check(!overflow, 'no horizontal scrolling on a phone');
  await p2.screenshot({ path: SHOTS + '/4-landing-phone.png', fullPage: true });

  check(problems.length === 0, 'no console errors or CSP violations' + (problems.length ? ': ' + problems.join(' | ') : ''));
  await browser.close();
  console.log(failures ? `\n${failures} FAILED` : '\nALL PASSED');
  process.exit(failures ? 1 : 0);
})();
