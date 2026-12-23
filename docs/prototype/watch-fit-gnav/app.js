(function () {
  const STORAGE_KEY = "watch_fit_gnav_proto_v1";

  const ROUTES = [
    {
      id: 0,
      name: "Tuyến 1 · Xe máy đi tắt",
      summary: "6.7 km · 19p · qua Yên Lãng / Trần Quang Diệu",
      totalM: 6700,
      totalS: 1140,
      steps: [
        { m: "START", d: 400, st: "Đ. Mễ Trì", next: "→ Phạm Hùng", remM: 6700, remS: 1140, pts: [[0, 35], [0, -5], [0, -45]] },
        { m: "TURN_RIGHT", d: 200, st: "Đ. Phạm Hùng", next: "→ Yên Lãng", remM: 5100, remS: 880, pts: [[-5, 35], [-5, 0], [30, -25]] },
        { m: "TURN_RIGHT", d: 45, st: "Phố Yên Lãng", next: "← Hoàng Cầu", remM: 3200, remS: 560, pts: [[-4, 35], [-4, 10], [36, 10]] },
        { m: "ROUNDABOUT", ex: 2, d: 150, st: "Vòng xuyến Ô Chợ Dừa", next: "↑ Tôn Đức Thắng", remM: 1800, remS: 320, pts: [[0, 35], [0, 8], [16, -6], [0, -24], [0, -45]] },
        { m: "TURN_LEFT", d: 35, st: "Đ. Nguyễn Thái Học", next: "Đích: Hồ Gươm", remM: 620, remS: 110, pts: [[6, 35], [6, 8], [-34, 8]] },
        { m: "ARRIVE", d: 0, st: "Hồ Gươm (Bên phải)", next: "", remM: 0, remS: 0, pts: [[0, 35], [0, 0]] }
      ]
    },
    {
      id: 1,
      name: "Tuyến 2 · Đường lớn dễ đi",
      summary: "7.6 km · 21p · qua Láng Hạ / Lê Duẩn",
      totalM: 7600,
      totalS: 1260,
      steps: [
        { m: "START", d: 600, st: "Đ. Láng", next: "→ Láng Hạ", remM: 7600, remS: 1260, pts: [[0, 35], [0, -45]] },
        { m: "SLIGHT_RIGHT", d: 180, st: "Phố Láng Hạ", next: "↑ Giảng Võ", remM: 5400, remS: 920, pts: [[-6, 35], [-2, 6], [24, -36]] },
        { m: "STRAIGHT", d: 500, st: "Phố Giảng Võ", next: "→ Lê Duẩn", remM: 3900, remS: 680, pts: [[0, 35], [0, -45]] },
        { m: "U_TURN", d: 80, st: "Đ. Lê Duẩn", next: "→ Hai Bà Trưng", remM: 1500, remS: 270, pts: [[10, 35], [10, -8], [-10, -8], [-10, 26]] },
        { m: "TURN_RIGHT", d: 40, st: "Phố Hai Bà Trưng", next: "Đích: Hồ Gươm", remM: 450, remS: 80, pts: [[-4, 35], [-4, 10], [34, 10]] },
        { m: "ARRIVE", d: 0, st: "Hồ Gươm (Bên phải)", next: "", remM: 0, remS: 0, pts: [[0, 35], [0, 0]] }
      ]
    }
  ];

  const DEFAULT_QR_CARDS = [
    { id: "qr-1", label: "VietQR cá nhân", type: "VIETQR", payload: "vietqr://970407/1903888866/CHU-TK" },
    { id: "qr-2", label: "Ví MoMo", type: "EWALLET", payload: "momo://transfer/0900000000" },
    { id: "qr-3", label: "Thẻ gửi xe", type: "PARKING", payload: "PARK-B2-4812-HN" }
  ];

  const QR_TYPE_LABELS = {
    VIETQR: "VietQR (Chuyển khoản)",
    EWALLET: "Ví điện tử",
    PARKING: "Thẻ gửi xe",
    LOYALTY: "Thành viên"
  };

  function defaultState() {
    return {
      role: "RIDER",
      btConnected: true,
      watchTab: "NAV",
      activePanel: "ROUTE",
      routeIndex: 0,
      stepIndex: 1,
      navState: "NAVIGATING",
      customOverride: null,
      pacing: "BALANCED",
      vibeStrong: true,
      autoWarnColor: true,
      showNext: true,
      qrPinEnabled: false,
      qrUnlocked: true,
      pinBuffer: "",
      qrIndex: 0,
      qrCards: DEFAULT_QR_CARDS.map(c => ({ ...c })),
      logs: [
        { time: "18:39:10", text: "Kết nối Wear Engine P2P thành công (Watch Fit 4)" },
        { time: "18:39:42", text: "Bắt đầu dẫn đường Tuyến 1 · 6.7 km" }
      ]
    };
  }

  let state = loadState();
  let autoTimer = null;
  let toastTimer = null;

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return defaultState();
      const parsed = JSON.parse(raw);
      return { ...defaultState(), ...parsed };
    } catch {
      return defaultState();
    }
  }

  function saveState() {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(state)); } catch {}
  }

  function nowClock() {
    const d = new Date();
    return d.toTimeString().slice(0, 8);
  }

  function pushLog(text) {
    state.logs.unshift({ time: nowClock(), text });
    state.logs = state.logs.slice(0, 30);
  }

  function showToast(msg, warn) {
    const el = document.getElementById("toastBanner");
    el.textContent = msg;
    el.classList.toggle("warn", !!warn);
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 3200);
  }

  function buzzWatch(label) {
    const body = document.querySelector(".watch-body");
    const pill = document.getElementById("vibeIndicator");
    if (body) {
      body.classList.remove("shaking");
      void body.offsetWidth;
      body.classList.add("shaking");
    }
    if (pill) {
      pill.textContent = "Rung: " + label;
      pill.classList.add("buzz");
      setTimeout(() => {
        pill.classList.remove("buzz");
        pill.textContent = "Rung: Chờ";
      }, 1100);
    }
  }

  function currentStep() {
    if (state.customOverride) return state.customOverride;
    const route = ROUTES[state.routeIndex] || ROUTES[0];
    return route.steps[Math.min(state.stepIndex, route.steps.length - 1)];
  }

  function urgencyOf(step) {
    if (state.navState === "OFF_ROUTE" || step.m === "OFF_ROUTE") return { code: "DANGER", label: "SAI ĐƯỜNG", color: "#ef4444", bg: "rgba(239,68,68,0.22)" };
    if (state.navState === "ARRIVED" || step.m === "ARRIVE") return { code: "ARRIVED", label: "HOÀN TẤT", color: "#10b981", bg: "rgba(16,185,129,0.22)" };
    if (step.d <= 50 && state.autoWarnColor && step.m !== "STRAIGHT") return { code: "URGENT", label: "RẼ NGAY!", color: "#f59e0b", bg: "rgba(245,158,11,0.24)" };
    if (step.d <= 250 && step.m !== "STRAIGHT" && step.m !== "START") return { code: "PREP", label: "CHUẨN BỊ", color: "#10b981", bg: "rgba(16,185,129,0.20)" };
    return { code: "NORMAL", label: "TIẾP TỤC", color: "#38bdf8", bg: "rgba(56,189,248,0.20)" };
  }

  function maneuverSvg(m, color, exitNum) {
    const paths = {
      TURN_RIGHT: `<path d="M9 19V9a2 2 0 0 1 2-2h7"/><polyline points="14 3 18 7 14 11"/>`,
      SLIGHT_RIGHT: `<path d="M8 19v-6l7-8"/><polyline points="10 5 15 5 15 10"/>`,
      TURN_LEFT: `<path d="M15 19V9a2 2 0 0 0-2-2H6"/><polyline points="10 3 6 7 10 11"/>`,
      SLIGHT_LEFT: `<path d="M16 19v-6L9 5"/><polyline points="14 5 9 5 9 10"/>`,
      STRAIGHT: `<line x1="12" y1="19" x2="12" y2="5"/><polyline points="7 10 12 5 17 10"/>`,
      START: `<line x1="12" y1="19" x2="12" y2="5"/><polyline points="7 10 12 5 17 10"/>`,
      U_TURN: `<path d="M17 19V9a5 5 0 0 0-10 0v8"/><polyline points="3 13 7 17 11 13"/>`,
      ROUNDABOUT: `<circle cx="12" cy="11" r="5"/><line x1="12" y1="20" x2="12" y2="16"/><polyline points="16 7 20 3"/><polyline points="15 3 20 3 20 8"/>`,
      OFF_ROUTE: `<path d="M10.3 3.9L1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/>`,
      ARRIVE: `<path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"/><line x1="4" y1="22" x2="4" y2="15"/>`
    };
    const body = paths[m] || paths.STRAIGHT;
    const badge = m === "ROUNDABOUT" && exitNum ? `<text x="12" y="14.5" text-anchor="middle" fill="${color}" font-size="7" font-weight="800">${exitNum}</text>` : "";
    return `<svg viewBox="0 0 24 24" width="52" height="52" fill="none" stroke="${color}" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${body}${badge}</svg>`;
  }

  function deterministicQrSvg(payload) {
    // Visual deterministic QR-style matrix (clearly marked offline mockup, no external CDN)
    const size = 21;
    let hash = 2166136261;
    for (let i = 0; i < payload.length; i++) {
      hash ^= payload.charCodeAt(i);
      hash = Math.imul(hash, 16777619);
    }
    const isFinder = (r, c) =>
      (r < 7 && c < 7) || (r < 7 && c >= size - 7) || (r >= size - 7 && c < 7);
    const finderBit = (r, c) => {
      const lr = r >= size - 7 ? r - (size - 7) : r;
      const lc = c >= size - 7 ? c - (size - 7) : c;
      if (lr === 0 || lr === 6 || lc === 0 || lc === 6) return true;
      if (lr >= 2 && lr <= 4 && lc >= 2 && lc <= 4) return true;
      return false;
    };
    let rects = "";
    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) {
        let on = false;
        if (isFinder(r, c)) {
          on = finderBit(r, c);
        } else {
          const mix = Math.imul(hash ^ (r * 31 + c * 17), 2246822519) >>> 0;
          on = (mix & 1) === 1;
        }
        if (on) rects += `<rect x="${c}" y="${r}" width="1" height="1" fill="#0f172a"/>`;
      }
    }
    return `<svg viewBox="0 0 ${size} ${size}" width="112" height="112" shape-rendering="crispEdges" role="img" aria-label="Mã QR minh họa">${rects}</svg>`;
  }

  function buildP2PPayload() {
    const step = currentStep();
    const u = urgencyOf(step);
    const payload = {
      v: 1,
      t: state.watchTab,
      m: state.navState === "OFF_ROUTE" ? "OFF_ROUTE" : step.m,
      ex: step.ex || 0,
      d: step.d,
      st: step.st,
      next: state.showNext ? (step.next || "") : "",
      remM: step.remM,
      remS: step.remS,
      u: u.code,
      alt: ROUTES.length,
      pts: step.pts || [[0, 35], [0, -25]]
    };
    return payload;
  }

  function renderWatch() {
    const dot = document.getElementById("watchConnDot");
    dot.classList.toggle("off", !state.btConnected || state.role === "UNPAIRED");

    document.querySelectorAll(".pager-btn").forEach(btn => {
      const active = btn.dataset.watchTab === state.watchTab;
      btn.classList.toggle("active", active);
      btn.setAttribute("aria-selected", active ? "true" : "false");
    });

    const content = document.getElementById("watchContent");
    const step = currentStep();
    const u = urgencyOf(step);

    if (!state.btConnected && state.watchTab !== "QR") {
      content.innerHTML = `
        <div class="w-offline-box">
          <svg viewBox="0 0 24 24" width="38" height="38" fill="none" stroke="currentColor" stroke-width="2.2"><line x1="2" y1="2" x2="22" y2="22"/><polyline points="6.5 6.5 17.5 17.5 12 23 12 1 17.5 6.5 14 10"/></svg>
          <strong>MẤT KẾT NỐI ĐT</strong>
          <span style="font-size:11px;color:#cbd5e1;">Đang chờ Huawei Health nối lại Bluetooth…</span>
        </div>`;
      return;
    }

    if (state.watchTab === "NAV") {
      const route = ROUTES[state.routeIndex];
      const distText = step.m === "ARRIVE" ? "ĐÃ ĐẾN" : step.d >= 1000 ? `${(step.d / 1000).toFixed(1)} km` : `${step.d} m`;
      const pct = step.m === "ARRIVE" ? 100 : Math.max(12, Math.min(96, 100 - Math.round((step.d / 600) * 84)));
      const remMin = Math.max(0, Math.round((step.remS || 0) / 60));
      const remKm = ((step.remM || 0) / 1000).toFixed(1);
      const canControl = state.role !== "UNPAIRED" && state.btConnected;

      content.innerHTML = `
        <div class="w-nav">
          <div class="w-arrow-box" style="background:${u.bg};">${maneuverSvg(state.navState === "OFF_ROUTE" ? "OFF_ROUTE" : step.m, u.color, step.ex)}</div>
          <div>
            <div class="w-dist" style="color:${u.color};">${distText}</div>
            <span class="w-urgency" style="background:${u.bg};color:${u.color};margin-top:4px;display:inline-block;">${u.label}</span>
          </div>
          <div style="width:100%;">
            <div class="w-street">${escapeHtml(step.st)}</div>
            ${state.showNext && step.next ? `<div class="w-next">Sau đó: ${escapeHtml(step.next)}</div>` : ""}
          </div>
          <div class="w-bar"><div class="w-bar-fill" style="width:${pct}%;background:${u.color};"></div></div>
          <div class="w-footer-meta">
            <span>Tuyến ${route.id + 1} · ${remKm}km</span>
            <span>${step.m === "ARRIVE" ? "Xong" : remMin + " phút"}</span>
          </div>
          <div class="w-ctrl-row">
            <button type="button" class="w-btn w-btn-alt" id="wBtnAlt" ${canControl ? "" : "disabled"}>Đổi tuyến</button>
            <button type="button" class="w-btn w-btn-stop" id="wBtnStop" ${canControl ? "" : "disabled"}>Dừng</button>
          </div>
        </div>`;

      const altBtn = document.getElementById("wBtnAlt");
      const stopBtn = document.getElementById("wBtnStop");
      if (altBtn) altBtn.addEventListener("click", () => handleWatchCommand("NEXT_ROUTE"));
      if (stopBtn) stopBtn.addEventListener("click", () => handleWatchCommand("STOP"));
      return;
    }

    if (state.watchTab === "MAP") {
      const pts = step.pts || [[0, 35], [0, -25]];
      const polyPoints = pts.map(([x, y]) => `${50 + x},${52 + y}`).join(" ");
      const altPts = state.routeIndex === 0 ? "50,87 22,55 34,12" : "50,87 76,55 64,12";
      content.innerHTML = `
        <div class="w-map-wrap">
          <div class="w-map-banner" style="background:${u.bg};color:${u.color};">
            <span>${step.m === "ARRIVE" ? "ĐÃ ĐẾN" : step.d + " m"}</span>
            <span style="color:#fff;font-size:11px;max-width:118px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${escapeHtml(step.st)}</span>
          </div>
          <svg class="w-map-svg" viewBox="0 0 100 100" aria-label="Mini-Map vector tối giản">
            <path d="M0 30H100 M0 65H100 M25 0V100 M75 0V100" stroke="#16233a" stroke-width="2" />
            <polyline points="${altPts}" fill="none" stroke="#3b82f6" stroke-width="3.5" stroke-dasharray="4 3" opacity="0.7" />
            <polyline points="${polyPoints}" fill="none" stroke="#064e3b" stroke-width="10" stroke-linecap="round" stroke-linejoin="round" />
            <polyline points="${polyPoints}" fill="none" stroke="${u.color}" stroke-width="5.5" stroke-linecap="round" stroke-linejoin="round" />
            <polygon points="50,72 58,86 50,82 42,86" fill="#38bdf8" stroke="#fff" stroke-width="1.5" />
          </svg>
          <div class="w-footer-meta">
            <span>Vector P2P (${pts.length} điểm)</span>
            <span>Tuyến ${state.routeIndex + 1}</span>
          </div>
        </div>`;
      return;
    }

    // QR Wallet screen (works offline!)
    if (state.qrPinEnabled && !state.qrUnlocked) {
      const dots = "•".repeat(state.pinBuffer.length) + "○".repeat(4 - state.pinBuffer.length);
      content.innerHTML = `
        <div class="w-qr-wrap">
          <div class="w-qr-label">Nhập PIN Ví QR</div>
          <div style="font-size:20px;letter-spacing:6px;color:#38bdf8;font-weight:800;">${dots}</div>
          <div class="w-pin-pad">
            ${[1, 2, 3, 4, 5, 6, 7, 8, 9, "C", 0, "OK"].map(k => `<button type="button" class="w-pin-key" data-pin="${k}">${k}</button>`).join("")}
          </div>
          <div class="muted" style="font-size:10px;">PIN mẫu: 1234</div>
        </div>`;
      content.querySelectorAll("[data-pin]").forEach(btn => {
        btn.addEventListener("click", () => handlePinKey(btn.dataset.pin));
      });
      return;
    }

    if (state.qrCards.length === 0) {
      content.innerHTML = `<div class="w-offline-box" style="color:#94a3b8;"><strong>Chưa có thẻ QR</strong><span style="font-size:11px;">Thêm thẻ ở tab Ví QR trên điện thoại.</span></div>`;
      return;
    }

    const idx = state.qrIndex % state.qrCards.length;
    const card = state.qrCards[idx];
    content.innerHTML = `
      <div class="w-qr-wrap">
        <div class="w-qr-type">${escapeHtml(QR_TYPE_LABELS[card.type] || card.type)} · Offline</div>
        <div class="w-qr-box">${deterministicQrSvg(card.payload)}</div>
        <div class="w-qr-label">${escapeHtml(card.label)}</div>
        <div class="w-qr-nav">
          <button type="button" class="w-btn w-btn-alt" id="wQrPrev" style="flex:1;">‹ Trước</button>
          <span style="font-size:10px;color:#94a3b8;">${idx + 1}/${state.qrCards.length}</span>
          <button type="button" class="w-btn w-btn-alt" id="wQrNext" style="flex:1;">Sau ›</button>
        </div>
      </div>`;
    document.getElementById("wQrPrev").addEventListener("click", () => {
      state.qrIndex = (state.qrIndex - 1 + state.qrCards.length) % state.qrCards.length;
      saveState();
      renderAll();
    });
    document.getElementById("wQrNext").addEventListener("click", () => {
      state.qrIndex = (state.qrIndex + 1) % state.qrCards.length;
      saveState();
      renderAll();
    });
  }

  function handlePinKey(key) {
    if (key === "C") {
      state.pinBuffer = "";
    } else if (key === "OK") {
      if (state.pinBuffer === "1234") {
        state.qrUnlocked = true;
        state.pinBuffer = "";
        showToast("Đã mở khóa Ví QR trên Watch Fit");
      } else {
        state.pinBuffer = "";
        buzzWatch("Sai PIN");
        showToast("Sai mã PIN (thử 1234)", true);
      }
    } else if (state.pinBuffer.length < 4) {
      state.pinBuffer += key;
      if (state.pinBuffer === "1234") {
        state.qrUnlocked = true;
        state.pinBuffer = "";
        showToast("Đã mở khóa Ví QR trên Watch Fit");
      }
    }
    renderWatch();
  }

  function handleWatchCommand(cmd) {
    if (state.role === "UNPAIRED" || !state.btConnected) {
      showToast("Chưa kết nối Watch Fit — hãy ghép nối Huawei Health.", true);
      return;
    }
    if (cmd === "NEXT_ROUTE") {
      state.routeIndex = (state.routeIndex + 1) % ROUTES.length;
      state.stepIndex = 0;
      state.customOverride = null;
      state.navState = "NAVIGATING";
      pushLog(`Lệnh từ Watch → Đổi sang Tuyến ${state.routeIndex + 1}`);
      buzzWatch("Đổi tuyến");
      showToast(`Đã nhận lệnh P2P từ cổ tay: đổi sang Tuyến ${state.routeIndex + 1}`);
    } else if (cmd === "STOP") {
      stopAutoPlay();
      state.navState = "PREVIEW";
      state.stepIndex = 0;
      state.customOverride = null;
      pushLog("Lệnh từ Watch → Dừng dẫn đường");
      buzzWatch("Đã dừng");
      showToast("Đã nhận lệnh Dừng từ Watch Fit");
    }
    saveState();
    renderAll();
  }

  function renderPanel() {
    // Role buttons
    document.querySelectorAll(".role-btn").forEach(btn => {
      const active = btn.dataset.role === state.role;
      btn.classList.toggle("active", active);
      btn.setAttribute("aria-checked", active ? "true" : "false");
    });

    // Hide P2P JSON tab for non-DEV roles
    const p2pTab = document.getElementById("tabP2P");
    const isDev = state.role === "DEV_TEST";
    p2pTab.classList.toggle("hidden", !isDev);
    if (!isDev && state.activePanel === "P2P") state.activePanel = "ROUTE";

    // Bluetooth button
    const btBtn = document.getElementById("btnToggleBt");
    const btLabel = document.getElementById("btStatusLabel");
    btBtn.classList.toggle("bt-ok", state.btConnected);
    btBtn.classList.toggle("bt-off", !state.btConnected);
    btBtn.setAttribute("aria-pressed", state.btConnected ? "true" : "false");
    btLabel.textContent = state.btConnected ? "Bluetooth: Đã nối" : "Bluetooth: Mất nối";

    // Panel tabs
    document.querySelectorAll(".panel-tab").forEach(btn => {
      const active = btn.dataset.panel === state.activePanel;
      btn.classList.toggle("active", active);
      btn.setAttribute("aria-selected", active ? "true" : "false");
    });
    document.querySelectorAll(".panel-body").forEach(body => {
      body.classList.toggle("hidden", body.id !== `panel-${state.activePanel}`);
    });

    // Route cards
    const routeBox = document.getElementById("routeSelector");
    routeBox.innerHTML = ROUTES.map(r => `
      <button type="button" class="route-card ${r.id === state.routeIndex ? "active" : ""}" data-route-id="${r.id}">
        <strong>${escapeHtml(r.name)}</strong>
        <span>${escapeHtml(r.summary)}</span>
      </button>`).join("");
    routeBox.querySelectorAll("[data-route-id]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.routeIndex = Number(btn.dataset.routeId);
        state.stepIndex = 0;
        state.customOverride = null;
        pushLog(`Chọn ${ROUTES[state.routeIndex].name}`);
        saveState();
        renderAll();
      });
    });

    // Nav state & progress
    const route = ROUTES[state.routeIndex];
    const step = currentStep();
    document.getElementById("navStateBadge").textContent = state.navState;
    document.getElementById("stepIndexText").textContent = `Bước ${state.stepIndex + 1} / ${route.steps.length}`;
    document.getElementById("stepDetailText").textContent = `${step.st} · ${step.d} m`;
    const pct = Math.round(((state.stepIndex + 1) / route.steps.length) * 100);
    document.getElementById("tripProgressFill").style.width = `${pct}%`;

    // RBAC disable controls when UNPAIRED
    const locked = state.role === "UNPAIRED";
    ["btnStartNav", "btnNextStep", "btnAutoPlay", "btnOffRoute", "btnArrive", "btnStopNav", "btnAddQr"].forEach(id => {
      const el = document.getElementById(id);
      if (el) el.disabled = locked;
    });

    // Logs
    document.getElementById("logCountText").textContent = `${state.logs.length} sự kiện`;
    document.getElementById("eventLogList").innerHTML = state.logs.map(l => `
      <li><span>${escapeHtml(l.text)}</span><time>${l.time}</time></li>`).join("");

    // QR list
    document.getElementById("qrCountBadge").textContent = String(state.qrCards.length);
    document.getElementById("chkQrPin").checked = state.qrPinEnabled;
    const qrList = document.getElementById("qrListContainer");
    qrList.innerHTML = state.qrCards.length === 0
      ? `<p class="muted">Chưa có thẻ QR nào.</p>`
      : state.qrCards.map((c, idx) => `
        <div class="qr-item ${idx === state.qrIndex && state.watchTab === "QR" ? "active" : ""}">
          <div class="qr-item-meta">
            <strong>${escapeHtml(c.label)}</strong>
            <span>${escapeHtml(QR_TYPE_LABELS[c.type] || c.type)}</span>
          </div>
          <div class="qr-item-actions">
            <button type="button" class="btn btn-outline" data-qr-push="${idx}" ${locked ? "disabled" : ""}>Hiện trên Watch</button>
            <button type="button" class="btn btn-danger" data-qr-del="${idx}" ${locked ? "disabled" : ""}>Xóa</button>
          </div>
        </div>`).join("");

    qrList.querySelectorAll("[data-qr-push]").forEach(btn => {
      btn.addEventListener("click", () => {
        state.qrIndex = Number(btn.dataset.qrPush);
        state.watchTab = "QR";
        buzzWatch("Mở Ví QR");
        pushLog(`Đẩy thẻ QR "${state.qrCards[state.qrIndex].label}" lên Watch Fit`);
        saveState();
        renderAll();
      });
    });
    qrList.querySelectorAll("[data-qr-del]").forEach(btn => {
      btn.addEventListener("click", () => {
        const i = Number(btn.dataset.qrDel);
        const removed = state.qrCards.splice(i, 1)[0];
        if (state.qrIndex >= state.qrCards.length) state.qrIndex = 0;
        pushLog(`Xóa thẻ QR "${removed.label}"`);
        saveState();
        renderAll();
      });
    });

    // Settings
    document.getElementById("pacingSelect").value = state.pacing;
    document.getElementById("chkVibeStrong").checked = state.vibeStrong;
    document.getElementById("chkAutoSwitchMap").checked = state.autoWarnColor;
    document.getElementById("chkShowNext").checked = state.showNext;

    // P2P JSON Inspector
    const pkt = buildP2PPayload();
    const str = JSON.stringify(pkt, null, 2);
    document.getElementById("p2pJsonView").textContent = str;
    document.getElementById("p2pSizeBadge").textContent = `${new Blob([JSON.stringify(pkt)]).size} B`;
  }

  function renderAll() {
    renderWatch();
    renderPanel();
  }

  function stopAutoPlay() {
    if (autoTimer) {
      clearInterval(autoTimer);
      autoTimer = null;
      const btn = document.getElementById("btnAutoPlay");
      if (btn) btn.textContent = "Tự chạy (2.5s)";
    }
  }

  function escapeHtml(s) {
    return String(s).replace(/[&<>"']/g, ch => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[ch]));
  }

  function wireEvents() {
    // Role switcher
    document.querySelectorAll(".role-btn").forEach(btn => {
      btn.addEventListener("click", () => {
        state.role = btn.dataset.role;
        pushLog(`Đổi vai trò thử nghiệm → ${state.role}`);
        saveState();
        renderAll();
      });
    });

    // Bluetooth toggle
    document.getElementById("btnToggleBt").addEventListener("click", () => {
      state.btConnected = !state.btConnected;
      pushLog(state.btConnected ? "Đã kết nối lại Bluetooth" : "Mô phỏng mất kết nối Bluetooth");
      if (!state.btConnected) buzzWatch("Mất BT");
      saveState();
      renderAll();
    });

    // Reset demo
    document.getElementById("btnResetDemo").addEventListener("click", () => {
      stopAutoPlay();
      localStorage.removeItem(STORAGE_KEY);
      state = defaultState();
      showToast("Đã khôi phục dữ liệu mẫu ban đầu");
      renderAll();
    });

    // Watch tabs & side button
    document.querySelectorAll(".pager-btn").forEach(btn => {
      btn.addEventListener("click", () => {
        state.watchTab = btn.dataset.watchTab;
        if (state.watchTab === "QR" && state.qrPinEnabled) {
          state.qrUnlocked = false;
          state.pinBuffer = "";
        }
        saveState();
        renderAll();
      });
    });
    document.getElementById("watchSideBtn").addEventListener("click", () => {
      state.watchTab = state.watchTab === "QR" ? "NAV" : "QR";
      if (state.watchTab === "QR" && state.qrPinEnabled) {
        state.qrUnlocked = false;
        state.pinBuffer = "";
      }
      saveState();
      renderAll();
    });

    // Phone panel tabs
    document.querySelectorAll(".panel-tab").forEach(btn => {
      btn.addEventListener("click", () => {
        state.activePanel = btn.dataset.panel;
        saveState();
        renderAll();
      });
    });

    // Nav action buttons
    document.getElementById("btnStartNav").addEventListener("click", () => {
      if (state.role === "UNPAIRED") return showToast("Cần ghép nối Huawei Health trước!", true);
      state.navState = "NAVIGATING";
      state.customOverride = null;
      state.watchTab = "NAV";
      buzzWatch("Bắt đầu");
      pushLog(`Bắt đầu dẫn đường ${ROUTES[state.routeIndex].name}`);
      saveState();
      renderAll();
    });

    document.getElementById("btnNextStep").addEventListener("click", () => {
      const steps = ROUTES[state.routeIndex].steps;
      state.customOverride = null;
      state.stepIndex = (state.stepIndex + 1) % steps.length;
      const st = currentStep();
      state.navState = st.m === "ARRIVE" ? "ARRIVED" : "NAVIGATING";
      buzzWatch(st.d <= 50 && state.vibeStrong ? "Dồn 3 nhịp!" : "Nhẹ 1 nhịp");
      pushLog(`P2P → ${st.m} ${st.d}m · ${st.st}`);
      saveState();
      renderAll();
    });

    document.getElementById("btnAutoPlay").addEventListener("click", () => {
      if (autoTimer) {
        stopAutoPlay();
        return;
      }
      document.getElementById("btnAutoPlay").textContent = "Dừng tự chạy";
      autoTimer = setInterval(() => {
        const steps = ROUTES[state.routeIndex].steps;
        if (state.stepIndex >= steps.length - 1) {
          stopAutoPlay();
          return;
        }
        document.getElementById("btnNextStep").click();
      }, 2500);
    });

    document.getElementById("btnOffRoute").addEventListener("click", () => {
      state.navState = "OFF_ROUTE";
      state.customOverride = { m: "OFF_ROUTE", d: 65, st: "Đang dò tuyến mới…", next: "Thuận chiều xe", remM: 3400, remS: 600, pts: [[0, 35], [-20, 12], [-34, -18]] };
      buzzWatch("Cảnh báo lệch!");
      pushLog("Phát hiện lệch > 30m → gửi cảnh báo & dò lại đường thuận chiều");
      saveState();
      renderAll();
    });

    document.getElementById("btnArrive").addEventListener("click", () => {
      stopAutoPlay();
      const steps = ROUTES[state.routeIndex].steps;
      state.customOverride = null;
      state.stepIndex = steps.length - 1;
      state.navState = "ARRIVED";
      buzzWatch("Đến đích!");
      pushLog("Hoàn tất hành trình — đã đến đích");
      saveState();
      renderAll();
    });

    document.getElementById("btnStopNav").addEventListener("click", () => handleWatchCommand("STOP"));

    // Quick maneuver chips
    document.querySelectorAll(".quick-chip").forEach(chip => {
      chip.addEventListener("click", () => {
        state.customOverride = {
          m: chip.dataset.maneuver,
          d: Number(chip.dataset.dist),
          st: chip.dataset.street,
          ex: Number(chip.dataset.exit || 0),
          next: "→ Điểm tiếp theo",
          remM: 2100,
          remS: 380,
          pts: [[0, 35], [0, 8], [chip.dataset.maneuver.includes("LEFT") ? -32 : 32, 8]]
        };
        state.navState = "NAVIGATING";
        state.watchTab = "NAV";
        buzzWatch(Number(chip.dataset.dist) <= 50 && state.vibeStrong ? "Dồn 3 nhịp!" : "Nhẹ 1 nhịp");
        pushLog(`Test nhanh: ${chip.dataset.maneuver} ${chip.dataset.dist}m · ${chip.dataset.street}`);
        saveState();
        renderAll();
      });
    });

    // QR form with real safety validation
    document.getElementById("qrForm").addEventListener("submit", e => {
      e.preventDefault();
      const errEl = document.getElementById("qrFormError");
      const label = document.getElementById("qrLabelInput").value.trim();
      const type = document.getElementById("qrTypeSelect").value;
      const payload = document.getElementById("qrPayloadInput").value.trim();

      const digitsOnly = payload.replace(/[\s-]/g, "");
      if (state.role === "UNPAIRED") {
        errEl.textContent = "Hãy ghép nối Watch Fit trước khi thêm thẻ QR.";
        errEl.classList.remove("hidden");
        return;
      }
      if (state.qrCards.length >= 6) {
        errEl.textContent = "Đã đạt giới hạn 6 thẻ QR (tối ưu bộ nhớ Watch Fit).";
        errEl.classList.remove("hidden");
        return;
      }
      if (label.length < 1 || label.length > 20) {
        errEl.textContent = "Tên thẻ phải từ 1 đến 20 ký tự.";
        errEl.classList.remove("hidden");
        return;
      }
      if (payload.length < 6) {
        errEl.textContent = "Nội dung mã QR tối thiểu 6 ký tự.";
        errEl.classList.remove("hidden");
        return;
      }
      if (/^\d{15,16}$/.test(digitsOnly) || /\bcvv\b/i.test(payload)) {
        errEl.textContent = "Không được nhập số thẻ tín dụng hoặc mã CVV — chỉ lưu mã QR chuyển khoản/thẻ thành viên.";
        errEl.classList.remove("hidden");
        return;
      }

      errEl.classList.add("hidden");
      state.qrCards.push({ id: "qr-" + Date.now(), label, type, payload });
      state.qrIndex = state.qrCards.length - 1;
      state.watchTab = "QR";
      document.getElementById("qrLabelInput").value = "";
      document.getElementById("qrPayloadInput").value = "";
      pushLog(`Thêm & đồng bộ thẻ QR "${label}" lên Watch Fit`);
      showToast(`Đã lưu & hiện "${label}" trên Watch Fit`);
      saveState();
      renderAll();
    });

    document.getElementById("chkQrPin").addEventListener("change", e => {
      state.qrPinEnabled = e.target.checked;
      state.qrUnlocked = !state.qrPinEnabled;
      state.pinBuffer = "";
      saveState();
      renderAll();
    });

    // Settings
    document.getElementById("pacingSelect").addEventListener("change", e => {
      state.pacing = e.target.value;
      pushLog(`Đổi tần suất rung → ${state.pacing}`);
      saveState();
      renderAll();
    });
    document.getElementById("chkVibeStrong").addEventListener("change", e => {
      state.vibeStrong = e.target.checked;
      saveState();
      renderAll();
    });
    document.getElementById("chkAutoSwitchMap").addEventListener("change", e => {
      state.autoWarnColor = e.target.checked;
      saveState();
      renderAll();
    });
    document.getElementById("chkShowNext").addEventListener("change", e => {
      state.showNext = e.target.checked;
      saveState();
      renderAll();
    });
  }

  function startClock() {
    const update = () => {
      const d = new Date();
      document.getElementById("watchClock").textContent =
        String(d.getHours()).padStart(2, "0") + ":" + String(d.getMinutes()).padStart(2, "0");
    };
    update();
    setInterval(update, 30000);
  }

  wireEvents();
  startClock();
  renderAll();
})();
