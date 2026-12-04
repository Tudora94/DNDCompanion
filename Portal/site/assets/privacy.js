/*
 * Privacy policy page. The policy is plain HTML and complete without this script; this only adds the contact
 * email from config.json (supportEmail) when one is set. Needs assets/portal.js.
 */
(function () {
  'use strict';

  function init() {
    Portal.loadConfig().then(function (config) {
      if (!config.supportEmail) return;
      var link = document.getElementById('contact-link');
      link.textContent = config.supportEmail; // textContent, never innerHTML
      link.href = 'mailto:' + encodeURIComponent(config.supportEmail).replace(/%40/g, '@') +
        '?subject=' + encodeURIComponent(config.appName + ' privacy request');
      document.getElementById('contact-email').hidden = false;
    }).catch(function () { /* the page still works without config */ });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
