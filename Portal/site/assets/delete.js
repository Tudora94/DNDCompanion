/*
 * Account deletion page. Needs assets/portal.js.
 *
 * Flow: show disclosures -> sign in (or reuse the portal session) -> type DELETE -> DELETE account -> done.
 * Deleting clears the portal session.
 */
(function () {
  'use strict';

  var CONFIRM_WORD = 'DELETE';

  function $(id) { return document.getElementById(id); }

  // ---------- Disclosures ----------

  function fillList(id, items) {
    var list = $(id);
    list.textContent = '';
    (items || []).forEach(function (item) {
      var li = document.createElement('li');
      li.textContent = item; // textContent, never innerHTML: config text is shown as plain text.
      list.appendChild(li);
    });
  }

  function renderDisclosures(config) {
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

  // ---------- Steps ----------

  function showStep(id, headingId) {
    document.querySelectorAll('[data-step]').forEach(function (el) { el.hidden = el.id !== id; });
    if (headingId) $(headingId).focus();
  }

  function announce(message) { $('status').textContent = message; }

  function showSignIn(message, focus) {
    $('password').value = '';
    $('confirm-input').value = '';
    Portal.showError($('signin-error'), message || '');
    showStep('step-signin', focus ? 'signin-heading' : null);
  }

  function showConfirm(session, focus) {
    $('signed-in-as').textContent = session.username;
    $('confirm-input').value = '';
    $('delete-button').disabled = true;
    Portal.showError($('delete-error'), '');
    showStep('step-confirm', focus ? 'confirm-heading' : null);
  }

  // ---------- Sign in ----------

  function onSignIn(event) {
    event.preventDefault();
    var error = $('signin-error');
    Portal.showError(error, '');

    var username = $('username').value.trim();
    var passwordInput = $('password');
    if (!username || !passwordInput.value) {
      Portal.showError(error, 'Enter your username and password.');
      (username ? passwordInput : $('username')).focus();
      return;
    }

    var button = $('signin-button');
    Portal.setBusy(button, true, 'Signing in…');
    Portal.signIn(username, passwordInput.value).then(function (result) {
      passwordInput.value = '';
      Portal.setBusy(button, false);
      if (result.session) {
        showConfirm(result.session, true);
        announce('Signed in as ' + result.session.username + '.');
      } else {
        Portal.showError(error, result.error);
        passwordInput.focus();
      }
    });
  }

  // ---------- Confirm and delete ----------

  function confirmed() { return $('confirm-input').value.trim() === CONFIRM_WORD; }

  function onConfirmInput() { $('delete-button').disabled = !confirmed(); }

  function onSwitchAccount() {
    Portal.clearSession();
    showSignIn('', true);
    announce('Signed out. Your account has not been deleted.');
  }

  function onCancel() {
    // Keep the session and go back to the portal's landing page.
    Portal.go('home/');
  }

  function onDelete() {
    var session = Portal.getSession();
    if (!session) {
      showSignIn('Your session has ended. Please sign in again. Your account has not been deleted.', true);
      return;
    }
    if (!confirmed()) return;
    Portal.showError($('delete-error'), '');

    var button = $('delete-button');
    var cancel = $('cancel-button');
    Portal.setBusy(button, true, 'Deleting…');
    cancel.disabled = true;

    var path = String(Portal.config().deleteAccountPath).replace('{userId}', encodeURIComponent(session.userId));
    Portal.request('DELETE', path, { token: session.token })
      .then(function (res) {
        var d = res.data;
        if (res.status === 204 || (res.ok && !(d && d.success === false))) {
          Portal.clearSession();
          $('support').hidden = true;
          showStep('step-done', 'done-heading');
          announce('Your account has been deleted.');
          return;
        }
        if (res.status === 400 || res.status === 401 || res.status === 403) {
          // Token expired or doesn't match the account: start again from sign in.
          Portal.clearSession();
          showSignIn('Your session has ended. Please sign in again. Your account has not been deleted.', true);
          return;
        }
        Portal.showError($('delete-error'), Portal.statusMessage(res.status) + ' Your account has not been deleted.');
      })
      .catch(function (err) {
        // A network error after the request was sent could mean it was deleted anyway; say so honestly.
        Portal.showError($('delete-error'), Portal.networkMessage(err) +
          ' If you try again and can no longer sign in, your account was already deleted.');
      })
      .finally(function () {
        Portal.setBusy(button, false);
        cancel.disabled = false;
        button.disabled = !confirmed();
      });
  }

  // ---------- Start ----------

  function init() {
    $('signin-form').addEventListener('submit', onSignIn);
    $('confirm-input').addEventListener('input', onConfirmInput);
    $('delete-button').addEventListener('click', onDelete);
    $('cancel-button').addEventListener('click', onCancel);
    $('switch-account').addEventListener('click', onSwitchAccount);

    // Coming back via the back button after signing out elsewhere in this tab.
    window.addEventListener('pageshow', function () {
      if (!Portal.getSession() && !$('step-confirm').hidden) showSignIn('', false);
    });

    Portal.loadConfig()
      .then(function (config) {
        renderDisclosures(config);
        $('signin-button').disabled = false;
        var session = Portal.getSession();
        if (session) showConfirm(session, false); // already signed in to the portal: skip the sign-in form
      })
      .catch(Portal.configError);
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
