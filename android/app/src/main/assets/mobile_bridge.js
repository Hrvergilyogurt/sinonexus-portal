/*
 * SinoNexus Android WebView Bridge
 * Connects portal navigation & dossier modal stack with native Kotlin controls.
 */
(function () {
  if (window.__sinoAndroid) return;

  const pageHistory = ['overview'];
  let currentPage = 'overview';

  function detectCurrentPage() {
    const active = document.querySelector('.page-section.active');
    if (active && active.id && active.id.startsWith('page-')) {
      return active.id.slice(5);
    }
    return currentPage || 'overview';
  }

  function notifyNativePage(pageId) {
    if (!pageId) return;
    currentPage = pageId;
    if (window.AndroidBridge && typeof window.AndroidBridge.notifyPageChanged === 'function') {
      try {
        window.AndroidBridge.notifyPageChanged(pageId);
      } catch (e) {}
    }
  }

  function notifyNativeVersion() {
    try {
      let label = '';
      const ticker = document.querySelector('.ticker-text');
      if (ticker && ticker.textContent) {
        const match = ticker.textContent.match(/v20\d{2}\.\d{1,2}\.\d{1,2}(?:\.\d+)?/i);
        if (match) label = match[0];
      }
      if (!label) {
        const bodyMatch = (document.body.innerText || '').slice(0, 4000).match(/v20\d{2}\.\d{1,2}\.\d{1,2}(?:\.\d+)?/i);
        if (bodyMatch) label = bodyMatch[0];
      }
      const title = (document.title || '').trim();
      const combined = label ? (label + ' · ' + title) : title;
      if (combined && window.AndroidBridge && typeof window.AndroidBridge.notifyVersion === 'function') {
        window.AndroidBridge.notifyVersion(combined);
      }
    } catch (e) {}
  }

  // Wrap any standalone tables not already inside a scrollable wrapper
  function wrapLooseTables(root) {
    try {
      const tables = (root || document).querySelectorAll('table');
      tables.forEach(function (tbl) {
        if (tbl.closest('.table-wrap, .table-container, .sino-mobile-table-wrap')) return;
        const parent = tbl.parentNode;
        if (!parent) return;
        const wrapper = document.createElement('div');
        wrapper.className = 'sino-mobile-table-wrap';
        parent.insertBefore(wrapper, tbl);
        wrapper.appendChild(tbl);
      });
    } catch (e) {}
  }

  // Hook switchPage so native bottom bar always stays in sync
  if (typeof window.switchPage === 'function' && !window.switchPage.__sinoWrapped) {
    const origSwitchPage = window.switchPage;
    const wrapped = function (pageId, navEl) {
      const res = origSwitchPage.apply(this, arguments);
      if (pageId && pageId !== currentPage) {
        if (pageHistory[pageHistory.length - 1] !== pageId) {
          pageHistory.push(pageId);
          if (pageHistory.length > 30) pageHistory.shift();
        }
        notifyNativePage(pageId);
      }
      setTimeout(function () {
        wrapLooseTables(document.getElementById('page-' + pageId) || document);
      }, 60);
      return res;
    };
    wrapped.__sinoWrapped = true;
    window.switchPage = wrapped;
  }

  // Observe modal inner body so newly rendered dossier tables are also scrollable
  try {
    const modalInner = document.getElementById('modalInnerContent');
    if (modalInner && typeof MutationObserver !== 'undefined') {
      const observer = new MutationObserver(function () {
        wrapLooseTables(modalInner);
      });
      observer.observe(modalInner, { childList: true, subtree: true });
    }
  } catch (e) {}

  window.__sinoAndroid = {
    navigateTo: function (pageId) {
      if (!pageId) return;
      // Close modal or sidebar first if open
      const modal = document.getElementById('detailModal');
      if (modal && modal.classList.contains('open') && typeof window.closeModal === 'function') {
        window.closeModal();
      }
      if (document.body.classList.contains('mobile-nav-open') && typeof window.toggleMobileSidebar === 'function') {
        window.toggleMobileSidebar(false);
      }
      if (typeof window.switchPage === 'function') {
        window.switchPage(pageId);
      }
      window.scrollTo({ top: 0, behavior: 'instant' });
    },

    handleBack: function () {
      // 1. If dossier modal is open: navigate back inside modal history first, otherwise close it
      const modal = document.getElementById('detailModal');
      if (modal && modal.classList.contains('open')) {
        try {
          if (
            typeof modalBackStack !== 'undefined' &&
            Array.isArray(modalBackStack) &&
            modalBackStack.length > 0 &&
            typeof window.navigateModalHistory === 'function'
          ) {
            window.navigateModalHistory(-1);
            return true;
          }
        } catch (e) {}
        if (typeof window.closeModal === 'function') {
          window.closeModal();
        } else {
          modal.classList.remove('open');
        }
        return true;
      }

      // 2. If mobile sidebar drawer is open, close it
      if (document.body.classList.contains('mobile-nav-open')) {
        if (typeof window.toggleMobileSidebar === 'function') {
          window.toggleMobileSidebar(false);
        } else {
          document.body.classList.remove('mobile-nav-open');
        }
        return true;
      }

      // 3. Step back in in-app page history
      if (pageHistory.length > 1) {
        pageHistory.pop();
        const prev = pageHistory[pageHistory.length - 1] || 'overview';
        if (typeof window.switchPage === 'function') {
          currentPage = prev; // prevent duplicate push
          window.switchPage(prev);
          notifyNativePage(prev);
        }
        return true;
      }

      // 4. If not on overview, jump back to overview before exiting
      const active = detectCurrentPage();
      if (active !== 'overview' && typeof window.switchPage === 'function') {
        pageHistory.length = 0;
        pageHistory.push('overview');
        currentPage = 'overview';
        window.switchPage('overview');
        notifyNativePage('overview');
        return true;
      }

      return false;
    }
  };

  wrapLooseTables(document);
  notifyNativePage(detectCurrentPage());
  notifyNativeVersion();
})();
