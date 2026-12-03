/* Signed-in landing page. Needs assets/portal.js. */
(function () {
  'use strict';

  var session = Portal.requireSession(); // redirects to sign-in when there is no valid session
  if (!session) return;

  function $(id) { return document.getElementById(id); }

  function init() {
    $('welcome-name').textContent = session.username;
    $('signed-in-as').textContent = session.username;
    $('account-bar').hidden = false;
    $('content').hidden = false;
    $('signout-button').addEventListener('click', Portal.signOut);

    Portal.loadConfig()
      .then(function (config) {
        document.title = 'Home – ' + config.appName;
        // Make sure the account still exists and the token is still accepted.
        return Portal.checkSession(session);
      })
      .then(function (valid) {
        if (valid === false) {
          Portal.clearSession();
          Portal.goToSignIn('expired');
        }
      })
      .catch(Portal.configError);
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
