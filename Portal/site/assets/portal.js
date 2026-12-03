/*
 * Shared portal code: config, API calls, sign-in and the signed-in session. Loaded by every page before
 * that page's own script, and exposed as window.Portal.
 *
 * Session storage
 * ---------------
 * After sign-in the session ({ token, userId, username, expiresAt }) is kept in sessionStorage under
 * SESSION_KEY so every portal page can use it. sessionStorage is per browser tab, is cleared when the tab
 * closes, is readable only by pages on this site, and is never sent to a server automatically (unlike
 * cookies, so there's no CSRF exposure). The strict Content-Security-Policy in web.config only allows
 * scripts from this site, which protects it from injected scripts. It is never put in localStorage.
 * Expired tokens (the JWT's own "exp") are discarded on read.
 */
(function () {
  'use strict';

  var SESSION_KEY = 'portal.session';
  var EXPIRY_MARGIN_MS = 60 * 1000; // treat a token as expired a minute early, to allow for clock drift

  // The portal's root URL, worked out from this script's own address (assets/portal.js), so pages work at
  // any depth and under any IIS application path (e.g. /portal/ or /portal/account-deletion/).
  var ROOT = new URL('../', document.currentScript.src).href;

  var config = null;

  // ---------- Config ----------

  function loadConfig() {
    if (config) return Promise.resolve(config);
    return fetch(ROOT + 'config.json', { cache: 'no-store', credentials: 'same-origin' })
      .then(function (res) {
        if (!res.ok) throw new Error('config.json returned HTTP ' + res.status);
        return res.json();
      })
      .then(function (loaded) {
        config = loaded;
        applyConfigText();
        return config;
      });
  }

  // Fills any element marked data-config="appName" etc. with that config value, as plain text.
  function applyConfigText() {
    document.querySelectorAll('[data-config]').forEach(function (el) {
      var value = config[el.getAttribute('data-config')];
      if (typeof value === 'string') el.textContent = value;
    });
  }

  // Joins the API base and a path without dropping either part. A path starting with "/" would otherwise
  // resolve from the site root and lose a base like "/DndServer".
  function apiUrl(path) {
    return String(config.apiBaseUrl || '').replace(/\/+$/, '') + '/' + String(path).replace(/^\/+/, '');
  }

  // ---------- Networking ----------

  function request(method, path, options) {
    options = options || {};
    var controller = new AbortController();
    var timeout = setTimeout(function () { controller.abort(); }, (config.requestTimeoutSeconds || 20) * 1000);
    var headers = { 'Accept': 'application/json' };
    if (options.body) headers['Content-Type'] = 'application/json';
    if (options.token) headers['Authorization'] = 'Bearer ' + options.token;

    return fetch(apiUrl(path), {
      method: method,
      headers: headers,
      body: options.body ? JSON.stringify(options.body) : undefined,
      credentials: 'omit', // Token auth only; never send the main site's cookies.
      cache: 'no-store',
      signal: controller.signal
    }).then(function (res) {
      return res.text().then(function (text) {
        var data = null;
        try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
        return { status: res.status, ok: res.ok, data: data };
      });
    }).finally(function () { clearTimeout(timeout); });
  }

  function networkMessage(err) {
    if (err && err.name === 'AbortError') return 'The server took too long to answer. Please try again.';
    return "We couldn't reach the server. Check your internet connection and try again.";
  }

  function statusMessage(status) {
    if (status === 423) return 'This account is locked. Please try again later.';
    if (status === 429) return 'Too many attempts. Please wait a few minutes and try again.';
    if (status >= 500) return 'Something went wrong on our side. Please try again in a few minutes.';
    return 'Something went wrong. Please try again.';
  }

  // ---------- Token ----------

  // Reads the JWT's payload (no signature check: that's the server's job). Returns {} if unreadable.
  function decodeToken(token) {
    try {
      var part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
      while (part.length % 4) part += '=';
      var json = decodeURIComponent(atob(part).split('').map(function (c) {
        return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
      }).join(''));
      return JSON.parse(json) || {};
    } catch (e) {
      return {};
    }
  }

  // ---------- Session ----------

  function getSession() {
    var raw;
    try { raw = sessionStorage.getItem(SESSION_KEY); } catch (e) { return null; }
    if (!raw) return null;
    try {
      var s = JSON.parse(raw);
      if (!s || !s.token || !s.userId) throw new Error('incomplete');
      if (s.expiresAt && Date.now() > s.expiresAt - EXPIRY_MARGIN_MS) throw new Error('expired');
      return s;
    } catch (e) {
      clearSession();
      return null;
    }
  }

  function saveSession(token, userId, typedUsername) {
    var claims = decodeToken(token);
    var session = {
      token: token,
      userId: userId,
      // The server puts the username in the token; fall back to what was typed.
      username: claims.unique_name || claims.name ||
        claims['http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name'] || typedUsername,
      expiresAt: typeof claims.exp === 'number' ? claims.exp * 1000 : null
    };
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
    return session;
  }

  function clearSession() {
    try { sessionStorage.removeItem(SESSION_KEY); } catch (e) { /* storage unavailable */ }
  }

  /**
   * Signs in with the app's login endpoint and stores the session.
   * Resolves to { session } on success or { error: "message" } on failure. Never rejects.
   */
  function signIn(username, password) {
    return request('POST', config.loginPath, { body: { userName: username, password: password } })
      .then(function (res) {
        var d = res.data || {};
        if (res.ok && d.success && d.token && d.user) {
          return { session: saveSession(d.token, d.user, username) };
        }
        // The API answers 200 with success=false for a wrong username or password.
        if (res.ok || res.status === 400 || res.status === 401 || res.status === 403) {
          return { error: "That username and password don't match an account. Check them and try again." };
        }
        return { error: statusMessage(res.status) };
      })
      .catch(function (err) { return { error: networkMessage(err) }; });
  }

  /**
   * Asks the server whether the stored session is still valid (the account exists and the token matches).
   * Resolves to true, false, or null when the server couldn't be reached (so callers don't sign people
   * out over a network blip).
   */
  function checkSession(session) {
    var path = String(config.validateTokenPath).replace('{userId}', encodeURIComponent(session.userId));
    return request('GET', path, { token: session.token })
      .then(function (res) {
        if (res.ok && res.data && res.data.success) return true;
        if (res.status === 400 || res.status === 401 || res.status === 403) return false;
        return null;
      })
      .catch(function () { return null; });
  }

  // ---------- Navigation ----------

  // Only allows a portal-relative path such as "home/" or "account-deletion/", so ?next= can't send
  // people to another site.
  function safeNext(next) {
    if (!next || !/^[a-z0-9][a-z0-9\-\/]*$/i.test(next) || next.indexOf('//') !== -1) return null;
    return next;
  }

  function go(path) { window.location.assign(ROOT + (path || '')); }

  // Where the current page is, relative to the portal root (e.g. "home/").
  function currentPath() {
    var here = window.location.href.split(/[?#]/)[0];
    return here.indexOf(ROOT) === 0 ? here.slice(ROOT.length) : '';
  }

  function goToSignIn(reason) {
    var params = new URLSearchParams();
    var next = safeNext(currentPath());
    if (next) params.set('next', next);
    if (reason) params.set('reason', reason);
    var query = params.toString();
    window.location.replace(ROOT + (query ? '?' + query : ''));
  }

  /** For pages that need sign-in: returns the session, or sends the user to sign in and returns null. */
  function requireSession() {
    var session = getSession();
    if (!session) goToSignIn('signin');
    return session;
  }

  function signOut() {
    clearSession();
    window.location.replace(ROOT + '?reason=signedout');
  }

  // ---------- UI helpers ----------

  function showError(el, message) {
    el.textContent = message || '';
    el.hidden = !message;
  }

  function setBusy(button, busy, busyLabel) {
    if (busy) {
      button.dataset.label = button.textContent;
      button.textContent = busyLabel;
      button.disabled = true;
      button.setAttribute('aria-busy', 'true');
    } else {
      if (button.dataset.label) button.textContent = button.dataset.label;
      button.removeAttribute('aria-busy');
      button.disabled = false;
    }
  }

  function configError() {
    var el = document.getElementById('config-error');
    if (el) showError(el, "This page couldn't load its settings. Please refresh the page or try again later.");
  }

  window.Portal = {
    root: ROOT,
    loadConfig: loadConfig,
    config: function () { return config; },
    request: request,
    networkMessage: networkMessage,
    statusMessage: statusMessage,
    getSession: getSession,
    clearSession: clearSession,
    signIn: signIn,
    checkSession: checkSession,
    safeNext: safeNext,
    go: go,
    goToSignIn: goToSignIn,
    requireSession: requireSession,
    signOut: signOut,
    showError: showError,
    setBusy: setBusy,
    configError: configError
  };
})();
