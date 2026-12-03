/* Sign-in page (the portal's root). Needs assets/portal.js. */
(function () {
  'use strict';

  var REASONS = {
    signedout: "You've been signed out.",
    expired: 'Your session has ended. Please sign in again.',
    signin: 'Please sign in to continue.'
  };

  function $(id) { return document.getElementById(id); }

  var params = new URLSearchParams(window.location.search);
  var next = Portal.safeNext(params.get('next')) || 'home/';

  // Already signed in: go straight on.
  if (Portal.getSession()) {
    window.location.replace(Portal.root + next);
    return;
  }

  function init() {
    var reason = REASONS[params.get('reason')];
    if (reason) Portal.showError($('reason'), reason);

    $('signin-form').addEventListener('submit', onSubmit);

    Portal.loadConfig()
      .then(function (config) {
        document.title = 'Sign in – ' + config.appName;
        $('signin-button').disabled = false;
        $('username').focus();
      })
      .catch(Portal.configError);
  }

  function onSubmit(event) {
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
      if (result.session) {
        window.location.replace(Portal.root + next);
        return;
      }
      Portal.setBusy(button, false);
      Portal.showError(error, result.error);
      passwordInput.focus();
    });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
