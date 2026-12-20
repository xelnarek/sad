#!/usr/bin/env node
"use strict";

const fs = require("node:fs");
const path = require("node:path");

const root = path.resolve(__dirname, "..");
const templatePath = path.join(root, "web-admin", "admin_panel.template.html");
const embeddedOut = path.join(root, "app", "src", "main", "assets", "admin_panel.html");
const standaloneOut = path.join(root, "app", "KapiKluska_Web_Admin_Standalone.html");

const CANONICAL_PROJECT_ID = "gen-lang-client-0133869074";
const CANONICAL_FIRESTORE_DB = "ai-studio-android-kapiklus-a53d2bc4-a764-447b-bb6b-2f91d7386fe8";
const PRIMARY_ADMIN_EMAIL = "xelnarek2@gmail.com";
const ADMIN_EMAILS = ["xelnarek2@gmail.com", "xelnarek@gmail.com"];

function renderTemplate(template, replacements) {
  let out = template;
  for (const [token, value] of Object.entries(replacements)) {
    if (!out.includes(token)) {
      throw new Error("Missing template placeholder: " + token);
    }
    out = out.split(token).join(value);
  }
  return out;
}

function buildEmbeddedHtml(template) {
  return renderTemplate(template, {
    "  <!-- @@HEAD_SCRIPTS@@ -->": `  <!-- Local Offline Vendor Bundles -->
  <script src="vendor/tailwindcss.js"></script>
  <script src="vendor/lucide.min.js"></script>
  <script src="vendor/chart.umd.min.js"></script>
  <script src="vendor/JsBarcode.all.min.js"></script>`,
    "    <!-- @@LOCAL_FONTS_CSS@@ -->": `    /* Offline Local Fonts */
    @font-face {
      font-family: 'Plus Jakarta Sans';
      src: url('vendor/fonts/plus_jakarta_sans.ttf') format('truetype');
      font-weight: 200 800;
      font-style: normal;
      font-display: swap;
    }
    @font-face {
      font-family: 'JetBrains Mono';
      src: url('vendor/fonts/jetbrains_mono.ttf') format('truetype');
      font-weight: 200 800;
      font-style: normal;
      font-display: swap;
    }`,
    "        <!-- @@HEADER_EXTRA_LAN_BUTTON@@ -->\n": "",
    "        <!-- @@HEADER_RIGHT_START@@ -->": `        <!-- PDF Master Audit Download Button -->
        <a href="/audyt.pdf" target="_blank" download="Audyt_Techniczny_KapiKluska_WMS.pdf" title="Pobierz porównanie baseline i aktualny audyt" class="audit-pdf-link p-2 sm:px-3 sm:py-2 rounded-[10px] bg-[#1B222C] hover:bg-[#232C38] text-[#97A3B4] hover:text-[#E3E8EF] border border-[#313E50] transition flex items-center gap-1.5 text-xs font-semibold">
          <i data-lucide="file-down" class="w-4 h-4 text-[#8896AA]"></i>
          <span class="hidden sm:inline">Audyt PDF</span>
        </a>`,
    "<!-- @@DEFAULT_OPERATOR_NAME@@ -->": "Admin",
    "            <!-- @@OPERATOR_SUBTITLE@@ -->": `            <div class="text-[10px] text-[#3BB273] font-semibold">Zalogowany</div>`,
    "/* @@IS_STANDALONE_FLAG@@ */ false": "false",
    "/* @@DEFAULT_OPERATOR_JS@@ */ 'Admin'": "'Admin'",
    "    <!-- @@EMBEDDED_OR_STANDALONE_INIT_COMPAT@@ -->": `    // This asset is embedded in Android and must use the native AndroidBridge.
    // The old JS fallback selected a different Firebase project/default database.
    // If the bridge is unavailable, stay explicitly offline instead of showing stale data.
    function initFirebaseCompat() {
      if (window.AndroidBridge && syncFromNativeBridge(true)) return true;
      console.warn('Native Android data bridge is unavailable; Firebase JS fallback is intentionally disabled.');
      fallbackToLocalStorage();
      setConnectionStatus('LOCAL', 'Bufor lokalny — brak połączenia z aplikacją Android');
      return false;
    }`,
    "\n    <!-- @@STANDALONE_INLINE_SCRIPTS@@ -->": "",
    "\n  <!-- @@STANDALONE_BOTTOM_SCRIPTS@@ -->": ""
  });
}

function buildStandaloneHtml(template) {
  return renderTemplate(template, {
    "  <!-- @@HEAD_SCRIPTS@@ -->": `  <!-- Fonts -->
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=JetBrains+Mono:ital,wght@0,400;0,500;0,600;0,700;0,800;1,400&family=Plus+Jakarta+Sans:wght@300;400;500;600;700;800&display=swap" rel="stylesheet">

  <!-- Tailwind CSS -->
  <script src="https://cdn.tailwindcss.com"></script>
  <!-- Lucide Icons -->
  <script src="https://unpkg.com/lucide@latest"></script>
  <!-- Chart.js -->
  <script src="https://cdn.jsdelivr.net/npm/chart.js"></script>
  <!-- JsBarcode -->
  <script src="https://cdn.jsdelivr.net/npm/jsbarcode@3.11.5/dist/JsBarcode.all.min.js"></script>

  <!-- Firebase Modular SDK v10.14.1 (Kanoniczna nazwana baza Firestore + Google Sign-In + Offline Persistent Cache) -->`,
    "    <!-- @@LOCAL_FONTS_CSS@@ -->\n\n": "",
    "        <!-- @@HEADER_EXTRA_LAN_BUTTON@@ -->": `        <button id="lan-config-btn" title="Konfiguracja połączenia LAN z telefonem Android" class="hidden sm:flex items-center gap-1.5 px-3 py-1.5 rounded-[10px] bg-[#141920] hover:bg-[#232C38] border border-[#26303D] text-xs font-mono text-[#97A3B4] transition">
          <i data-lucide="wifi" class="w-3.5 h-3.5 text-[#8896AA]"></i>
          <span id="lan-ip-label">Połącz z telefonem (LAN)</span>
        </button>`,
    "        <!-- @@HEADER_RIGHT_START@@ -->": `        <span class="apk-unavailable-pill inline-flex items-center gap-1.5 px-2.5 py-1.5 text-[11px] font-medium whitespace-nowrap">
          <i data-lucide="shield-alert" class="w-3.5 h-3.5 text-[#8896AA]"></i>
          <span>APK niedostępny — brak podpisu</span>
        </span>
        <button id="google-auth-btn" title="Zaloguj / Przełącz konto Google Firebase" class="px-3 py-1.5 rounded-[10px] bg-[#6B9EC8] hover:bg-[#82B0D6] text-[#0B0E12] border border-[#6B9EC8] transition flex items-center gap-1.5 text-xs font-semibold">
          <i data-lucide="log-in" class="w-3.5 h-3.5"></i>
          <span id="google-auth-label">Zaloguj Google</span>
        </button>

        <div id="active-devices-badge" title="Aktywne instancje urządzeń w bazie online" class="hidden md:flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-[#141920] border border-[#26303D] text-[11px] font-mono text-[#97A3B4]">
          <i data-lucide="smartphone" class="w-3.5 h-3.5 text-[#8896AA]"></i>
          <span id="active-devices-count">0 urz.</span>
        </div>`,
    "<!-- @@DEFAULT_OPERATOR_NAME@@ -->": "Gość",
    "            <!-- @@OPERATOR_SUBTITLE@@ -->": `            <div id="current-operator-role" class="text-[10px] text-[#D6983A] font-semibold">Brak sesji Google</div>`,
    "/* @@IS_STANDALONE_FLAG@@ */ false": "true",
    "/* @@DEFAULT_OPERATOR_JS@@ */ 'Admin'": "'Gość'",
    "    <!-- @@EMBEDDED_OR_STANDALONE_INIT_COMPAT@@ -->": `    function initFirebaseCompat() {
      if (window.AndroidBridge && syncFromNativeBridge(true)) return true;
      if (isLanHttpMode()) {
        fetchFromHttpServer(true);
        return true;
      }
      if (window.KapiCloud && typeof window.KapiCloud.startRealtimeSync === 'function') {
        if (window.KapiCloud.startRealtimeSync()) return true;
      }
      fallbackToLocalStorage();
      setConnectionStatus('LOCAL', 'Zaloguj konto Google dla synchronizacji LIVE');
      return false;
    }`,
    "    <!-- @@STANDALONE_INLINE_SCRIPTS@@ -->": `    // Standalone LAN Live Link handler
    function checkLanLiveConnection() {
      const lanUrl = localStorage.getItem('kapi_wms_lan_url');
      const label = document.getElementById('lan-ip-label');
      if (lanUrl && label) {
        label.innerText = 'LAN: ' + lanUrl.replace(/^https?:\\/\\//, '');
      }

      if (!isLanHttpMode()) {
        return Promise.resolve(false);
      }

      const base = window.getEffectiveApiBase ? window.getEffectiveApiBase() : '';
      return fetch((base ? base : '') + '/api/status', { method: 'GET', headers: { 'Accept': 'application/json' } })
        .then(r => r.json())
        .then(st => {
          if (st && String(st.status || '').toUpperCase() === 'OK') {
            setConnectionStatus('LAN', 'Serwer LAN (Live)');
            fetchFromHttpServer(false);
            if (typeof window.refreshGateAndT1Data === 'function') window.refreshGateAndT1Data(true);
            return true;
          }
          return false;
        })
        .catch(() => false);
    }

    const lanBtn = document.getElementById('lan-config-btn');
    if (lanBtn) {
      lanBtn.addEventListener('click', () => {
        const cur = localStorage.getItem('kapi_wms_lan_url') || 'http://192.168.1.100:8080';
        const res = prompt('Wpisz adres IP telefonu z portem 8080 (np. http://192.168.1.123:8080):', cur);
        if (res !== null) {
          if (res.trim()) {
            localStorage.setItem('kapi_wms_lan_url', res.trim());
            const tok = prompt('Podaj token parowania LAN z zakładki Control Tower w telefonie:', getLanToken() || '');
            if (tok && tok.trim()) {
              sessionStorage.setItem('kapi_lan_token', tok.trim());
            }
            showToast('Ustawiono adres LAN: ' + res.trim(), 'success');
            checkLanLiveConnection();
          } else {
            localStorage.removeItem('kapi_wms_lan_url');
            const label = document.getElementById('lan-ip-label');
            if (label) label.innerText = 'Połącz z telefonem (LAN)';
            showToast('Usunięto połączenie LAN. Przełączono na wspólną bazę Firebase.', 'info');
            initFirebaseCompat();
          }
        }
      });
    }

    window.addEventListener('load', () => {
      checkLanLiveConnection();
      setInterval(() => {
        if (document.visibilityState === 'hidden') return;
        checkLanLiveConnection();
      }, 4000);
    });
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible') {
        checkLanLiveConnection();
      }
    });
    window.addEventListener('online', () => {
      checkLanLiveConnection();
    });`,
    "  <!-- @@STANDALONE_BOTTOM_SCRIPTS@@ -->": `  <!-- Canonical Firebase Modular SDK (${CANONICAL_PROJECT_ID} / ${CANONICAL_FIRESTORE_DB}) -->
  <script type="module">
    import { initializeApp } from 'https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js';
    import {
      getAuth,
      GoogleAuthProvider,
      signInWithPopup,
      signOut,
      onAuthStateChanged
    } from 'https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js';
    import {
      initializeFirestore,
      getFirestore,
      persistentLocalCache,
      persistentMultipleTabManager,
      collection,
      doc,
      onSnapshot,
      setDoc,
      updateDoc,
      deleteDoc,
      writeBatch,
      query,
      orderBy,
      limit,
      serverTimestamp
    } from 'https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js';

    const CANONICAL_PROJECT_ID = '${CANONICAL_PROJECT_ID}';
    const CANONICAL_FIRESTORE_DB = '${CANONICAL_FIRESTORE_DB}';
    const PRIMARY_ADMIN_EMAIL = '${PRIMARY_ADMIN_EMAIL}';
    const ADMIN_EMAILS = ${JSON.stringify(ADMIN_EMAILS)};
    const firebaseConfig = {
      apiKey: 'AIzaSyCq8u4m2B7KSDemYoepYwN69vm0zG3HkLk',
      authDomain: '${CANONICAL_PROJECT_ID}.firebaseapp.com',
      projectId: CANONICAL_PROJECT_ID,
      storageBucket: '${CANONICAL_PROJECT_ID}.firebasestorage.app',
      messagingSenderId: '145518545798',
      appId: '1:145518545798:web'
    };

    const app = initializeApp(firebaseConfig);
    const auth = getAuth(app);
    let db;
    try {
      db = initializeFirestore(
        app,
        { localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }) },
        CANONICAL_FIRESTORE_DB
      );
    } catch (_) {
      db = getFirestore(app, CANONICAL_FIRESTORE_DB);
    }

    const webInstallId = (() => {
      const existing = localStorage.getItem('kapi_web_installation_id');
      if (existing && existing.length >= 8) return existing;
      const fresh = 'web_' + Math.random().toString(36).slice(2, 10) + '_' + Date.now().toString(36);
      localStorage.setItem('kapi_web_installation_id', fresh);
      return fresh;
    })();
    const webSessionId = 'ws_' + Math.random().toString(36).slice(2, 10);

    let activeUser = null;
    let activeIsAdmin = false;
    let unsubscribers = [];
    let gateDocs = {
      deliveries: [],
      units: [],
      dispatches: [],
      dispatchUnits: [],
      transports: [],
      photos: [],
      audit: [],
      reopenHistory: []
    };

    function clearCloudListeners() {
      unsubscribers.forEach(u => { try { u(); } catch (_) {} });
      unsubscribers = [];
    }

    function updateAuthUi(user, isAdminFlag) {
      const btn = document.getElementById('google-auth-btn');
      const lbl = document.getElementById('google-auth-label');
      const opName = document.getElementById('current-operator-name');
      const opRole = document.getElementById('current-operator-role');
      const avatar = document.getElementById('operator-avatar');
      if (user && user.emailVerified) {
        const display = user.displayName || user.email || 'Operator Google';
        currentOperator = display;
        if (lbl) lbl.innerText = isAdminFlag ? 'Admin • Wyloguj' : 'Google • Wyloguj';
        if (btn) btn.className = 'px-3 py-1.5 rounded-[10px] bg-[#1B222C] hover:bg-[#232C38] text-[#3BB273] border border-[#3BB273]/40 transition flex items-center gap-1.5 text-xs font-semibold';
        if (opName) opName.innerText = display;
        if (opRole) {
          opRole.innerText = isAdminFlag ? 'Administrator (' + (user.email || '') + ')' : (user.email || 'Operator Google');
          opRole.className = 'text-[10px] text-[#3BB273] font-semibold';
        }
        if (avatar) avatar.innerText = display.slice(0, 2).toUpperCase();
      } else {
        currentOperator = 'Gość';
        if (lbl) lbl.innerText = 'Zaloguj Google';
        if (btn) btn.className = 'px-3 py-1.5 rounded-[10px] bg-[#6B9EC8] hover:bg-[#82B0D6] text-[#0B0E12] border border-[#6B9EC8] transition flex items-center gap-1.5 text-xs font-semibold';
        if (opName) opName.innerText = 'Gość';
        if (opRole) {
          opRole.innerText = 'Wymagane logowanie Google';
          opRole.className = 'text-[10px] text-[#D6983A] font-semibold';
        }
        if (avatar) avatar.innerText = 'OP';
      }
      if (window.lucide && typeof window.lucide.createIcons === 'function') window.lucide.createIcons();
    }

    function rebuildCloudGateState() {
      const now = Date.now();
      const openDeliveries = gateDocs.deliveries.filter(d => !d.closedAt).length;
      const closedDeliveries = gateDocs.deliveries.length - openDeliveries;
      const stagingUnits = gateDocs.units.filter(u => u.state === 'IN_STAGING').length;
      const blockedUnits = gateDocs.units.filter(u => u.state === 'BLOCKED').length;
      const openDispatches = gateDocs.dispatches.filter(d => !d.completedAt).length;
      const normalizedDispatches = gateDocs.dispatches.map(d => ({
        ...d,
        carrier: d.carrier || d['driver'] || ''
      }));
      const normalizedTransports = gateDocs.transports.map(t => {
        const onSite = t.status === 'CHECKED_IN' || t.status === 'AT_RAMP' || t.status === 'BLOCKED';
        const dwellEnd = t.checkOutTime || now;
        const dwellMinutes = t.checkInTime ? Math.max(0, Math.floor((dwellEnd - t.checkInTime) / 60000)) : 0;
        return {
          ...t,
          carrier: t.company || t.carrier || t.name || '',
          referenceNumber: t.badgeNumber || t.referenceNumber || '',
          onSite,
          dwellMinutes
        };
      });
      const activeTransportsList = normalizedTransports.filter(t => t.onSite);
      const activeTransports = activeTransportsList.length;
      const avgTransportDwellMinutes = activeTransports > 0
        ? Math.round(activeTransportsList.reduce((acc, t) => acc + t.dwellMinutes, 0) / activeTransports)
        : 0;
      window.gateState = {
        generatedAt: now,
        stats: {
          openDeliveries,
          closedDeliveries,
          stagingUnits,
          openDispatches,
          totalPhotos: gateDocs.photos.length,
          blockedUnits,
          agingAlertUnits: 0,
          delayedDeliveries: 0,
          activeTransports,
          pendingSyncCount: 0
        },
        kpi: {
          totalDeliveries: gateDocs.deliveries.length,
          closedDeliveries,
          onTimePercent: 100,
          discrepancyCount: 0,
          totalUnitsRegistered: gateDocs.units.length,
          totalUnitsLoaded: gateDocs.units.filter(u => u.state === 'LOADED').length,
          blockedUnits,
          activeTransportsCount: activeTransports,
          avgTransportDwellMinutes,
          peakSlotLabel: '—'
        },
        deliveries: gateDocs.deliveries,
        units: gateDocs.units,
        dispatches: normalizedDispatches,
        transports: normalizedTransports,
        photos: gateDocs.photos,
        audit: gateDocs.audit,
        reopenHistory: gateDocs.reopenHistory
      };
      if (typeof window.renderGateViewFromCloud === 'function') window.renderGateViewFromCloud();
    }

    async function registerWebPresence(user) {
      if (!user || !user.uid) return;
      const presenceDocId = \`\${user.uid.slice(0, 20)}_\${webInstallId.slice(0, 24)}\`.replace(/[^a-zA-Z0-9_-]/g, '_');
      await setDoc(doc(db, 'active_users', presenceDocId), {
        uid: user.uid,
        email: user.email || '',
        username: user.displayName || user.email || 'Web Admin',
        installationId: webInstallId,
        sessionId: webSessionId,
        deviceName: 'Web Control Tower',
        appPackage: 'web.control.tower',
        appVersion: 'Web 10.14.1',
        connectionState: 'ONLINE (Chmura)',
        syncState: 'LIVE',
        pendingCount: 0,
        lastActive: Date.now()
      }, { merge: true }).catch(() => {});
    }

    function startRealtimeSync() {
      if (window.AndroidBridge) return false;
      if (!activeUser || !activeUser.emailVerified) {
        setConnectionStatus('LOCAL', 'Zaloguj konto Google dla synchronizacji LIVE');
        return false;
      }
      clearCloudListeners();
      setConnectionStatus('LOCAL', 'Łączenie z gen-lang-client-0133869074…');
      registerWebPresence(activeUser);

      unsubscribers.push(onSnapshot(collection(db, 'packages'), snap => {
        const list = [];
        snap.forEach(d => list.push({ id: d.id, ...d.data() }));
        rawPackages = list;
        setConnectionStatus('FIREBASE', 'Firebase LIVE (Wspólna baza)');
        renderDashboard();
        renderLeaderboard();
        updateActivityChart();
      }, err => {
        console.warn('Firestore packages error:', err);
        setConnectionStatus('LOCAL', 'Błąd chmury: ' + (err.code || 'offline'));
      }));

      unsubscribers.push(onSnapshot(query(collection(db, 'audit_logs'), orderBy('timestamp', 'desc'), limit(100)), snap => {
        const list = [];
        snap.forEach(d => list.push({ id: d.id, ...d.data() }));
        auditLogs = list;
        renderAuditLogs();
      }, () => {}));

      unsubscribers.push(onSnapshot(collection(db, 'active_users'), snap => {
        const now = Date.now();
        const devices = [];
        snap.forEach(d => devices.push({ id: d.id, ...d.data() }));
        const online = devices.filter(u => (now - (u.lastActive || 0)) <= 120000);
        window.activeDevices = online;
        const badge = document.getElementById('active-devices-badge');
        const countEl = document.getElementById('active-devices-count');
        if (badge && countEl) {
          badge.classList.remove('hidden');
          countEl.innerText = \`\${online.length} urz. LIVE\`;
        }
      }, () => {}));

      unsubscribers.push(onSnapshot(collection(db, 'atypical_records'), snap => {
        const records = [];
        snap.forEach(d => records.push({ id: d.id, ...d.data() }));
        window.t1State = {
          syncState: 'ONLINE (LIVE)',
          syncError: null,
          pendingCount: 0,
          isCloudAuthenticated: true,
          records
        };
        if (typeof window.renderT1ViewFromCloud === 'function') window.renderT1ViewFromCloud();
      }, () => {}));

      const mapGate = (colName, targetKey) => onSnapshot(collection(db, colName), snap => {
        const list = [];
        snap.forEach(d => list.push({ id: d.id, ...d.data() }));
        gateDocs[targetKey] = list;
        rebuildCloudGateState();
      }, () => {});

      unsubscribers.push(mapGate('gate_deliveries', 'deliveries'));
      unsubscribers.push(mapGate('gate_units', 'units'));
      unsubscribers.push(mapGate('gate_dispatches', 'dispatches'));
      unsubscribers.push(mapGate('gate_dispatch_units', 'dispatchUnits'));
      unsubscribers.push(mapGate('gate_drivers', 'transports'));
      unsubscribers.push(mapGate('gate_photos', 'photos'));
      unsubscribers.push(mapGate('gate_audit', 'audit'));
      unsubscribers.push(mapGate('gate_dispatch_reopen_history', 'reopenHistory'));
      return true;
    }

    onAuthStateChanged(auth, async (user) => {
      activeUser = user && user.emailVerified ? user : null;
      activeIsAdmin = false;
      if (activeUser) {
        try {
          const tokenResult = await activeUser.getIdTokenResult(false);
          activeIsAdmin = Boolean(tokenResult.claims && tokenResult.claims.admin === true)
            || ADMIN_EMAILS.includes((activeUser.email || '').toLowerCase());
        } catch (_) {
          activeIsAdmin = ADMIN_EMAILS.includes((activeUser.email || '').toLowerCase());
        }
      } else {
        clearCloudListeners();
      }
      updateAuthUi(activeUser, activeIsAdmin);
      if (activeUser && !window.AndroidBridge) {
        startRealtimeSync();
      } else if (!window.AndroidBridge && !isLanHttpMode()) {
        fallbackToLocalStorage();
      }
    });

    const authBtn = document.getElementById('google-auth-btn');
    if (authBtn) {
      authBtn.addEventListener('click', async () => {
        if (activeUser) {
          await signOut(auth);
          showToast('Wylogowano tę przeglądarkę (inne urządzenia działają dalej).', 'info');
          return;
        }
        try {
          const provider = new GoogleAuthProvider();
          provider.setCustomParameters({ prompt: 'select_account' });
          await signInWithPopup(auth, provider);
          showToast('Zalogowano przez Google do wspólnej bazy KapiKluska!', 'success');
        } catch (err) {
          showToast('Logowanie Google wymaga HTTPS lub hosta autoryzowanego w Firebase: ' + (err.message || err.code), 'warning');
        }
      });
    }

    window.KapiCloud = {
      databaseId: CANONICAL_FIRESTORE_DB,
      projectId: CANONICAL_PROJECT_ID,
      primaryAdminEmail: PRIMARY_ADMIN_EMAIL,
      isConnected: () => Boolean(activeUser && activeUser.emailVerified),
      isAdmin: () => activeIsAdmin,
      startRealtimeSync,
      upsertPackage: (id, data) => setDoc(doc(db, 'packages', id), data, { merge: true }),
      deletePackage: (id) => deleteDoc(doc(db, 'packages', id)),
      bulkUpdatePackages: async (ids, fields) => {
        const batch = writeBatch(db);
        ids.forEach(id => batch.update(doc(db, 'packages', id), fields));
        return batch.commit();
      },
      bulkDeletePackages: async (ids) => {
        const batch = writeBatch(db);
        ids.forEach(id => batch.delete(doc(db, 'packages', id)));
        return batch.commit();
      },
      performT1Action: async (action, payload) => {
        if (action === 't1_sync' || action === 'sync') {
          startRealtimeSync();
          return { ok: true, message: 'Odświeżono nasłuch T1/MRN w czasie rzeczywistym.' };
        }
        if (action === 't1_delete_package' || action === 'delete_package') {
          if (!activeIsAdmin) return { ok: false, message: 'Wymagane uprawnienia administratora.' };
          await deleteDoc(doc(db, 'atypical_records', payload.recordId));
          return { ok: true, message: 'Usunięto pozycję T1/MRN.' };
        }
        return { ok: true, message: 'Akcja T1/MRN obsługiwana w trybie live.' };
      },
      performGateAction: async (action, payload) => {
        if (action === 'sync_cloud') {
          startRealtimeSync();
          return { ok: true, message: 'Odświeżono nasłuch Gate CFS w czasie rzeczywistym.' };
        }
        if (!activeUser) return { ok: false, message: 'Zaloguj Google, aby zapisywać zmiany Gate.' };
        const now = Date.now();
        if (action === 'close_delivery' && payload.deliveryId) {
          await updateDoc(doc(db, 'gate_deliveries', payload.deliveryId), {
            closedAt: now, updatedAt: now, updatedByUid: activeUser.uid, serverUpdatedAt: serverTimestamp()
          });
          return { ok: true, message: 'Zamknięto dostawę Gate.' };
        }
        if (action === 'checkin_transport') {
          const plate = (payload.licensePlate || '').trim().toUpperCase();
          const carrier = (payload.carrier || '').trim();
          const refNo = (payload.referenceNumber || '').trim();
          if (!plate || !carrier) return { ok: false, message: 'Wymagany numer rejestracyjny i przewoźnik.' };
          const normPlate = plate.replace(/[^A-Z0-9]/g, '');
          const duplicate = gateDocs.transports.find(t =>
            (t.status === 'CHECKED_IN' || t.status === 'AT_RAMP' || t.status === 'BLOCKED') &&
            (t.licensePlate || '').toUpperCase().replace(/[^A-Z0-9]/g, '') === normPlate
          );
          if (duplicate) return { ok: false, message: \`Pojazd \${plate} znajduje się już na terenie magazynu.\` };
          const docId = 'tr_' + now + '_' + Math.random().toString(36).slice(2, 7);
          await setDoc(doc(db, 'gate_drivers', docId), {
            name: \`\${plate} • \${carrier}\`,
            company: carrier,
            licensePlate: plate,
            phone: '',
            badgeNumber: refNo,
            deliveryId: payload.deliveryId || null,
            dispatchId: payload.dispatchId || null,
            checkInTime: now,
            checkOutTime: null,
            status: 'CHECKED_IN',
            notes: (payload.notes || '').trim(),
            createdAt: now,
            updatedAt: now,
            createdByUid: activeUser.uid,
            updatedByUid: activeUser.uid,
            serverCreatedAt: serverTimestamp(),
            serverUpdatedAt: serverTimestamp()
          });
          await setDoc(doc(db, 'gate_audit', 'aud_' + now + '_' + Math.random().toString(36).slice(2, 6)), {
            deliveryId: payload.deliveryId || null,
            unitCode: plate,
            action: 'TRANSPORT_CHECKED_IN',
            details: \`Wjazd pojazdu \${plate} (\${carrier})\`,
            createdAt: now,
            createdByUid: activeUser.uid,
            serverCreatedAt: serverTimestamp()
          });
          return { ok: true, message: \`Zarejestrowano wjazd: \${plate} (\${carrier})\` };
        }
        if (action === 'assign_transport_ramp' && payload.transportId) {
          const ramp = (payload.ramp || '').trim();
          if (!ramp) return { ok: false, message: 'Podaj numer rampy.' };
          await updateDoc(doc(db, 'gate_drivers', payload.transportId), {
            status: 'AT_RAMP',
            notes: \`Rampa: \${ramp}\`,
            updatedAt: now,
            updatedByUid: activeUser.uid,
            serverUpdatedAt: serverTimestamp()
          });
          return { ok: true, message: \`Przydzielono rampę \${ramp}.\` };
        }
        if (action === 'block_transport' && payload.transportId) {
          const reason = (payload.reason || '').trim();
          if (reason.length < 3) return { ok: false, message: 'Podaj powód wstrzymania (min. 3 znaki).' };
          await updateDoc(doc(db, 'gate_drivers', payload.transportId), {
            status: 'BLOCKED',
            notes: \`BLOKADA: \${reason}\`,
            updatedAt: now,
            updatedByUid: activeUser.uid,
            serverUpdatedAt: serverTimestamp()
          });
          return { ok: true, message: 'Wstrzymano transport na bramie.' };
        }
        if (action === 'checkout_transport' && payload.transportId) {
          await updateDoc(doc(db, 'gate_drivers', payload.transportId), {
            status: 'CHECKED_OUT',
            checkOutTime: now,
            updatedAt: now,
            updatedByUid: activeUser.uid,
            serverUpdatedAt: serverTimestamp()
          });
          return { ok: true, message: 'Zarejestrowano wyjazd pojazdu.' };
        }
        return { ok: true, message: 'Zsynchronizowano stan Gate.' };
      }
    };
  </script>`
  });
}

function main() {
  const checkOnly = process.argv.includes("--check");
  const template = fs.readFileSync(templatePath, "utf8");
  const embeddedHtml = buildEmbeddedHtml(template);
  const standaloneHtml = buildStandaloneHtml(template);

  if (checkOnly) {
    const currentEmbedded = fs.existsSync(embeddedOut) ? fs.readFileSync(embeddedOut, "utf8") : null;
    const currentStandalone = fs.existsSync(standaloneOut) ? fs.readFileSync(standaloneOut, "utf8") : null;
    if (currentEmbedded !== embeddedHtml) {
      throw new Error("Embedded admin_panel.html is out of sync with web-admin/admin_panel.template.html. Run: node scripts/build-web-panels.js");
    }
    if (currentStandalone !== standaloneHtml) {
      throw new Error("Standalone KapiKluska_Web_Admin_Standalone.html is out of sync with web-admin/admin_panel.template.html. Run: node scripts/build-web-panels.js");
    }
    console.log("PASS: embedded and standalone web admin panels match the single canonical template.");
    return;
  }

  fs.writeFileSync(embeddedOut, embeddedHtml, "utf8");
  fs.writeFileSync(standaloneOut, standaloneHtml, "utf8");
  console.log("Built both panels from web-admin/admin_panel.template.html:");
  console.log(" - " + path.relative(root, embeddedOut));
  console.log(" - " + path.relative(root, standaloneOut));
}

if (require.main === module) {
  main();
}

module.exports = { buildEmbeddedHtml, buildStandaloneHtml, main };
