/*
 * Account deletion page.
 *
 * Flow: load config.json -> show disclosures -> sign in (POST login) -> type DELETE -> DELETE account -> done.
 *
 * The auth token is held only in the `session` variable below: never in localStorage, sessionStorage
 * or cookies. It is cleared when deletion succeeds, when the user cancels, and when the page is left.
 */
(function () {
  'use strict';

  var CONFIRM_WORD = 'DELETE';

  var config = null;
  var session = null; // { token, userId, username } while signed in; null otherwise.

  function $(id) { return document.getElementById(id); }

  // ---------- Config ----------

  function loadConfig() {
    // Relative URL, so it resolves under the sub-application path (e.g. /account-deletion/config.json).
    return fetch('config.json', { cache: 'no-store', credentials: 'same-origin' })
      .then(function (res) {
        if (!res.ok) throw new Error('config.json returned HTTP ' + res.status);
        return res.json();
      });
  }

  function setText(selector, text) {
    document.querySelectorAll(selector).forEach(function (el) { el.textContent = text; });
  }

  function fillList(id, items) {
    var list = $(id);
    list.textContent = '';
    (items || []).forEach(function (item) {
      var li = document.createElement('li');
      li.textContent = item; // textContent, never innerHTML: config text is shown as plain text.
      list.appendChild(li);
    });
  }

  function renderConfig() {
    setText('[data-config="appName"]', config.appName);
    setText('[data-config="developerName"]', config.developerName);
    document.title = 'Delete your ' + config.appName + ' account – ' + config.developerName;

    fillList('how-to-delete', config.howToDelete);
    fillList('data-deleted', config.dataDeleted);
    fillList('data-retained', config.dataRetained);
    $('retention-period').textContent = config.retentionPeriod || '';
    $('deletion-timeframe').textContent = config.deletionTimeframe || '';

    if (config.supportEmail) {
      var link = $('support-link');
      link.textContent = config.supportEmail;
      link.href = 'mailto:' + encodeURIComponent(config.supportEmail).replace(/%40/g, '@') +
        '?subject=' + encodeURIComponent('Delete my ' + config.appName + ' account');
      $('support').hidden = false;
    }
  }

  // Joins the API base and a path without dropping either part. A path starting with "/" would otherwise
  // resolve from the site root and lose a base like "/DndServer".
  function apiUrl(path) {
    return String(config.apiBaseUrl || '').replace(/\/+$/, '') + '/' + String(path).replace(/^\/+/, '');
  }

  // ---------- UI helpers ----------

  function showStep(id, headingId) {
    document.querySelectorAll('[data-step]').forEach(function (el) { el.hidden = el.id !== id; });
    var heading = $(headingId);
    if (heading) heading.focus();
  }

  function showError(id, message) {
    var el = $(id);
    el.textContent = message || '';
    el.hidden = !message;
  }

  function announce(message) { $('status').textContent = message; }

  function setBusy(button, busy, busyLabel) {
    if (busy) {
      button.dataset.label = button.textContent;
      button.textContent = busyLabel;
      button.disabled = true;
      button.setAttribute('aria-busy', 'true');
    } else {
      if (button.dataset.label) button.textContent = button.dataset.label;
      button.removeAttribute('aria-busy');
    }
  }

  // ---------- Networking ----------

  function request(method, url, options) {
    var controller = new AbortController();
    var timeout = setTimeout(function () { controller.abort(); }, (config.requestTimeoutSeconds || 20) * 1000);
    var headers = { 'Accept': 'application/json' };
    if (options.body) headers['Content-Type'] = 'application/json';
    if (options.token) headers['Authorization'] = 'Bearer ' + options.token;

    return fetch(url, {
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

  // Turns a failed fetch (network, CORS, timeout) into a message.
  function networkMessage(err) {
    if (err && err.name === 'AbortError') {
      return 'The server took too long to answer. Please try again.';
    }
    return "We couldn't reach the server. Check your internet connection and try again.";
  }

  // Messages for HTTP statuses shared by both calls.
  function statusMessage(status) {
    if (status === 423) return 'This account is locked. Please try again later.';
    if (status === 429) return 'Too many attempts. Please wait a few minutes and try again.';
    if (status >= 500) return 'Something went wrong on our side. Please try again in a few minutes.';
    return 'Something went wrong. Please try again.';
  }

  // ---------- Sign in ----------

  function onSignIn(event) {
    event.preventDefault();
    showError('signin-error', '');

    var username = $('username').value.trim();
    var passwordInput = $('password');
    var password = passwordInput.value;
    if (!username || !password) {
      showError('signin-error', 'Enter your username and password.');
      (username ? passwordInput : $('username')).focus();
      return;
    }

    var button = $('signin-button');
    setBusy(button, true, 'Signing in…');

    request('POST', apiUrl(config.loginPath), { body: { userName: username, password: password } })
      .then(function (res) {
        var d = res.data || {};
        if (res.ok && d.success && d.token && d.user) {
          session = { token: d.token, userId: d.user, username: username };
          passwordInput.value = '';
          $('signed-in-as').textContent = username;
          $('confirm-input').value = '';
          $('delete-button').disabled = true;
          showError('delete-error', '');
          showStep('step-confirm', 'confirm-heading');
          announce('Signed in as ' + username + '.');
          return;
        }
        // The API answers 200 with success=false for a wrong username or password.
        if (res.ok || res.status === 400 || res.status === 401 || res.status === 403) {
          showError('signin-error', "That username and password don't match an account. Check them and try again.");
        } else {
          showError('signin-error', statusMessage(res.status));
        }
        passwordInput.value = '';
        passwordInput.focus();
      })
      .catch(function (err) {
        showError('signin-error', networkMessage(err));
      })
      .finally(function () {
        setBusy(button, false);
        updateSignInButton();
      });
  }

  function updateSignInButton() {
    $('signin-button').disabled = !config || $('signin-button').getAttribute('aria-busy') === 'true';
  }

  // ---------- Confirm and delete ----------

  function confirmed() { return $('confirm-input').value.trim() === CONFIRM_WORD; }

  function onConfirmInput() {
    $('delete-button').disabled = !confirmed();
  }

  function signOut() {
    session = null;
    $('password').value = '';
    $('confirm-input').value = '';
    showError('delete-error', '');
  }

  function onCancel() {
    signOut();
    showStep('step-signin', 'signin-heading');
    announce('Signed out. Your account has not been deleted.');
  }

  function onDelete() {
    if (!session || !confirmed()) return;
    showError('delete-error', '');

    var button = $('delete-button');
    var cancel = $('cancel-button');
    setBusy(button, true, 'Deleting…');
    cancel.disabled = true;

    var url = apiUrl(String(config.deleteAccountPath).replace('{userId}', encodeURIComponent(session.userId)));
    request('DELETE', url, { token: session.token })
      .then(function (res) {
        var d = res.data;
        var succeeded = res.status === 204 || (res.ok && !(d && d.success === false));
        if (succeeded) {
          signOut();
          showStep('step-done', 'done-heading');
          announce('Your account has been deleted.');
          $('support').hidden = true;
          return;
        }
        if (res.status === 400 || res.status === 401 || res.status === 403) {
          // Token expired or doesn't match the account: start again from sign in.
          signOut();
          showStep('step-signin', 'signin-heading');
          showError('signin-error', 'Your sign-in has expired. Please sign in again. Your account has not been deleted.');
          return;
        }
        showError('delete-error', statusMessage(res.status) + ' Your account has not been deleted.');
      })
      .catch(function (err) {
        // A network error after the request was sent could mean it was deleted anyway; say so honestly.
        showError('delete-error', networkMessage(err) +
          ' If you try again and can no longer sign in, your account was already deleted.');
      })
      .finally(function () {
        setBusy(button, false);
        cancel.disabled = false;
        if (session) button.disabled = !confirmed();
      });
  }

  // ---------- Start ----------

  function init() {
    $('signin-form').addEventListener('submit', onSignIn);
    $('confirm-input').addEventListener('input', onConfirmInput);
    $('delete-button').addEventListener('click', onDelete);
    $('cancel-button').addEventListener('click', onCancel);

    // Drop the token when the user leaves the page (including when it goes into the back/forward cache).
    window.addEventListener('pagehide', signOut);
    window.addEventListener('pageshow', function () {
      if (!session && !$('step-confirm').hidden) showStep('step-signin', 'signin-heading');
    });

    loadConfig()
      .then(function (loaded) {
        config = loaded;
        renderConfig();
        updateSignInButton();
      })
      .catch(function () {
        showError('config-error', "This page couldn't load its settings. Please refresh the page or try again later.");
      });
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init);
  } else {
    init();
  }
})();
