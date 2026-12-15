(function () {
    var DEFAULT_THEME = "#818CF8";
    var STORAGE_THEME = "uniqueSelectBrowser.theme";

    var SUPPORT_WALLETS = {
        btc: { label: "BTC Network (Native SegWit)", address: "bc1q7r5hnwsxkz9krrekkwvs0xalapumsjca27su4j" },
        bnb: { label: "BNB Smart Chain (BEP20)", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        polygon: { label: "Polygon Network (POL / MATIC)", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        ethereum: { label: "Ethereum Network (ERC20)", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        usdc: { label: "USDC · Ethereum / Polygon / BNB", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" },
        usdt: { label: "USDT · Ethereum / Polygon / BNB", address: "0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34" }
    };

    var BUILTIN_ENGINES = [
        { id: "google", name: "Google" },
        { id: "duckduckgo", name: "DuckDuckGo" },
        { id: "startpage", name: "Startpage" },
        { id: "brave", name: "Brave Search" },
        { id: "qwant", name: "Qwant" },
        { id: "bing", name: "Bing" }
    ];

    var DNS_PRESETS = {
        "system": true,
        "https://cloudflare-dns.com/dns-query": true,
        "https://dns.adguard-dns.com/dns-query": true,
        "https://dns.quad9.net/dns-query": true,
        "https://dns.google/dns-query": true
    };

    var state = {
        prefs: {
            searchEngine: "google",
            adShield: true,
            httpsOnly: true,
            desktopMode: false,
            nightPage: false,
            blueLight: false,
            blueIntensity: 50,
            customDns: "system",
            customDnsLabel: "System Default"
        },
        customEngines: [],
        bookmarks: [],
        history: [],
        downloads: [],
        tabs: [],
        activeTabId: -1,
        totalBlocked: 0,
        androidVersion: "?",
        apiLevel: 0,
        webviewVersion: "System WebView"
    };

    var privateNewTab = false;
    var activeSubTab = "tabs";
    var toastTimer = 0;

    function $(id) {
        return document.getElementById(id);
    }

    function escapeHtml(text) {
        return String(text || "")
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;");
    }

    function extractHost(url) {
        var s = String(url || "").replace(/^https?:\/\//i, "").replace(/^www\./i, "");
        var idx = s.indexOf("/");
        return idx >= 0 ? s.substring(0, idx) : s;
    }

    function validHex(value) {
        var hex = (value || "").replace(/\s/g, "");
        if (hex && hex.charAt(0) !== "#") hex = "#" + hex;
        return /^#[0-9a-fA-F]{6}$/.test(hex) ? hex.toUpperCase() : null;
    }

    function applyTheme(value, save) {
        var hex = validHex(value);
        if (!hex) return false;
        var r = parseInt(hex.substr(1, 2), 16);
        var g = parseInt(hex.substr(3, 2), 16);
        var b = parseInt(hex.substr(5, 2), 16);
        var lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
        var onColor = lum > 0.54 ? "#0B0E14" : "#FFFFFF";
        var softBg = "rgba(" + r + "," + g + "," + b + ",0.15)";
        var softBorder = "rgba(" + r + "," + g + "," + b + ",0.42)";

        var style = $("dynamicTheme");
        if (!style) {
            style = document.createElement("style");
            style.id = "dynamicTheme";
            document.getElementsByTagName("head")[0].appendChild(style);
        }
        style.textContent =
            ".accent-text,.brand-icon,.bottom-opt-btn svg,.crypto-coin-badge,.about-ver,.strip-action,.mini-action-btn,.list-badge:not(.private-badge){color:" + hex + "!important;}" +
            ".accent-fill,.btn-primary-balanced,.btn-modal-save:not(.btn-danger-fill),.omnibox-go,.resume-btn{background-color:" + hex + "!important;border-color:" + hex + "!important;color:" + onColor + "!important;}" +
            ".state-pill:not(.state-private):not(.state-warn),.chip-accent,.dial-badge,.btn-copy-crypto,.about-icon-badge{background-color:" + softBg + "!important;border-color:" + softBorder + "!important;color:" + hex + "!important;}" +
            ".list-item-row.active-tab-row,.omnibox-row:focus-within,.theme-hex:focus,.modal-input:focus{border-color:" + hex + "!important;}" +
            ".switch-mini input:checked + .slider-mini{background-color:" + hex + "!important;}" +
            ".omnibox-dot:not(.private-dot){background-color:" + hex + "!important;}";

        if ($("themePreview")) $("themePreview").style.backgroundColor = hex;
        if ($("themeHex")) $("themeHex").value = hex;

        if (save) {
            try { localStorage.setItem(STORAGE_THEME, hex); } catch (ignored) {}
            if (window.AndroidBrowser && AndroidBrowser.saveThemeColor) {
                AndroidBrowser.saveThemeColor(hex);
            }
        }
        return true;
    }

    function showToast(msg) {
        var toast = $("toast");
        if (!toast) return;
        toast.textContent = msg;
        toast.className = "toast show";
        window.clearTimeout(toastTimer);
        toastTimer = window.setTimeout(function () {
            toast.className = "toast";
        }, 2300);
    }

    function openModal(id) {
        var el = $(id);
        if (!el) return;
        el.style.display = "flex";
        if (window.AndroidBrowser && AndroidBrowser.setModalOpen) {
            AndroidBrowser.setModalOpen(true);
        }
    }

    function closeModal(id) {
        var el = $(id);
        if (el) el.style.display = "none";
        syncModalFlag();
    }

    function syncModalFlag() {
        var anyOpen = false;
        var modals = document.querySelectorAll(".modal-overlay");
        for (var i = 0; i < modals.length; i++) {
            if (modals[i].style.display !== "none") {
                anyOpen = true;
                break;
            }
        }
        if (window.AndroidBrowser && AndroidBrowser.setModalOpen) {
            AndroidBrowser.setModalOpen(anyOpen);
        }
    }

    window.closeTopModal = function () {
        var modals = document.querySelectorAll(".modal-overlay");
        for (var i = modals.length - 1; i >= 0; i--) {
            if (modals[i].style.display !== "none") {
                modals[i].style.display = "none";
                break;
            }
        }
        syncModalFlag();
    };

    function switchMainTab(tabId) {
        var panels = document.querySelectorAll(".tab-panel");
        for (var i = 0; i < panels.length; i++) {
            panels[i].className = panels[i].id === tabId ? "tab-panel active" : "tab-panel";
        }
        var btns = document.querySelectorAll(".tab-btn");
        for (var j = 0; j < btns.length; j++) {
            var target = btns[j].getAttribute("data-tab");
            btns[j].className = target === tabId ? "tab-btn active" : "tab-btn";
        }
    }

    window.handleBackAction = function () {
        var home = $("tab-home");
        if (home && home.className.indexOf("active") === -1) {
            switchMainTab("tab-home");
            return true;
        }
        return false;
    };

    function getEngineLabel(engineId) {
        for (var i = 0; i < BUILTIN_ENGINES.length; i++) {
            if (BUILTIN_ENGINES[i].id === engineId) return BUILTIN_ENGINES[i].name;
        }
        var customs = state.customEngines || [];
        for (var j = 0; j < customs.length; j++) {
            if (customs[j].id === engineId) return customs[j].name;
        }
        return "Google";
    }

    function renderAll() {
        renderEngineSelect();
        renderHeroAndShield();
        renderSpeedDial();
        renderLibrary();
        renderDownloads();
        renderCustomEnginesList();
    }

    function renderEngineSelect() {
        var sel = $("selectEngine");
        if (!sel) return;
        var current = (state.prefs && state.prefs.searchEngine) || "google";
        var html = "";
        for (var i = 0; i < BUILTIN_ENGINES.length; i++) {
            var b = BUILTIN_ENGINES[i];
            html += '<option value="' + escapeHtml(b.id) + '">' + escapeHtml(b.name) + '</option>';
        }
        var customs = state.customEngines || [];
        for (var j = 0; j < customs.length; j++) {
            var c = customs[j];
            html += '<option value="' + escapeHtml(c.id) + '">' + escapeHtml(c.name) + '</option>';
        }
        sel.innerHTML = html;
        sel.value = current;
        if (sel.value !== current) sel.value = "google";
    }

    function kelvinForPercent(pct) {
        var t = Math.max(0, Math.min(1, (pct - 10) / 75));
        return Math.round((5800 - t * 4200) / 50) * 50;
    }

    function renderHeroAndShield() {
        var p = state.prefs || {};
        var shieldOn = p.adShield !== false;
        var pill = $("heroStatePill");
        var headerBadge = $("headerBadge");
        var modeBtn = $("btnTogglePrivate");
        var modeLbl = $("omniboxModeLabel");
        var omniDot = $("omniboxModeDot");
        var omniIn = $("omniboxInput");
        var engineName = getEngineLabel(p.searchEngine || "google");

        if (privateNewTab) {
            pill.textContent = "INCOGNITO";
            pill.className = "state-pill state-private";
            modeBtn.className = "omnibox-mode-pill private-active";
            if (modeLbl) modeLbl.textContent = "Private";
            omniDot.className = "omnibox-dot private-dot";
            omniIn.placeholder = "Private search " + engineName + " or URL…";
        } else if (shieldOn) {
            pill.textContent = "PROTECTED";
            pill.className = "state-pill";
            modeBtn.className = "omnibox-mode-pill";
            if (modeLbl) modeLbl.textContent = "Standard";
            omniDot.className = "omnibox-dot";
            omniIn.placeholder = "Search " + engineName + " or enter URL…";
        } else {
            pill.textContent = "SHIELD OFF";
            pill.className = "state-pill state-warn";
            modeBtn.className = "omnibox-mode-pill";
            if (modeLbl) modeLbl.textContent = "Standard";
            omniDot.className = "omnibox-dot";
            omniIn.placeholder = "Search " + engineName + " or enter URL…";
        }

        headerBadge.textContent = shieldOn ? "Shield Active" : "Shield Paused";

        var activeTab = null;
        for (var i = 0; i < state.tabs.length; i++) {
            if (state.tabs[i].id === state.activeTabId) {
                activeTab = state.tabs[i];
                break;
            }
        }
        var stdCount = 0;
        var privCount = 0;
        for (var c = 0; c < state.tabs.length; c++) {
            if (state.tabs[c].isPrivate) privCount++;
            else stdCount++;
        }

        $("heroTitle").textContent = activeTab && activeTab.url ? (activeTab.title || activeTab.host || "Active Tab") : "Ready to Browse";
        $("chipBlocked").textContent = (state.totalBlocked || 0) + " Blocked";
        $("chipTabs").textContent = privCount > 0
            ? (stdCount + " Tabs · " + privCount + " Priv")
            : (stdCount + (stdCount === 1 ? " Tab" : " Tabs"));
        $("chipEngine").textContent = engineName;
        $("tabCountBadge").textContent = String(state.tabs.length);

        var resumeBar = $("resumeBar");
        if (activeTab && activeTab.url) {
            resumeBar.style.display = "flex";
            $("resumeTitle").textContent = activeTab.title || activeTab.host || activeTab.url;
        } else {
            resumeBar.style.display = "none";
        }

        var dnsLabel = p.customDnsLabel || "System Default";
        $("infoShieldDns").textContent = (state.totalBlocked || 0) + " · " + dnsLabel;
        $("infoEngineOs").textContent = (state.webviewVersion || "WebView") + " · Android " + (state.androidVersion || "?");
        $("dnsSubLabel").textContent = dnsLabel;

        $("toggleAdShield").checked = p.adShield !== false;
        $("toggleHttpsOnly").checked = p.httpsOnly !== false;
        $("toggleDesktop").checked = !!p.desktopMode;
        $("toggleNight").checked = !!p.nightPage;
        $("toggleBlueLight").checked = !!p.blueLight;
        var blueVal = Math.max(10, Math.min(85, Number(p.blueIntensity || 50)));
        $("rangeBlueLight").value = String(blueVal);
        $("bluePercentBadge").textContent = blueVal + "% · " + kelvinForPercent(blueVal) + "K";
    }

    function renderSpeedDial() {
        var grid = $("speedDialGrid");
        var pinned = [];
        var list = state.bookmarks || [];
        for (var i = 0; i < list.length && pinned.length < 6; i++) {
            if (list[i].pinned !== false) pinned.push(list[i]);
        }

        if (pinned.length === 0) {
            grid.innerHTML =
                '<div class="empty-state">' +
                '  <div class="empty-title">Your Speed Dial is clean</div>' +
                '  <div class="empty-sub">Tap + Add Site above or search below to begin browsing.</div>' +
                '</div>';
            return;
        }

        var html = "";
        var totalSlots = 6;
        for (var r = 0; r < 3; r++) {
            html += '<div class="dial-row' + (r === 2 ? ' last-row' : '') + '">';
            for (var c = 0; c < 2; c++) {
                var idx = r * 2 + c;
                if (idx < pinned.length) {
                    var item = pinned[idx];
                    var title = item.title || extractHost(item.url) || "Site";
                    var host = item.tag || extractHost(item.url);
                    var glyph = title.charAt(0).toUpperCase() || "W";
                    html += '<div class="dial-tile" data-url="' + escapeHtml(item.url) + '">';
                    html += '  <div class="dial-top">';
                    html += '    <span class="dial-badge">' + escapeHtml(glyph) + '</span>';
                    html += '    <button type="button" class="dial-remove" data-remove-url="' + escapeHtml(item.url) + '" aria-label="Remove">×</button>';
                    html += '  </div>';
                    html += '  <div class="dial-title">' + escapeHtml(title) + '</div>';
                    html += '  <div class="dial-host">' + escapeHtml(host) + '</div>';
                    html += '</div>';
                } else if (idx === pinned.length && pinned.length < totalSlots) {
                    html += '<button type="button" class="dial-tile dial-placeholder" data-add-dial="1">';
                    html += '  <span class="dial-placeholder-text">+ Add Site</span>';
                    html += '</button>';
                } else {
                    html += '<div class="dial-tile dial-placeholder" style="opacity:0.35;pointer-events:none;">';
                    html += '  <span class="dial-placeholder-text">Empty Slot</span>';
                    html += '</div>';
                }
            }
            html += '</div>';
        }
        grid.innerHTML = html;

        var tiles = grid.querySelectorAll(".dial-tile[data-url]");
        for (var t = 0; t < tiles.length; t++) {
            tiles[t].addEventListener("click", function (ev) {
                if (ev.target && ev.target.getAttribute("data-remove-url")) return;
                var url = this.getAttribute("data-url");
                if (url && window.AndroidBrowser) {
                    AndroidBrowser.openUrl(url, state.tabs.length === 0 || privateNewTab, privateNewTab);
                }
            });
        }
        var removes = grid.querySelectorAll("[data-remove-url]");
        for (var rm = 0; rm < removes.length; rm++) {
            removes[rm].addEventListener("click", function (ev) {
                ev.stopPropagation();
                var url = this.getAttribute("data-remove-url");
                if (url && window.AndroidBrowser) {
                    AndroidBrowser.removeBookmark(url);
                    showToast("Removed from Speed Dial");
                }
            });
        }
        var adds = grid.querySelectorAll("[data-add-dial]");
        for (var a = 0; a < adds.length; a++) {
            adds[a].addEventListener("click", function () {
                openAddBookmarkModal(true);
            });
        }
    }

    var MONTHS_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
    var MONTHS_FULL = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];

    function getIsoWeekInfo(date) {
        var d = new Date(date.getFullYear(), date.getMonth(), date.getDate());
        var dayNum = d.getDay() || 7;
        d.setDate(d.getDate() + 4 - dayNum);
        var yearStart = new Date(d.getFullYear(), 0, 1);
        var weekNo = Math.ceil((((d - yearStart) / 86400000) + 1) / 7);
        return { week: weekNo, weekYear: d.getFullYear() };
    }

    function historyGroupLabel(ts) {
        var d = new Date(Number(ts) || Date.now());
        var now = new Date();
        var wk = getIsoWeekInfo(d);
        var nowWk = getIsoWeekInfo(now);
        var monthYear = MONTHS_FULL[d.getMonth()] + " " + d.getFullYear();

        if (d.toDateString() === now.toDateString()) {
            return "Today · Week " + wk.week + " · " + monthYear;
        }
        var yest = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 1);
        if (d.toDateString() === yest.toDateString()) {
            return "Yesterday · Week " + wk.week + " · " + monthYear;
        }
        if (wk.week === nowWk.week && wk.weekYear === nowWk.weekYear) {
            return "This Week · Week " + wk.week + " · " + monthYear;
        }
        var prevWeekDate = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 7);
        var prevWk = getIsoWeekInfo(prevWeekDate);
        if (wk.week === prevWk.week && wk.weekYear === prevWk.weekYear) {
            return "Last Week · Week " + wk.week + " · " + monthYear;
        }
        if (d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear()) {
            return "Earlier This Month · " + monthYear;
        }
        return monthYear;
    }

    function formatHistoryTime(ts) {
        if (!ts) return "";
        var d = new Date(Number(ts));
        var wk = getIsoWeekInfo(d);
        var h = d.getHours();
        var m = d.getMinutes();
        var am = h >= 12 ? "PM" : "AM";
        h = h % 12 || 12;
        var timeStr = h + ":" + (m < 10 ? "0" : "") + m + " " + am;
        return MONTHS_SHORT[d.getMonth()] + " " + d.getDate() + ", " + d.getFullYear() + " · " + timeStr + " · Wk " + wk.week;
    }

    function renderLibrary() {
        var stdTabs = [];
        var privTabs = [];
        for (var x = 0; x < state.tabs.length; x++) {
            if (state.tabs[x].isPrivate) privTabs.push(state.tabs[x]);
            else stdTabs.push(state.tabs[x]);
        }

        $("subBtnTabs").textContent = "Tabs (" + stdTabs.length + ")";
        $("subBtnPrivate").textContent = "Private (" + privTabs.length + ")";
        $("subBtnBookmarks").textContent = "Saved (" + state.bookmarks.length + ")";
        $("subBtnHistory").textContent = "History (" + state.history.length + ")";

        var subBtns = document.querySelectorAll(".sub-tab-btn");
        for (var i = 0; i < subBtns.length; i++) {
            var k = subBtns[i].getAttribute("data-sub");
            if (k === activeSubTab) {
                subBtns[i].className = k === "private" ? "sub-tab-btn private-sub-active" : "sub-tab-btn active";
            } else {
                subBtns[i].className = "sub-tab-btn";
            }
        }

        var listBox = $("libraryList");
        var btnPrimary = $("btnSubPrimary");
        var btnSecondary = $("btnSubSecondary");

        if (activeSubTab === "tabs" || activeSubTab === "private") {
            var isPrivSec = activeSubTab === "private";
            var list = isPrivSec ? privTabs : stdTabs;
            btnPrimary.textContent = isPrivSec ? "+ New Private" : "+ New Tab";
            btnSecondary.textContent = isPrivSec ? "Close Private" : "Close Tabs";
            if (!list.length) {
                listBox.innerHTML = isPrivSec
                    ? '<div class="empty-state"><div class="empty-title">No private tabs open</div><div class="empty-sub">Private tabs stay separate from standard tabs and leave no history.</div></div>'
                    : '<div class="empty-state"><div class="empty-title">No open tabs</div><div class="empty-sub">Search or enter a URL below to open a tab.</div></div>';
                return;
            }
            var thtml = "";
            for (var t = 0; t < list.length; t++) {
                var tab = list[t];
                var isActive = tab.id === state.activeTabId;
                var letter = (tab.title || tab.host || "T").charAt(0).toUpperCase();
                thtml += '<div class="list-item-row' + (isActive ? ' active-tab-row' : '') + '">';
                thtml += '  <button type="button" class="list-item-main" data-switch-tab="' + tab.id + '">';
                thtml += '    <span class="list-badge' + (tab.isPrivate ? ' private-badge' : '') + '">' + escapeHtml(tab.isPrivate ? "P" : letter) + '</span>';
                thtml += '    <span class="list-copy">';
                thtml += '      <span class="list-title">' + escapeHtml(tab.title || "New Tab") + '</span>';
                thtml += '      <span class="list-sub">' + escapeHtml((tab.isPrivate ? "Incognito · " : "") + (tab.host || tab.url || "Ready")) + '</span>';
                thtml += '    </span>';
                thtml += '  </button>';
                thtml += '  <button type="button" class="list-close-btn" data-close-tab="' + tab.id + '" aria-label="Close tab">×</button>';
                thtml += '</div>';
            }
            listBox.innerHTML = thtml;
        } else if (activeSubTab === "bookmarks") {
            btnPrimary.textContent = "+ Save Site";
            btnSecondary.textContent = "Home Speed Dial";
            if (!state.bookmarks.length) {
                listBox.innerHTML = '<div class="empty-state"><div class="empty-title">No saved bookmarks</div><div class="empty-sub">Tap + Save Site below to bookmark any website.</div></div>';
                return;
            }
            var bhtml = "";
            for (var b = 0; b < state.bookmarks.length; b++) {
                var bm = state.bookmarks[b];
                var bLetter = (bm.title || "B").charAt(0).toUpperCase();
                bhtml += '<div class="list-item-row">';
                bhtml += '  <button type="button" class="list-item-main" data-open-url="' + escapeHtml(bm.url) + '">';
                bhtml += '    <span class="list-badge">' + escapeHtml(bLetter) + '</span>';
                bhtml += '    <span class="list-copy">';
                bhtml += '      <span class="list-title">' + escapeHtml(bm.title || bm.url) + '</span>';
                bhtml += '      <span class="list-sub">' + escapeHtml(extractHost(bm.url)) + '</span>';
                bhtml += '    </span>';
                bhtml += '  </button>';
                bhtml += '  <button type="button" class="list-close-btn" data-del-bookmark="' + escapeHtml(bm.url) + '" aria-label="Delete bookmark">×</button>';
                bhtml += '</div>';
            }
            listBox.innerHTML = bhtml;
        } else {
            btnPrimary.textContent = "+ Save Site";
            btnSecondary.textContent = "Clear History";
            if (!state.history.length) {
                listBox.innerHTML = '<div class="empty-state"><div class="empty-title">History is clear</div><div class="empty-sub">Pages you visit in Standard tabs appear here with date, week, month, and year.</div></div>';
                return;
            }
            var hhtml = "";
            var lastGroup = "";
            for (var h = 0; h < state.history.length; h++) {
                var hi = state.history[h];
                var grp = historyGroupLabel(hi.visitedAt);
                if (grp !== lastGroup) {
                    hhtml += '<div class="history-group-header">' + escapeHtml(grp) + '</div>';
                    lastGroup = grp;
                }
                var hLetter = (hi.title || "H").charAt(0).toUpperCase();
                var whenStr = formatHistoryTime(hi.visitedAt);
                var subLine = extractHost(hi.url) + (whenStr ? (" · " + whenStr) : "");
                hhtml += '<div class="list-item-row">';
                hhtml += '  <button type="button" class="list-item-main" data-open-url="' + escapeHtml(hi.url) + '">';
                hhtml += '    <span class="list-badge">' + escapeHtml(hLetter) + '</span>';
                hhtml += '    <span class="list-copy">';
                hhtml += '      <span class="list-title">' + escapeHtml(hi.title || hi.url) + '</span>';
                hhtml += '      <span class="list-sub">' + escapeHtml(subLine) + '</span>';
                hhtml += '    </span>';
                hhtml += '  </button>';
                hhtml += '  <button type="button" class="list-close-btn" data-del-history="' + h + '" aria-label="Delete history item">×</button>';
                hhtml += '</div>';
            }
            listBox.innerHTML = hhtml;
        }
    }

    function renderCustomEnginesList() {
        var wrap = $("customEnginesWrap");
        var list = $("customEnginesList");
        if (!wrap || !list) return;
        var customs = state.customEngines || [];
        if (!customs.length) {
            wrap.style.display = "none";
            list.innerHTML = "";
            return;
        }
        wrap.style.display = "block";
        var html = "";
        for (var i = 0; i < customs.length; i++) {
            var c = customs[i];
            html += '<div class="custom-eng-row">';
            html += '  <span class="custom-eng-name">' + escapeHtml(c.name) + ' · ' + escapeHtml(extractHost(c.template)) + '</span>';
            html += '  <button type="button" class="list-close-btn" style="width:26px;height:26px;margin-left:0;" data-del-engine="' + escapeHtml(c.id) + '" aria-label="Remove engine">×</button>';
            html += '</div>';
        }
        list.innerHTML = html;
    }

    function renderDownloads() {
        var box = $("downloadsList");
        if (!box) return;
        var list = state.downloads || [];
        if (!list.length) {
            box.innerHTML = '<div class="empty-state"><div class="empty-title">No downloads yet</div><div class="empty-sub">Files you download from websites appear here.</div></div>';
            return;
        }
        var html = "";
        for (var i = 0; i < list.length; i++) {
            var d = list[i];
            html += '<div class="list-item-row">';
            html += '  <div class="list-item-main" style="cursor:default;">';
            html += '    <span class="list-badge">↓</span>';
            html += '    <span class="list-copy">';
            html += '      <span class="list-title">' + escapeHtml(d.name || "Downloaded file") + '</span>';
            html += '      <span class="list-sub">' + escapeHtml(extractHost(d.url)) + '</span>';
            html += '    </span>';
            html += '  </div>';
            html += '</div>';
        }
        box.innerHTML = html;
    }

    function openAddBookmarkModal(pinnedDefault) {
        $("bmTitleInput").value = "";
        $("bmUrlInput").value = "";
        $("bmPinnedInput").checked = !!pinnedDefault;
        openModal("addBookmarkModal");
        window.setTimeout(function () { $("bmTitleInput").focus(); }, 60);
    }

    function openDnsModal() {
        var cur = (state.prefs && state.prefs.customDns) || "system";
        if (DNS_PRESETS[cur]) {
            $("dnsPresetSelect").value = cur;
            $("dnsCustomWrap").style.display = "none";
            $("dnsEndpointInput").value = "";
        } else {
            $("dnsPresetSelect").value = "custom";
            $("dnsCustomWrap").style.display = "block";
            $("dnsEndpointInput").value = cur;
        }
        $("dnsTestStatus").textContent = "";
        openModal("dnsModal");
    }

    function selectedDnsEndpoint() {
        var preset = $("dnsPresetSelect").value;
        if (preset === "custom") {
            return $("dnsEndpointInput").value.trim();
        }
        return preset;
    }

    function updateCryptoDisplay() {
        var coin = $("selectCryptoCoin").value;
        var entry = SUPPORT_WALLETS[coin] || SUPPORT_WALLETS.btc;
        $("cryptoBadge").textContent = entry.label;
        $("cryptoAddressDisplay").textContent = entry.address;
    }

    function wireEvents() {
        var tabBtns = document.querySelectorAll(".tab-btn");
        for (var i = 0; i < tabBtns.length; i++) {
            tabBtns[i].addEventListener("click", function () {
                switchMainTab(this.getAttribute("data-tab"));
            });
        }

        var subBtns = document.querySelectorAll(".sub-tab-btn");
        for (var s = 0; s < subBtns.length; s++) {
            subBtns[s].addEventListener("click", function () {
                activeSubTab = this.getAttribute("data-sub");
                renderLibrary();
            });
        }

        $("libraryList").addEventListener("click", function (ev) {
            var el = ev.target;
            while (el && el !== this) {
                if (el.getAttribute("data-switch-tab")) {
                    var id = Number(el.getAttribute("data-switch-tab"));
                    if (window.AndroidBrowser) AndroidBrowser.switchToTab(id);
                    return;
                }
                if (el.getAttribute("data-close-tab")) {
                    var cid = Number(el.getAttribute("data-close-tab"));
                    if (window.AndroidBrowser) AndroidBrowser.closeTab(cid);
                    return;
                }
                if (el.getAttribute("data-open-url")) {
                    var url = el.getAttribute("data-open-url");
                    if (window.AndroidBrowser) AndroidBrowser.openUrl(url, true, privateNewTab);
                    return;
                }
                if (el.getAttribute("data-del-bookmark")) {
                    var burl = el.getAttribute("data-del-bookmark");
                    if (window.AndroidBrowser) {
                        AndroidBrowser.removeBookmark(burl);
                        showToast("Bookmark removed");
                    }
                    return;
                }
                if (el.getAttribute("data-del-history") !== null) {
                    var hidx = Number(el.getAttribute("data-del-history"));
                    if (window.AndroidBrowser && !isNaN(hidx)) {
                        AndroidBrowser.removeHistoryItem(hidx);
                        showToast("Removed from history");
                    }
                    return;
                }
                el = el.parentNode;
            }
        });

        $("btnTogglePrivate").addEventListener("click", function () {
            privateNewTab = !privateNewTab;
            renderHeroAndShield();
            showToast(privateNewTab ? "Private Mode enabled for next search" : "Standard Mode active");
        });

        $("btnAddDial").addEventListener("click", function () {
            openAddBookmarkModal(true);
        });

        $("btnResumeTab").addEventListener("click", function () {
            if (window.AndroidBrowser) AndroidBrowser.resumeActiveTab();
        });

        $("btnSubPrimary").addEventListener("click", function () {
            if (activeSubTab === "tabs") {
                privateNewTab = false;
                switchMainTab("tab-home");
                renderHeroAndShield();
                $("omniboxInput").focus();
                showToast("Enter URL or search in Standard Mode");
            } else if (activeSubTab === "private") {
                privateNewTab = true;
                switchMainTab("tab-home");
                renderHeroAndShield();
                $("omniboxInput").focus();
                showToast("Enter URL or search in Private Mode");
            } else {
                openAddBookmarkModal(false);
            }
        });

        $("btnSubSecondary").addEventListener("click", function () {
            if (activeSubTab === "tabs") {
                if (window.AndroidBrowser) AndroidBrowser.closeTabsByPrivacy(false);
                showToast("Standard tabs closed");
            } else if (activeSubTab === "private") {
                if (window.AndroidBrowser) AndroidBrowser.closeTabsByPrivacy(true);
                showToast("Private tabs closed");
            } else if (activeSubTab === "bookmarks") {
                switchMainTab("tab-home");
            } else {
                if (window.AndroidBrowser) AndroidBrowser.clearHistory();
                showToast("History cleared");
            }
        });

        $("omniboxForm").addEventListener("submit", function (ev) {
            ev.preventDefault();
            var q = $("omniboxInput").value.trim();
            if (!q) return;
            if (window.AndroidBrowser) {
                AndroidBrowser.openUrl(q, true, privateNewTab);
                $("omniboxInput").value = "";
            }
        });

        $("selectEngine").addEventListener("change", function () {
            if (window.AndroidBrowser) AndroidBrowser.savePref("searchEngine", "str", this.value);
        });
        $("btnOpenEngineModal").addEventListener("click", function () {
            $("engineNameInput").value = "";
            $("engineUrlInput").value = "";
            $("engineDefaultInput").checked = true;
            renderCustomEnginesList();
            openModal("engineModal");
        });
        $("btnSaveCustomEngine").addEventListener("click", function () {
            var name = $("engineNameInput").value.trim();
            var tpl = $("engineUrlInput").value.trim();
            var setDef = $("engineDefaultInput").checked;
            if (!name || !tpl) {
                showToast("Enter engine name and search URL");
                return;
            }
            if (window.AndroidBrowser) AndroidBrowser.addCustomEngine(name, tpl, setDef);
            closeModal("engineModal");
            showToast(setDef ? ("Default search set to " + name) : ("Added " + name));
        });
        $("customEnginesList").addEventListener("click", function (ev) {
            var el = ev.target;
            if (el && el.getAttribute("data-del-engine")) {
                var id = el.getAttribute("data-del-engine");
                if (window.AndroidBrowser) AndroidBrowser.removeCustomEngine(id);
                showToast("Search engine removed");
            }
        });

        $("btnOpenDnsModal").addEventListener("click", openDnsModal);
        $("dnsPresetSelect").addEventListener("change", function () {
            $("dnsCustomWrap").style.display = this.value === "custom" ? "block" : "none";
            $("dnsTestStatus").textContent = "";
        });
        $("btnTestDns").addEventListener("click", function () {
            var ep = selectedDnsEndpoint();
            var host = $("dnsTestHost").value.trim() || "example.com";
            if (!ep) {
                $("dnsTestStatus").textContent = "Enter a DoH URL (https://...) or DNS IP";
                return;
            }
            $("dnsTestStatus").textContent = "Resolving " + host + "…";
            if (window.AndroidBrowser) AndroidBrowser.testCustomDns(host, ep);
        });
        $("btnSaveDns").addEventListener("click", function () {
            var ep = selectedDnsEndpoint();
            if ($("dnsPresetSelect").value === "custom") {
                if (!ep || (!/^https:\/\/.+/i.test(ep) && !/^\d{1,3}(\.\d{1,3}){3}$/.test(ep))) {
                    $("dnsTestStatus").textContent = "Enter a valid https:// DoH URL or IPv4 DNS address";
                    return;
                }
            }
            if (window.AndroidBrowser) AndroidBrowser.savePref("customDns", "str", ep || "system");
            closeModal("dnsModal");
            showToast("DNS setting saved");
        });

        $("toggleAdShield").addEventListener("change", function () {
            if (window.AndroidBrowser) AndroidBrowser.savePref("adShield", "bool", String(this.checked));
        });
        $("toggleHttpsOnly").addEventListener("change", function () {
            if (window.AndroidBrowser) AndroidBrowser.savePref("httpsOnly", "bool", String(this.checked));
        });
        $("toggleDesktop").addEventListener("change", function () {
            if (window.AndroidBrowser) AndroidBrowser.savePref("desktopMode", "bool", String(this.checked));
        });
        $("toggleNight").addEventListener("change", function () {
            if (window.AndroidBrowser) AndroidBrowser.savePref("nightPage", "bool", String(this.checked));
        });
        $("toggleBlueLight").addEventListener("change", function () {
            if (window.AndroidBrowser) AndroidBrowser.savePref("blueLight", "bool", String(this.checked));
        });
        $("rangeBlueLight").addEventListener("input", function () {
            var pct = Number(this.value || 50);
            $("bluePercentBadge").textContent = pct + "% · " + kelvinForPercent(pct) + "K";
            $("toggleBlueLight").checked = true;
            if (window.AndroidBrowser && AndroidBrowser.setBlueLightLive) {
                AndroidBrowser.setBlueLightLive(pct, true);
            }
        });
        $("rangeBlueLight").addEventListener("change", function () {
            if (window.AndroidBrowser) AndroidBrowser.savePref("blueIntensity", "int", this.value);
        });

        $("btnClearDataPrompt").addEventListener("click", function () {
            openModal("clearDataModal");
        });
        $("btnConfirmClearData").addEventListener("click", function () {
            closeModal("clearDataModal");
            if (window.AndroidBrowser) AndroidBrowser.clearBrowsingData();
            showToast("Cookies, cache & history cleared");
        });

        $("btnSaveBookmark").addEventListener("click", function () {
            var title = $("bmTitleInput").value.trim();
            var url = $("bmUrlInput").value.trim();
            var pinned = $("bmPinnedInput").checked;
            if (!url) {
                showToast("Enter a website URL");
                return;
            }
            if (window.AndroidBrowser) AndroidBrowser.addBookmark(title || extractHost(url), url, pinned);
            closeModal("addBookmarkModal");
            showToast(pinned ? "Added to Home Speed Dial" : "Saved to Bookmarks");
        });

        $("btnTheme").addEventListener("click", function () {
            $("themeError").textContent = "";
            openModal("themeModal");
        });
        $("btnDownloads").addEventListener("click", function () {
            renderDownloads();
            openModal("downloadsModal");
        });
        $("btnAbout").addEventListener("click", function () {
            updateCryptoDisplay();
            openModal("aboutModal");
        });

        $("btnClearDownloads").addEventListener("click", function () {
            if (window.AndroidBrowser) AndroidBrowser.clearDownloads();
            showToast("Downloads list cleared");
        });
        $("btnOpenSystemDownloads").addEventListener("click", function () {
            if (window.AndroidBrowser) AndroidBrowser.openSystemDownloads();
        });

        $("themeHex").addEventListener("input", function () {
            var hex = validHex(this.value);
            if (hex) {
                $("themePreview").style.backgroundColor = hex;
                $("themeError").textContent = "";
            }
        });
        $("btnThemeReset").addEventListener("click", function () {
            applyTheme(DEFAULT_THEME, true);
            $("themeError").textContent = "";
            showToast("Default color restored");
        });
        $("btnThemeApply").addEventListener("click", function () {
            var raw = $("themeHex").value;
            if (!applyTheme(raw, true)) {
                $("themeError").textContent = "Enter a valid 6-digit HEX code, e.g. #818CF8";
                return;
            }
            $("themeError").textContent = "";
            closeModal("themeModal");
            showToast("Theme color updated");
        });

        $("selectCryptoCoin").addEventListener("change", updateCryptoDisplay);
        $("btnCopyCryptoAddress").addEventListener("click", function () {
            var addr = $("cryptoAddressDisplay").textContent;
            if (window.AndroidBrowser && AndroidBrowser.copyText) {
                AndroidBrowser.copyText(addr);
            } else if (navigator.clipboard && navigator.clipboard.writeText) {
                navigator.clipboard.writeText(addr);
            }
            showToast("Address copied");
        });
        $("btnVisitRepo").addEventListener("click", function () {
            closeModal("aboutModal");
            if (window.AndroidBrowser) AndroidBrowser.openRepo();
        });

        var closes = document.querySelectorAll("[data-close]");
        for (var c = 0; c < closes.length; c++) {
            closes[c].addEventListener("click", function () {
                closeModal(this.getAttribute("data-close"));
            });
        }
        var overlays = document.querySelectorAll(".modal-overlay");
        for (var o = 0; o < overlays.length; o++) {
            overlays[o].addEventListener("click", function (ev) {
                if (ev.target === this) closeModal(this.id);
            });
        }
    }

    function absorbState(rawState) {
        if (!rawState) return;
        state = rawState;
        state.bookmarks = state.bookmarks || [];
        state.history = state.history || [];
        state.downloads = state.downloads || [];
        state.tabs = state.tabs || [];
        state.customEngines = state.customEngines || [];
        state.prefs = state.prefs || {};
        renderAll();
    }

    window.nativeReady = function (themeHex, initialState) {
        var saved = themeHex || DEFAULT_THEME;
        if (!applyTheme(saved, false)) applyTheme(DEFAULT_THEME, false);
        absorbState(initialState);
    };

    window.onStateUpdated = function (nextState) {
        absorbState(nextState);
    };

    window.onHubShown = function (nextState, targetTab) {
        if (targetTab && targetTab.indexOf(":") !== -1) {
            var parts = targetTab.split(":");
            targetTab = parts[0];
            activeSubTab = parts[1] || "tabs";
        }
        absorbState(nextState);
        if (targetTab) switchMainTab(targetTab);
    };

    window.onHubOpenModal = function (nextState, modalId) {
        absorbState(nextState);
        if (modalId === "downloadsModal") renderDownloads();
        if (modalId === "aboutModal") updateCryptoDisplay();
        openModal(modalId);
    };

    window.onDnsTestResult = function (res) {
        var el = $("dnsTestStatus");
        if (!el || !res) return;
        if (!res.ok) {
            el.textContent = "Lookup failed: " + (res.note || "No response");
            el.style.color = "#fca5a5";
        } else if (res.blocked) {
            el.textContent = res.host + " -> Blocked by DNS (" + (res.ip || "0.0.0.0") + ")";
            el.style.color = "#fbbf24";
        } else {
            el.textContent = res.host + " -> " + (res.ip || "Resolved");
            el.style.color = "#86efac";
        }
    };

    window.focusPrivateMode = function () {
        privateNewTab = true;
        switchMainTab("tab-home");
        renderHeroAndShield();
        $("omniboxInput").focus();
    };

    document.addEventListener("DOMContentLoaded", function () {
        var fallbackTheme = DEFAULT_THEME;
        try { fallbackTheme = localStorage.getItem(STORAGE_THEME) || DEFAULT_THEME; } catch (ignored) {}
        applyTheme(fallbackTheme, false);
        wireEvents();
        updateCryptoDisplay();
        renderAll();
    });
})();
