(() => {
  'use strict';

  const STORAGE_KEY = 'band6_maps_sync_v21_state';
  const START_PT = { x: 92, y: 342 };
  const METERS_PER_PX = 5.2;
  const OFF_ROUTE_THRESHOLD_M = 45;

  const ROLE_LABELS = {
    NEW_USER: 'Người dùng mới (Thiếu quyền)',
    DRIVER: 'Người lái xe (Tiêu chuẩn)',
    DEVELOPER: 'Kỹ thuật / Developer'
  };

  const STATUS_LABELS = {
    UNCONFIGURED: 'Thiếu quyền',
    READY: 'Sẵn sàng',
    LISTENING: 'Đang chờ Google Maps',
    NAVIGATING: 'Đang đồng bộ dẫn đường',
    PAUSED: 'Tạm dừng đồng bộ',
    REROUTING: 'Lệch tuyến — Đang tìm đường mới',
    ARRIVED: 'Đã đến nơi',
    WARNING_BT_LOST: 'Mất kết nối Band 6',
    WARNING_LIVE_UPDATES: 'Lỗi Live Updates'
  };

  const VEHICLE_SPEED_KMH = {
    MOTORBIKE: 28,
    CAR: 24,
    BICYCLE: 14,
    WALK: 5
  };

  const MANEUVER_SVGS = {
    START: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="3 11 22 2 13 21 11 13 3 11"></polygon></svg>',
    STRAIGHT: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><line x1="12" y1="19" x2="12" y2="5"></line><polyline points="5 12 12 5 19 12"></polyline></svg>',
    TURN_LEFT: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 14 4 9 9 4"></polyline><path d="M20 20v-7a4 4 0 0 0-4-4H4"></path></svg>',
    TURN_RIGHT: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="15 14 20 9 15 4"></polyline><path d="M4 20v-7a4 4 0 0 1 4-4h12"></path></svg>',
    ROUNDABOUT: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="23 4 23 10 17 10"></polyline><path d="M20.49 15a9 9 0 1 1-2.12-9.36L23 10"></path></svg>',
    U_TURN: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 14 4 9 9 4"></polyline><path d="M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5v0a5.5 5.5 0 0 1-5.5 5.5H11"></path></svg>',
    OFF_ROUTE: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"></path><line x1="12" y1="9" x2="12" y2="13"></line><line x1="12" y1="17" x2="12.01" y2="17"></line></svg>',
    ARRIVE: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z"></path><line x1="4" y1="22" x2="4" y2="15"></line></svg>',
    UNKNOWN: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"></circle><line x1="12" y1="8" x2="12" y2="12"></line><line x1="12" y1="16" x2="12.01" y2="16"></line></svg>'
  };

  function defaultPlaces() {
    return [
      { id: 'place-ben-thanh', name: 'Chợ Bến Thành', address: 'Lê Lợi, P. Bến Thành, Q.1', x: 484, y: 54, isDefault: true },
      { id: 'place-dan-chu', name: 'Vòng xuyến Dân Chủ', address: 'CMT8 - Võ Thị Sáu, Q.3', x: 308, y: 118, isDefault: true },
      { id: 'place-le-duan', name: 'Nhà thờ Đức Bà / Lê Duẩn', address: '01 Công xã Paris, Q.1', x: 170, y: 118, isDefault: true },
      { id: 'place-nguyen-trai', name: 'Ngã tư Nguyễn Trãi - Nguyễn Huệ', address: 'Đ. Nguyễn Trãi, Q.1', x: 484, y: 226, isDefault: true }
    ];
  }

  function defaultState() {
    return {
      role: 'DRIVER',
      activeTab: 'map',
      syncRunning: false,
      syncPaused: false,
      navStatus: 'READY', // READY | LISTENING | NAVIGATING | PAUSED | REROUTING | ARRIVED
      selectedPlaceId: 'place-ben-thanh',
      customDropPin: null,
      vehicleMode: 'MOTORBIKE',
      selectedRouteKey: 'PRIMARY',
      vehiclePos: { x: START_PT.x, y: START_PT.y },
      progressPercent: 0,
      offRouteMeters: 0,
      snapPoint: { x: START_PT.x, y: START_PT.y },
      env: {
        bluetoothConnected: true,
        liveUpdatesIssue: false,
        cnFirmware: false
      },
      permissions: {
        notificationAccess: true,
        postNotifications: true,
        bluetoothConnect: true,
        ignoreBatteryOpt: true
      },
      settings: {
        thresholds: [
          { value: 500, enabled: true },
          { value: 200, enabled: true },
          { value: 100, enabled: true },
          { value: 50, enabled: true },
          { value: 20, enabled: true }
        ],
        arrowStyle: 'BAND6_CLEAN',
        stripDiacritics: false,
        minCooldownSeconds: 3,
        autoDismissPhoneNotification: true,
        companionApp: 'HUAWEI_HEALTH'
      },
      stats: {
        pushed: 0,
        filtered: 0,
        vibrateCount: 0,
        nextId: 1
      },
      throttle: {
        lastManeuver: null,
        lastStreet: null,
        lastPushedThreshold: null,
        lastPushedAtMs: 0
      },
      activeStep: null,
      logs: [],
      bandInbox: [],
      watchMode: 'popup',
      logFilter: 'ALL',
      logSearch: '',
      places: defaultPlaces(),
      lastRawNotification: null,
      lastDevDecision: null
    };
  }

  let state = loadState();
  let autoDriveTimer = null;
  let toastTimer = null;
  let isDraggingVehicle = false;

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return defaultState();
      const parsed = JSON.parse(raw);
      const base = defaultState();
      return Object.assign(base, parsed, {
        env: Object.assign(base.env, parsed.env || {}),
        permissions: Object.assign(base.permissions, parsed.permissions || {}),
        settings: Object.assign(base.settings, parsed.settings || {}),
        stats: Object.assign(base.stats, parsed.stats || {}),
        throttle: Object.assign(base.throttle, parsed.throttle || {}),
        places: Array.isArray(parsed.places) && parsed.places.length ? parsed.places : defaultPlaces()
      });
    } catch {
      return defaultState();
    }
  }

  function saveState() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      // Ignore quota errors
    }
  }

  // --- Geometry & Simulated Google Maps Routes ---
  function getActiveDestination() {
    if (state.customDropPin) {
      return {
        id: 'custom-pin',
        name: state.customDropPin.name,
        address: 'Ghim tùy chọn trên bản đồ',
        x: state.customDropPin.x,
        y: state.customDropPin.y
      };
    }
    return state.places.find((p) => p.id === state.selectedPlaceId) || state.places[0];
  }

  function buildRoutes(dest) {
    const primaryPts =
      dest.x <= 200 && dest.y <= 150
        ? [START_PT, { x: 170, y: 342 }, { x: 170, y: dest.y }, { x: dest.x, y: dest.y }]
        : dest.x <= 340 && dest.y <= 150
        ? [START_PT, { x: 170, y: 342 }, { x: 170, y: 118 }, { x: dest.x, y: dest.y }]
        : [START_PT, { x: 170, y: 342 }, { x: 170, y: 226 }, { x: 484, y: 226 }, { x: 484, y: dest.y }, { x: dest.x, y: dest.y }];

    // Distinct detour alternate route so km & ETA clearly differ from Primary
    const altPts =
      dest.x <= 200 && dest.y <= 150
        ? [START_PT, { x: 484, y: 342 }, { x: 484, y: 118 }, { x: dest.x, y: dest.y }]
        : dest.x <= 340 && dest.y <= 150
        ? [START_PT, { x: 484, y: 342 }, { x: 484, y: 118 }, { x: dest.x, y: dest.y }]
        : [START_PT, { x: 484, y: 342 }, { x: 484, y: 226 }, { x: 308, y: 226 }, { x: 308, y: 118 }, { x: 484, y: 118 }, { x: 484, y: dest.y }, { x: dest.x, y: dest.y }];

    const streetNamesPrimary =
      dest.x <= 340 && dest.y <= 150
        ? [
            { maneuver: 'TURN_LEFT', street: 'Đ. Cách Mạng T8' },
            { maneuver: 'TURN_RIGHT', street: 'Đ. Lê Duẩn' }
          ]
        : [
            { maneuver: 'TURN_LEFT', street: 'Đ. Cách Mạng T8' },
            { maneuver: 'TURN_RIGHT', street: 'Đ. Nguyễn Trãi' },
            { maneuver: 'TURN_LEFT', street: 'Đ. Nguyễn Huệ' }
          ];

    const streetNamesAlt = [
      { maneuver: 'STRAIGHT', street: 'Đ. Trần Hưng Đạo' },
      { maneuver: 'ROUNDABOUT', street: 'Vòng xuyến Dân Chủ, lối ra thứ 2' },
      { maneuver: 'TURN_RIGHT', street: 'Đ. Lê Duẩn' },
      { maneuver: 'TURN_LEFT', street: dest.name }
    ];

    const makeRoute = (id, label, pts, turnMeta) => {
      const clean = [];
      for (const p of pts) {
        const prev = clean[clean.length - 1];
        if (!prev || Math.hypot(p.x - prev.x, p.y - prev.y) > 4) clean.push(p);
      }
      const segLengths = [];
      let totalPx = 0;
      for (let i = 0; i < clean.length - 1; i++) {
        const d = Math.hypot(clean[i + 1].x - clean[i].x, clean[i + 1].y - clean[i].y);
        segLengths.push(d);
        totalPx += d;
      }
      const totalMeters = Math.max(400, Math.round(totalPx * METERS_PER_PX));
      return { id, label, points: clean, segLengths, totalPx, totalMeters, turnMeta };
    };

    return {
      PRIMARY: makeRoute('PRIMARY', 'Tuyến chính', primaryPts, streetNamesPrimary),
      ALT: makeRoute('ALT', 'Tuyến thay thế', altPts, streetNamesAlt)
    };
  }

  function pointAtDistance(route, distPx) {
    let acc = 0;
    for (let i = 0; i < route.segLengths.length; i++) {
      const len = route.segLengths[i];
      if (distPx <= acc + len || i === route.segLengths.length - 1) {
        const t = len > 0 ? Math.max(0, Math.min(1, (distPx - acc) / len)) : 0;
        const a = route.points[i];
        const b = route.points[i + 1];
        return { x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t, segIndex: i };
      }
      acc += len;
    }
    const last = route.points[route.points.length - 1];
    return { x: last.x, y: last.y, segIndex: route.segLengths.length - 1 };
  }

  function projectOntoRoute(route, px, py) {
    let best = { distPx: Infinity, snapX: route.points[0].x, snapY: route.points[0].y, alongPx: 0, segIndex: 0 };
    let acc = 0;
    for (let i = 0; i < route.segLengths.length; i++) {
      const a = route.points[i];
      const b = route.points[i + 1];
      const dx = b.x - a.x;
      const dy = b.y - a.y;
      const lenSq = dx * dx + dy * dy;
      const t = lenSq > 0 ? Math.max(0, Math.min(1, ((px - a.x) * dx + (py - a.y) * dy) / lenSq)) : 0;
      const sx = a.x + t * dx;
      const sy = a.y + t * dy;
      const d = Math.hypot(px - sx, py - sy);
      if (d < best.distPx) {
        best = { distPx: d, snapX: sx, snapY: sy, alongPx: acc + t * route.segLengths[i], segIndex: i };
      }
      acc += route.segLengths[i];
    }
    return best;
  }

  function pxToLatLng(x, y) {
    return {
      lat: (10.768 + (380 - y) * 0.000045).toFixed(4),
      lng: (106.688 + x * 0.000045).toFixed(4)
    };
  }

  function computeEtaMinutes(distanceMeters) {
    const speed = VEHICLE_SPEED_KMH[state.vehicleMode] || 28;
    return Math.max(1, Math.round((distanceMeters / 1000 / speed) * 60));
  }

  // --- Helpers ---
  function nowTimeStr() {
    return new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
  }
  function shortTimeStr() {
    return new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
  }
  function stripVietnamese(str) {
    return (str || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').replace(/Đ/g, 'D');
  }
  function simulateCnFirmwareFont(str) {
    if (!state.env.cnFirmware) return str;
    return (str || '').replace(/[^\x00-\x7F]/g, (ch) => (ch === '·' || ch === '|' ? ch : '□'));
  }
  function escapeHtml(str) {
    return String(str || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  }

  function hasRequiredPermissions() {
    return Boolean(state.permissions.notificationAccess && state.permissions.postNotifications);
  }
  function missingRequiredNames() {
    const miss = [];
    if (!state.permissions.notificationAccess) miss.push('Notification Access (Đọc thông báo Google Maps)');
    if (!state.permissions.postNotifications) miss.push('POST_NOTIFICATIONS (Phát thông báo)');
    return miss;
  }

  function computeDisplayState() {
    if (!hasRequiredPermissions()) return 'UNCONFIGURED';
    if (!state.syncRunning) return 'READY';
    if (state.env.liveUpdatesIssue) return 'WARNING_LIVE_UPDATES';
    if (!state.env.bluetoothConnected) return 'WARNING_BT_LOST';
    if (state.syncPaused) return 'PAUSED';
    if (state.offRouteMeters > OFF_ROUTE_THRESHOLD_M) return 'REROUTING';
    if (state.navStatus === 'ARRIVED') return 'ARRIVED';
    if (state.activeStep) return 'NAVIGATING';
    return 'LISTENING';
  }

  // --- Core Sync Pipeline: RawMapNotification -> Parser -> Throttle -> Formatter -> Emitter ---
  function parseDistanceMeters(raw) {
    const text = (raw || '').toLowerCase();
    const kmMatch = text.match(/(\d+(?:[.,]\d+)?)\s*km/);
    if (kmMatch) return Math.round(parseFloat(kmMatch[1].replace(',', '.')) * 1000);
    const mMatch = text.match(/(\d+)\s*m\b/);
    if (mMatch) return parseInt(mMatch[1], 10);
    return null;
  }

  function parseGoogleMapsNotification(raw) {
    const title = (raw.title || '').trim();
    const text = (raw.text || '').trim();
    const subText = (raw.subText || '').trim();
    const combinedAscii = stripVietnamese(`${title} ${text}`.toLowerCase());

    let maneuver = 'UNKNOWN';
    let source = 'FALLBACK';
    let roundaboutExit = null;

    if (combinedAscii.includes('da den') || combinedAscii.includes('arrived')) {
      maneuver = 'ARRIVE';
      source = 'TEXT';
    } else if (combinedAscii.includes('chech lo trinh') || combinedAscii.includes('dang tim duong') || combinedAscii.includes('rerouting') || combinedAscii.includes('off route')) {
      maneuver = 'OFF_ROUTE';
      source = 'TEXT';
    } else if (combinedAscii.includes('vong xuyen') || combinedAscii.includes('roundabout')) {
      maneuver = 'ROUNDABOUT';
      source = 'TEXT';
      const exitMatch = combinedAscii.match(/loi ra thu\s*(\d+)|exit\s*(\d+)/);
      if (exitMatch) roundaboutExit = parseInt(exitMatch[1] || exitMatch[2], 10);
    } else if (combinedAscii.includes('quay dau') || combinedAscii.includes('u-turn')) {
      maneuver = 'U_TURN';
      source = 'TEXT';
    } else if (combinedAscii.includes('re phai') || combinedAscii.includes('turn right')) {
      maneuver = 'TURN_RIGHT';
      source = 'TEXT';
    } else if (combinedAscii.includes('re trai') || combinedAscii.includes('turn left')) {
      maneuver = 'TURN_LEFT';
      source = 'TEXT';
    } else if (combinedAscii.includes('di thang') || combinedAscii.includes('head ')) {
      maneuver = 'STRAIGHT';
      source = 'TEXT';
    } else if (combinedAscii.includes('bat dau')) {
      maneuver = 'START';
      source = 'TEXT';
    }

    if (maneuver === 'UNKNOWN' && raw.largeIconType && raw.largeIconType !== 'NONE') {
      maneuver = raw.largeIconType;
      source = 'ICON_HASH';
    }

    const distanceMeters = parseDistanceMeters(title) ?? parseDistanceMeters(text);
    let streetName = text || title || 'Lộ trình hiện tại';
    streetName = streetName
      .replace(/^rẽ\s+(phải|trái)\s+(vào\s+)?/i, '')
      .replace(/^đi\s+thẳng\s+(theo\s+)?/i, '')
      .replace(/^turn\s+(right|left)\s+(onto\s+)?/i, '')
      .trim();
    if (!streetName) streetName = text || title;

    return { maneuver, distanceMeters, streetName, etaText: subText || 'Đang cập nhật', source, roundaboutExit, ongoing: Boolean(raw.ongoing) };
  }

  function maneuverPrefix(maneuver, exitNum) {
    const style = state.settings.arrowStyle;
    const map = {
      ASCII: { START: '>>', STRAIGHT: '^^^', TURN_LEFT: '<<<', TURN_RIGHT: '>>>', U_TURN: '<<U', ROUNDABOUT: exitNum ? `(O)L${exitNum}` : '(O)', OFF_ROUTE: '(!)', ARRIVE: '[OK]', UNKNOWN: '(?)' },
      UNICODE: { START: '▸', STRAIGHT: '↑', TURN_LEFT: '←', TURN_RIGHT: '→', U_TURN: '↩', ROUNDABOUT: exitNum ? `↻L${exitNum}` : '↻', OFF_ROUTE: '!', ARRIVE: '✓', UNKNOWN: '?' },
      TEXT: { START: '[DI]', STRAIGHT: '[THANG]', TURN_LEFT: '[TRAI]', TURN_RIGHT: '[PHAI]', U_TURN: '[QUAY]', ROUNDABOUT: exitNum ? `[VX-L${exitNum}]` : '[VX]', OFF_ROUTE: '[SAI]', ARRIVE: '[DICH]', UNKNOWN: '[?]' }
    };
    return (map[style] || map.ASCII)[maneuver] || '>>';
  }

  function maneuverViLabel(maneuver, exitNum) {
    switch (maneuver) {
      case 'START': return 'Bắt đầu';
      case 'STRAIGHT': return 'Đi thẳng';
      case 'TURN_LEFT': return 'Rẽ trái';
      case 'TURN_RIGHT': return 'Rẽ phải';
      case 'U_TURN': return 'Quay đầu';
      case 'ROUNDABOUT': return exitNum ? `Vòng xuyến L${exitNum}` : 'Vòng xuyến';
      case 'OFF_ROUTE': return 'Tìm đường mới';
      case 'ARRIVE': return 'Đã đến nơi';
      default: return 'Chỉ dẫn';
    }
  }

  function shortenStreetName(rawStreet) {
    let s = (rawStreet || '').trim();
    s = s.replace(/,.*$/, '').replace(/\s*\(test font\)/gi, '').trim();
    if (/^đường\s+số\s+\d+/i.test(s)) {
      s = s.replace(/^đường\s+/i, 'Đ. ');
    } else {
      s = s.replace(/^(vào|theo|tại|đường)\s+/gi, '');
    }
    if (!s) s = (rawStreet || 'Lộ trình').trim();
    return s.length > 22 ? `${s.slice(0, 21).trim()}…` : s;
  }

  function computeProximityPct(distanceMeters, maneuver) {
    if (maneuver === 'ARRIVE' || maneuver === 'OFF_ROUTE') return 100;
    if (distanceMeters === null || distanceMeters === undefined) return 25;
    if (distanceMeters >= 500) return 18;
    if (distanceMeters >= 200) return 42;
    if (distanceMeters >= 100) return 68;
    if (distanceMeters >= 50) return 85;
    return 96;
  }

  function computeUrgency(distanceMeters, maneuver) {
    if (maneuver === 'OFF_ROUTE') return { key: 'danger', pill: 'SAI ĐƯỜNG' };
    if (maneuver === 'ARRIVE') return { key: 'arrived', pill: 'HOÀN TẤT' };
    if (maneuver === 'STRAIGHT' || maneuver === 'ROUNDABOUT' || maneuver === 'START') return { key: 'info', pill: '' };
    if (distanceMeters !== null && distanceMeters <= 50) return { key: 'urgent', pill: 'RẼ NGAY' };
    if (distanceMeters !== null && distanceMeters <= 150) return { key: 'normal', pill: 'CHUẨN BỊ' };
    return { key: 'normal', pill: '' };
  }

  function formatForBand6(step) {
    const label = maneuverViLabel(step.maneuver, step.roundaboutExit);
    const shortStreet = shortenStreetName(step.streetName);
    const etaShort = (step.etaText || '').replace(/\s*phút\s*/i, 'p').replace(/\s*·\s*/g, ' ').replace(/\s*km/i, 'km').trim();
    const dist =
      step.distanceMeters !== null && step.distanceMeters !== undefined && step.maneuver !== 'ARRIVE' && step.maneuver !== 'OFF_ROUTE'
        ? step.distanceMeters >= 1000
          ? `${(step.distanceMeters / 1000).toFixed(1)} km`
          : `${step.distanceMeters} m`
        : '';

    const urgency = computeUrgency(step.distanceMeters, step.maneuver);
    const pct = computeProximityPct(step.distanceMeters, step.maneuver);

    let title = step.maneuver === 'ARRIVE' ? 'Đã đến nơi' : step.maneuver === 'OFF_ROUTE' ? 'Lệch tuyến' : `${dist ? dist + ' · ' : ''}${label}`;
    let body = step.maneuver === 'ARRIVE' ? shortStreet : `${shortStreet}${etaShort ? ' · ' + etaShort : ''}`;

    if (state.settings.stripDiacritics) {
      title = stripVietnamese(title);
      body = stripVietnamese(body);
    }

    const offMeters = step.maneuver === 'OFF_ROUTE' ? (parseDistanceMeters(step.etaText) ?? state.offRouteMeters ?? step.distanceMeters ?? 0) : null;
    return {
      title,
      body,
      distLabel: step.maneuver === 'ARRIVE' ? 'ĐÃ ĐẾN' : step.maneuver === 'OFF_ROUTE' ? `${offMeters} m` : dist || '—',
      actionLabel: state.settings.stripDiacritics ? stripVietnamese(label) : label,
      streetLabel: state.settings.stripDiacritics ? stripVietnamese(shortStreet) : shortStreet,
      etaLabel: state.settings.stripDiacritics ? stripVietnamese(etaShort) : etaShort,
      urgencyKey: urgency.key,
      urgencyPill: urgency.pill,
      progressPct: pct,
      maneuver: step.maneuver,
      titleLength: title.length,
      bodyLength: body.length
    };
  }

  function matchThreshold(distanceMeters) {
    if (distanceMeters === null || distanceMeters === undefined) return null;
    const asc = state.settings.thresholds.filter((t) => t.enabled).map((t) => t.value).sort((a, b) => a - b);
    for (const t of asc) {
      if (distanceMeters <= t) return t;
    }
    return asc[asc.length - 1] ?? null;
  }

  function evaluateThrottle(step, bypassCooldown = false) {
    if (!hasRequiredPermissions()) {
      return { action: 'BLOCKED', reason: `Thiếu quyền: ${missingRequiredNames().join(', ')}` };
    }
    if (!state.syncRunning && step.source !== 'FONT_TEST') {
      return { action: 'BLOCKED', reason: 'Chưa bật đồng bộ (bấm "Bật đồng bộ" trước)' };
    }
    if (state.env.liveUpdatesIssue) {
      return { action: 'BLOCKED', reason: 'Lỗi Live Updates (Android 15/16) — Google Maps đang ẩn text thông báo' };
    }
    if (!state.env.bluetoothConnected) {
      return { action: 'BLOCKED', reason: 'Mất kết nối Bluetooth tới HONOR Band 6' };
    }
    if (state.syncPaused && step.source !== 'FONT_TEST') {
      return { action: 'BLOCKED', reason: 'Đang tạm dừng đồng bộ' };
    }
    if (step.maneuver === 'OFF_ROUTE' || step.maneuver === 'ARRIVE' || step.maneuver === 'START' || step.source === 'FONT_TEST') {
      return { action: 'ALLOW', reason: `Sự kiện ưu tiên (${step.maneuver})` };
    }

    const sameTurn = state.throttle.lastManeuver === step.maneuver && state.throttle.lastStreet === step.streetName;
    const bucket = matchThreshold(step.distanceMeters);
    const elapsedSec = (Date.now() - state.throttle.lastPushedAtMs) / 1000;

    if (!sameTurn) return { action: 'ALLOW', reason: 'Bước rẽ / tên đường mới', bucket };
    if (step.distanceMeters !== null && state.throttle.lastPushedThreshold !== null) {
      if (bucket !== null && bucket >= state.throttle.lastPushedThreshold) {
        return { action: 'FILTERED', reason: `Chống spam: ${step.distanceMeters}m vẫn thuộc mốc ${state.throttle.lastPushedThreshold}m`, bucket };
      }
    }
    if (!bypassCooldown && elapsedSec < state.settings.minCooldownSeconds) {
      return { action: 'FILTERED', reason: `Chống spam (Cooldown): mới đẩy ${elapsedSec.toFixed(1)}s trước (< ${state.settings.minCooldownSeconds}s)`, bucket };
    }
    return { action: 'ALLOW', reason: `Chạm mốc cảnh báo mới (${bucket ?? step.distanceMeters}m)`, bucket };
  }

  function emitToBand6(step, formatted) {
    const id = state.stats.nextId++;
    const payload = {
      id,
      title: formatted.title,
      body: formatted.body,
      distLabel: formatted.distLabel,
      actionLabel: formatted.actionLabel,
      streetLabel: formatted.streetLabel,
      etaLabel: formatted.etaLabel,
      urgencyKey: formatted.urgencyKey,
      urgencyPill: formatted.urgencyPill,
      progressPct: formatted.progressPct,
      timestamp: shortTimeStr(),
      maneuver: step.maneuver,
      titleLength: formatted.titleLength,
      bodyLength: formatted.bodyLength
    };
    state.bandInbox.unshift(payload);
    if (state.bandInbox.length > 10) state.bandInbox = state.bandInbox.slice(0, 10);

    state.stats.pushed += 1;
    state.stats.vibrateCount += 1;
    state.activeStep = step;
    state.throttle.lastManeuver = step.maneuver;
    state.throttle.lastStreet = step.streetName;
    state.throttle.lastPushedThreshold = matchThreshold(step.distanceMeters);
    state.throttle.lastPushedAtMs = Date.now();

    const chassis = document.getElementById('bandChassis');
    const screen = document.getElementById('bandScreen');
    if (chassis) {
      chassis.classList.remove('vibrating');
      void chassis.offsetWidth;
      chassis.classList.add('vibrating');
    }
    if (screen) {
      screen.classList.remove('flash');
      void screen.offsetWidth;
      screen.classList.add('flash');
      setTimeout(() => screen.classList.remove('flash'), 600);
    }
    return payload;
  }

  function processRawNotification(raw, opts = {}) {
    state.lastRawNotification = raw;
    const parsed = opts.overrideSource
      ? Object.assign(parseGoogleMapsNotification(raw), { source: opts.overrideSource })
      : parseGoogleMapsNotification(raw);

    const decision = evaluateThrottle(parsed, Boolean(opts.bypassCooldown));
    const formatted = formatForBand6(parsed);
    let emitted = null;

    if (decision.action === 'ALLOW') {
      emitted = emitToBand6(parsed, formatted);
      if (state.watchMode !== 'inbox') state.watchMode = 'popup';
      if (!opts.silentToast) showToast(`Band 6: ${formatted.title}`);
    } else if (decision.action === 'FILTERED') {
      state.stats.filtered += 1;
      if (!opts.silentToast) showToast('Đã lọc chống spam — không rung Band 6');
    } else if (!opts.silentToast) {
      showToast(`Bị chặn: ${decision.reason}`);
    }

    state.logs.unshift({
      id: `log-${Date.now()}-${Math.floor(Math.random() * 1000)}`,
      timestamp: nowTimeStr(),
      status: decision.action === 'ALLOW' ? 'PUSHED' : decision.action,
      reason: decision.reason,
      source: parsed.source,
      bandTitle: formatted.title,
      bandBody: formatted.body
    });
    if (state.logs.length > 60) state.logs = state.logs.slice(0, 60);

    state.lastDevDecision = {
      rawInput: raw,
      parsed,
      decision: { result: decision.action, reason: decision.reason, matchedBucketMeters: decision.bucket ?? null },
      band6Payload: emitted || formatted,
      emitterStrategy: emitted ? `cancel(${Math.max(0, emitted.id - 1)}) -> delay(150ms) -> notify(${emitted.id}, ongoing=false)` : 'SKIPPED'
    };

    // Sync latest raw packet into Debug inputs for effortless tweaking
    const tEl = document.getElementById('rawTitleInput');
    const txtEl = document.getElementById('rawTextInput');
    const subEl = document.getElementById('rawSubTextInput');
    if (tEl && !opts.keepDebugInputs) tEl.value = raw.title || '';
    if (txtEl && !opts.keepDebugInputs) txtEl.value = raw.text || '';
    if (subEl && !opts.keepDebugInputs) subEl.value = raw.subText || '';

    saveState();
    renderAll();
    return state.lastDevDecision;
  }

  function buildRawFromProjection(route, proj, offRouteMeters) {
    const remainingPx = Math.max(0, route.totalPx - proj.alongPx);
    const remainingMeters = Math.round(remainingPx * METERS_PER_PX);
    const etaMin = computeEtaMinutes(remainingMeters);
    const etaText = `${etaMin} phút · ${(remainingMeters / 1000).toFixed(1)} km`;
    const progressPct = route.totalPx > 0 ? Math.round((proj.alongPx / route.totalPx) * 100) : 0;

    if (offRouteMeters > OFF_ROUTE_THRESHOLD_M) {
      return {
        raw: { title: 'Đang tìm đường mới', text: 'Bạn đã đi chệch lộ trình', subText: `Lệch ${offRouteMeters}m`, ongoing: true, largeIconType: 'OFF_ROUTE' },
        progressPct,
        remainingMeters,
        maneuver: 'OFF_ROUTE',
        distMeters: offRouteMeters,
        street: 'Đang tìm đường mới...'
      };
    }

    if (progressPct >= 97) {
      return {
        raw: { title: 'Đã đến điểm đến', text: getActiveDestination().name, subText: 'Hoàn tất chuyến đi', ongoing: true, largeIconType: 'ARRIVE' },
        progressPct: 100,
        remainingMeters: 0,
        maneuver: 'ARRIVE',
        distMeters: 0,
        street: getActiveDestination().name
      };
    }

    let segEndPx = 0;
    for (let i = 0; i <= proj.segIndex; i++) segEndPx += route.segLengths[i];
    const distToTurnM = Math.max(10, Math.round(Math.max(0, segEndPx - proj.alongPx) * METERS_PER_PX));
    const meta = route.turnMeta[proj.segIndex] || { maneuver: 'STRAIGHT', street: getActiveDestination().name };
    const actionPrefix =
      meta.maneuver === 'TURN_LEFT'
        ? 'Rẽ trái vào '
        : meta.maneuver === 'TURN_RIGHT'
        ? 'Rẽ phải vào '
        : meta.maneuver === 'ROUNDABOUT'
        ? 'Tại vòng xuyến, đi theo '
        : 'Đi thẳng ';

    return {
      raw: { title: `${distToTurnM} m`, text: `${actionPrefix}${meta.street}`, subText: etaText, ongoing: true, largeIconType: meta.maneuver },
      progressPct,
      remainingMeters,
      maneuver: meta.maneuver,
      distMeters: distToTurnM,
      street: meta.street
    };
  }

  function moveVehicleTo(px, py, opts = {}) {
    const dest = getActiveDestination();
    const routes = buildRoutes(dest);
    const activeRoute = routes[state.selectedRouteKey];

    const clampedX = Math.max(18, Math.min(622, px));
    const clampedY = Math.max(18, Math.min(362, py));
    const proj = projectOntoRoute(activeRoute, clampedX, clampedY);
    const offMeters = Math.round(proj.distPx * METERS_PER_PX);

    state.vehiclePos = { x: clampedX, y: clampedY };
    state.snapPoint = { x: proj.snapX, y: proj.snapY };
    state.offRouteMeters = offMeters;

    const built = buildRawFromProjection(activeRoute, proj, offMeters);
    state.progressPercent = built.progressPct;
    state.activeStep = {
      maneuver: built.maneuver,
      distanceMeters: built.distMeters,
      streetName: built.street,
      etaText: built.raw.subText,
      source: 'TEXT'
    };

    if (state.syncRunning && !state.syncPaused) {
      if (offMeters > OFF_ROUTE_THRESHOLD_M) {
        if (state.navStatus !== 'REROUTING') {
          state.navStatus = 'REROUTING';
          processRawNotification(built.raw, { bypassCooldown: true, silentToast: opts.silentToast });
          return;
        }
      } else if (state.navStatus === 'REROUTING') {
        state.navStatus = 'NAVIGATING';
      }

      if (built.maneuver === 'ARRIVE') {
        state.navStatus = 'ARRIVED';
        stopAutoDrive();
        processRawNotification(built.raw, { bypassCooldown: true, silentToast: opts.silentToast });
        return;
      }

      if (!opts.skipDispatch) {
        const bucket = matchThreshold(built.distMeters);
        const sameTurn = state.throttle.lastManeuver === built.maneuver && state.throttle.lastStreet === built.street;
        if (!sameTurn || (bucket !== null && (state.throttle.lastPushedThreshold === null || bucket < state.throttle.lastPushedThreshold))) {
          state.navStatus = 'NAVIGATING';
          processRawNotification(built.raw, { bypassCooldown: true, silentToast: opts.silentToast });
          return;
        }
      }
    }

    saveState();
    renderAll();
  }

  function showToast(msg) {
    const el = document.getElementById('toast');
    if (!el) return;
    el.textContent = msg;
    el.classList.remove('hidden');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add('hidden'), 2400);
  }

  // --- Rendering ---
  function renderTopBar() {
    document.querySelectorAll('.role-btn').forEach((btn) => btn.classList.toggle('active', btn.dataset.role === state.role));

    const btBtn = document.getElementById('toggleBt');
    btBtn.setAttribute('aria-pressed', String(state.env.bluetoothConnected));
    btBtn.querySelector('span').textContent = state.env.bluetoothConnected ? 'BT Band 6: OK' : 'BT Band 6: Mất';

    document.getElementById('toggleLiveUpdates').setAttribute('aria-pressed', String(state.env.liveUpdatesIssue));
    document.getElementById('toggleCnFirmware').setAttribute('aria-pressed', String(state.env.cnFirmware));
  }

  function renderHeaderAndAlerts() {
    const dState = computeDisplayState();
    const badge = document.getElementById('bridgeStatusBadge');
    badge.dataset.state = dState;
    document.getElementById('bridgeStatusText').textContent = STATUS_LABELS[dState] || dState;

    const roleLabel =
      state.role === 'NEW_USER' && hasRequiredPermissions()
        ? 'Người dùng mới (Đã đủ quyền)'
        : ROLE_LABELS[state.role];
    document.getElementById('activeRoleBadge').textContent = `Vai trò: ${roleLabel}`;

    const compName = state.settings.companionApp === 'HONOR_HEALTH' ? 'Honor Health' : 'Huawei Health';
    document.getElementById('companionAppTag').textContent = `Đồng bộ cục bộ · ${compName}`;
    document.getElementById('guideCompanionName').textContent = compName;

    const banner = document.getElementById('globalAlertBanner');
    const body = document.getElementById('globalAlertBody');
    const actionBtn = document.getElementById('globalAlertAction');
    banner.classList.add('hidden');
    banner.classList.remove('warning');
    actionBtn.classList.add('hidden');
    actionBtn.onclick = null;

    if (!hasRequiredPermissions()) {
      banner.classList.remove('hidden');
      body.textContent = `Chưa đủ quyền bắt buộc để bật đồng bộ: ${missingRequiredNames().join(', ')}.`;
      actionBtn.textContent = 'Cấp đủ quyền ngay';
      actionBtn.classList.remove('hidden');
      actionBtn.onclick = () => {
        state.permissions.notificationAccess = true;
        state.permissions.postNotifications = true;
        document.getElementById('navControlError').classList.add('hidden');
        saveState();
        renderAll();
        showToast('Đã cấp đủ 2 quyền bắt buộc — Sẵn sàng đồng bộ');
      };
    } else if (state.env.liveUpdatesIssue) {
      banner.classList.remove('hidden');
      banner.classList.add('warning');
      body.textContent = 'Cảnh báo Android 15/16 Live Updates: Google Maps đang ẩn text thông báo. Hãy tắt Live Updates trong Cài đặt → Ứng dụng → Maps → Thông báo.';
      actionBtn.textContent = 'Đã tắt (Khôi phục)';
      actionBtn.classList.remove('hidden');
      actionBtn.onclick = () => {
        state.env.liveUpdatesIssue = false;
        saveState();
        renderAll();
      };
    } else if (!state.env.bluetoothConnected) {
      banner.classList.remove('hidden');
      body.textContent = 'Mất kết nối Bluetooth tới HONOR Band 6. Tin chỉ đường mới tạm thời bị chặn không bắn sang vòng.';
      actionBtn.textContent = 'Kết nối lại BT';
      actionBtn.classList.remove('hidden');
      actionBtn.onclick = () => {
        state.env.bluetoothConnected = true;
        saveState();
        renderAll();
      };
    }
  }

  function renderTabs() {
    const isDev = state.role === 'DEVELOPER';
    document.getElementById('tabBtn-dev').classList.toggle('hidden', !isDev);
    if (!isDev && state.activeTab === 'dev') state.activeTab = 'map';

    document.querySelectorAll('.tab-btn').forEach((btn) => {
      const active = btn.dataset.tab === state.activeTab;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    document.querySelectorAll('.tab-panel').forEach((panel) => {
      panel.classList.toggle('active', panel.id === `panel-${state.activeTab}`);
    });
  }

  function renderMapTab() {
    const dest = getActiveDestination();
    const routes = buildRoutes(dest);
    const activeRoute = routes[state.selectedRouteKey];

    const destSelect = document.getElementById('destinationSelect');
    const options = state.places.map((p) => `<option value="${escapeHtml(p.id)}">${escapeHtml(p.name)} — ${escapeHtml(p.address)}</option>`);
    if (state.customDropPin) options.unshift(`<option value="custom-pin">${escapeHtml(state.customDropPin.name)} (Ghim bản đồ)</option>`);
    destSelect.innerHTML = options.join('');
    destSelect.value = state.customDropPin ? 'custom-pin' : state.selectedPlaceId;

    document.querySelectorAll('.veh-btn').forEach((btn) => btn.classList.toggle('active', btn.dataset.veh === state.vehicleMode));

    const pKm = (routes.PRIMARY.totalMeters / 1000).toFixed(1);
    const pMin = computeEtaMinutes(routes.PRIMARY.totalMeters);
    const aKm = (routes.ALT.totalMeters / 1000).toFixed(1);
    const aMin = computeEtaMinutes(routes.ALT.totalMeters);
    document.getElementById('routePrimaryMeta').textContent = `${pKm} km · ${pMin}p`;
    document.getElementById('routeAltMeta').textContent = `${aKm} km · ${aMin}p`;
    document.getElementById('btnRoutePrimary').classList.toggle('active', state.selectedRouteKey === 'PRIMARY');
    document.getElementById('btnRouteAlt').classList.toggle('active', state.selectedRouteKey === 'ALT');

    const btnStart = document.getElementById('btnStartSync');
    const btnPause = document.getElementById('btnPauseSync');
    const btnStop = document.getElementById('btnStopSync');
    const btnReroute = document.getElementById('btnRerouteNow');

    btnStart.classList.toggle('hidden', state.syncRunning);
    btnPause.classList.toggle('hidden', !state.syncRunning);
    btnPause.textContent = state.syncPaused ? 'Tiếp tục' : 'Tạm dừng';
    btnStop.classList.toggle('hidden', !state.syncRunning);
    btnReroute.classList.toggle('hidden', state.offRouteMeters <= OFF_ROUTE_THRESHOLD_M);

    const routesLayer = document.getElementById('mapRoutesLayer');
    const polylineStr = (r) => r.points.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
    const inactiveKey = state.selectedRouteKey === 'PRIMARY' ? 'ALT' : 'PRIMARY';
    const inactiveRoute = routes[inactiveKey];

    routesLayer.innerHTML = `
      <polyline class="route-hit-area" data-pick-route="${inactiveKey}" points="${polylineStr(inactiveRoute)}" fill="none" stroke="rgba(56,189,248,0.45)" stroke-width="5" stroke-dasharray="8 6" stroke-linejoin="round" stroke-linecap="round" />
      <polyline class="route-hit-area" data-pick-route="${inactiveKey}" points="${polylineStr(inactiveRoute)}" fill="none" stroke="transparent" stroke-width="18" />
      <polyline points="${polylineStr(activeRoute)}" fill="none" stroke="${state.selectedRouteKey === 'PRIMARY' ? '#16A34A' : '#0284C7'}" stroke-width="9" opacity="0.35" stroke-linejoin="round" stroke-linecap="round" />
      <polyline points="${polylineStr(activeRoute)}" fill="none" stroke="${state.selectedRouteKey === 'PRIMARY' ? '#22C55E' : '#38BDF8'}" stroke-width="5" stroke-linejoin="round" stroke-linecap="round" />
    `;
    routesLayer.querySelectorAll('[data-pick-route]').forEach((el) => {
      el.addEventListener('click', (e) => {
        e.stopPropagation();
        selectRoute(el.dataset.pickRoute);
      });
    });

    const rerouteLine = document.getElementById('mapRerouteLine');
    if (state.offRouteMeters > OFF_ROUTE_THRESHOLD_M) {
      rerouteLine.classList.remove('hidden');
      rerouteLine.setAttribute('x1', state.vehiclePos.x);
      rerouteLine.setAttribute('y1', state.vehiclePos.y);
      rerouteLine.setAttribute('x2', state.snapPoint.x);
      rerouteLine.setAttribute('y2', state.snapPoint.y);
    } else {
      rerouteLine.classList.add('hidden');
    }

    const pinsLayer = document.getElementById('mapPinsLayer');
    const pinItems = [...state.places];
    if (state.customDropPin) pinItems.push({ id: 'custom-pin', name: state.customDropPin.name, x: state.customDropPin.x, y: state.customDropPin.y });
    pinsLayer.innerHTML = pinItems
      .map((p) => {
        const isSel = (state.customDropPin && p.id === 'custom-pin') || (!state.customDropPin && p.id === state.selectedPlaceId);
        return `
          <g class="map-pin" data-pin-id="${escapeHtml(p.id)}" transform="translate(${p.x}, ${p.y})">
            <circle class="pin-head" r="${isSel ? 10 : 7}" fill="${isSel ? '#EF4444' : '#475569'}" stroke="${isSel ? '#FEE2E2' : '#94A3B8'}" stroke-width="2" />
            <circle r="${isSel ? 3.5 : 2}" fill="#F8FAFC" />
            <text x="0" y="${isSel ? -15 : -11}" text-anchor="middle" fill="${isSel ? '#F8FAFC' : '#CBD5E1'}" font-size="${isSel ? 11 : 9.5}" font-weight="${isSel ? 700 : 500}" font-family="Fira Sans, sans-serif">${escapeHtml(p.name)}</text>
          </g>
        `;
      })
      .join('');
    pinsLayer.querySelectorAll('.map-pin').forEach((g) => {
      g.addEventListener('click', (e) => {
        e.stopPropagation();
        if (g.dataset.pinId !== 'custom-pin') selectDestination(g.dataset.pinId);
      });
    });

    const marker = document.getElementById('vehicleMarker');
    marker.setAttribute('transform', `translate(${state.vehiclePos.x.toFixed(1)}, ${state.vehiclePos.y.toFixed(1)})`);
    marker.classList.toggle('offroute', state.offRouteMeters > OFF_ROUTE_THRESHOLD_M);
    marker.setAttribute('aria-valuenow', String(state.progressPercent));

    const ll = pxToLatLng(state.vehiclePos.x, state.vehiclePos.y);
    document.getElementById('mapCoordsBadge').textContent = `${ll.lat}, ${ll.lng}`;
    document.getElementById('routeProgressSlider').value = String(state.progressPercent);
    document.getElementById('scrubPercentText').textContent = `${state.progressPercent}%`;

    const proj = projectOntoRoute(activeRoute, state.vehiclePos.x, state.vehiclePos.y);
    const built = buildRawFromProjection(activeRoute, proj, state.offRouteMeters);
    const hud = document.getElementById('mapLiveHud');
    hud.classList.toggle('rerouting', built.maneuver === 'OFF_ROUTE');
    document.getElementById('hudManeuverIcon').innerHTML = MANEUVER_SVGS[built.maneuver] || MANEUVER_SVGS.START;
    document.getElementById('hudTitle').textContent = `${maneuverViLabel(built.maneuver)} — ${built.street}`;
    const etaShortHud = built.raw.subText.replace(/\s*phút\s*/i, 'p').replace(/\s*·\s*/g, ' ').replace(/\s*km/i, 'km');
    document.getElementById('hudSub').textContent =
      built.maneuver === 'OFF_ROUTE' ? `Lệch ${state.offRouteMeters}m (> ${OFF_ROUTE_THRESHOLD_M}m)` : `Maps: ${built.distMeters}m · ${etaShortHud}`;
    document.getElementById('hudDist').textContent = built.maneuver === 'ARRIVE' ? 'ĐÍCH' : `${built.distMeters}m`;

    // KPIs
    document.getElementById('kpiPushed').textContent = String(state.stats.pushed);
    document.getElementById('kpiFiltered').textContent = String(state.stats.filtered);
    document.getElementById('kpiBuffer').textContent = `${state.bandInbox.length}/10`;
    const offEl = document.getElementById('kpiOffRoute');
    offEl.textContent = `${state.offRouteMeters}m`;
    offEl.className = `kpi-value mono ${state.offRouteMeters > OFF_ROUTE_THRESHOLD_M ? 'text-danger' : 'text-green'}`;

    // Active step card in Tab 2
    const step = state.activeStep;
    document.getElementById('logsManeuverIcon').innerHTML = step ? MANEUVER_SVGS[step.maneuver] || MANEUVER_SVGS.UNKNOWN : MANEUVER_SVGS.START;
    document.getElementById('logsStepTitle').textContent = step ? `${maneuverViLabel(step.maneuver, step.roundaboutExit)} — ${step.streetName}` : 'Chưa có thông báo dẫn đường';
    document.getElementById('logsStepSub').textContent = step ? `ETA: ${step.etaText}` : 'ETA: —';
    document.getElementById('logsStepDist').textContent = step && step.distanceMeters !== null ? (step.maneuver === 'ARRIVE' ? 'ĐÍCH' : `${step.distanceMeters}m`) : '—';
    document.getElementById('logsSourcePill').textContent = step ? step.source : 'IDLE';

    // Permissions Checklist
    const permDefs = [
      { key: 'notificationAccess', name: 'Notification Access', req: true, desc: 'Đọc thông báo từ Google Maps' },
      { key: 'postNotifications', name: 'POST_NOTIFICATIONS', req: true, desc: 'Bắn tin sang Huawei/Honor Health' },
      { key: 'bluetoothConnect', name: 'BLUETOOTH_CONNECT', req: false, desc: 'Kiểm tra kết nối Band 6' },
      { key: 'ignoreBatteryOpt', name: 'Bỏ tối ưu pin', req: false, desc: 'Chống OS tắt dịch vụ nền' }
    ];
    const granted = permDefs.filter((p) => state.permissions[p.key]).length;
    document.getElementById('permSummaryText').textContent = `${granted}/4 đã cấp`;

    const permContainer = document.getElementById('permChecklist');
    permContainer.innerHTML = permDefs
      .map((p) => {
        const checked = Boolean(state.permissions[p.key]);
        return `
          <div class="perm-item ${p.req && !checked ? 'missing-req' : ''}">
            <div class="perm-meta">
              <div class="perm-name">
                <span>${p.name}</span>
                <span class="${p.req ? 'tag-req' : 'tag-opt'}">${p.req ? 'Bắt buộc' : 'Khuyến nghị'}</span>
              </div>
              <div class="perm-desc">${p.desc}</div>
            </div>
            <label class="switch">
              <input type="checkbox" data-perm="${p.key}" aria-label="${p.name}" ${checked ? 'checked' : ''} />
              <span class="slider"></span>
            </label>
          </div>
        `;
      })
      .join('');
    permContainer.querySelectorAll('input[data-perm]').forEach((input) => {
      input.addEventListener('change', () => {
        state.permissions[input.dataset.perm] = input.checked;
        if (!hasRequiredPermissions() && state.syncRunning) {
          stopAutoDrive();
          state.syncRunning = false;
          state.syncPaused = false;
          state.navStatus = 'READY';
          showToast('Đã thu hồi quyền bắt buộc — tự dừng đồng bộ');
        }
        document.getElementById('navControlError').classList.add('hidden');
        saveState();
        renderAll();
      });
    });
  }

  function renderPlacesAndLogs() {
    const list = document.getElementById('placeList');
    list.innerHTML = state.places
      .map(
        (p) => `
        <div class="preset-item">
          <div class="preset-info">
            <div class="preset-name">${escapeHtml(p.name)}</div>
            <div class="preset-sub">${escapeHtml(p.address)} · (${p.x}, ${p.y})</div>
          </div>
          <div class="preset-actions">
            <button type="button" class="btn btn-sm btn-primary" data-go-place="${escapeHtml(p.id)}">Chạy trên Map</button>
            <button type="button" class="btn btn-sm btn-secondary" data-edit-place="${escapeHtml(p.id)}">Sửa</button>
            ${p.isDefault ? '' : `<button type="button" class="btn btn-sm btn-danger-outline" data-del-place="${escapeHtml(p.id)}">Xóa</button>`}
          </div>
        </div>
      `
      )
      .join('');

    list.querySelectorAll('[data-go-place]').forEach((btn) => {
      btn.addEventListener('click', () => {
        selectDestination(btn.dataset.goPlace);
        state.activeTab = 'map';
        saveState();
        renderAll();
        showToast('Đã chọn điểm mẫu trên bản đồ mô phỏng');
      });
    });
    list.querySelectorAll('[data-edit-place]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const p = state.places.find((x) => x.id === btn.dataset.editPlace);
        if (p) openPlaceForm(p);
      });
    });
    list.querySelectorAll('[data-del-place]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const id = btn.dataset.delPlace;
        state.places = state.places.filter((x) => x.id !== id);
        if (state.selectedPlaceId === id) state.selectedPlaceId = state.places[0]?.id || '';
        saveState();
        renderAll();
        showToast('Đã xóa điểm mẫu');
      });
    });

    document.querySelectorAll('.filter-btn').forEach((btn) => btn.classList.toggle('active', btn.dataset.filter === state.logFilter));
    const q = state.logSearch.trim().toLowerCase();
    const filtered = state.logs.filter((entry) => {
      if (state.logFilter !== 'ALL' && entry.status !== state.logFilter) return false;
      if (!q) return true;
      return `${entry.bandTitle} ${entry.bandBody} ${entry.reason}`.toLowerCase().includes(q);
    });
    document.getElementById('logsCountLabel').textContent = `${filtered.length}/${state.logs.length} bản ghi`;

    const logList = document.getElementById('logList');
    logList.innerHTML =
      filtered.length === 0
        ? `<div class="empty-state">${state.logs.length === 0 ? 'Chưa có nhật ký nào. Bật đồng bộ và rê xe trên bản đồ mô phỏng để ghi nhận.' : 'Không có bản ghi nào khớp với bộ lọc hiện tại.'}</div>`
        : filtered
            .map(
              (entry) => `
              <div class="log-row">
                <div class="log-row-top">
                  <span class="log-status ${entry.status}">${entry.status}</span>
                  <span class="mono muted-note">${escapeHtml(entry.timestamp)} · ${escapeHtml(entry.source)}</span>
                </div>
                <div class="log-main">${escapeHtml(entry.bandTitle)} — ${escapeHtml(entry.bandBody)}</div>
                <div class="log-meta">${escapeHtml(entry.reason)}</div>
              </div>
            `
            )
            .join('');
  }

  function renderSettings() {
    const sorted = [...state.settings.thresholds].sort((a, b) => b.value - a.value);
    const wrap = document.getElementById('thresholdChips');
    wrap.innerHTML = sorted
      .map(
        (t) => `
        <span class="t-chip ${t.enabled ? 'enabled' : ''}">
          <button type="button" data-toggle-th="${t.value}">${t.value}m</button>
          <button type="button" data-del-th="${t.value}" aria-label="Xóa mốc ${t.value}m">×</button>
        </span>
      `
      )
      .join('');
    wrap.querySelectorAll('[data-toggle-th]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const item = state.settings.thresholds.find((x) => x.value === parseInt(btn.dataset.toggleTh, 10));
        if (item) item.enabled = !item.enabled;
        saveState();
        renderSettings();
      });
    });
    wrap.querySelectorAll('[data-del-th]').forEach((btn) => {
      btn.addEventListener('click', () => {
        if (state.settings.thresholds.length <= 1) {
          document.getElementById('thresholdError').textContent = 'Cần giữ lại ít nhất 1 mốc khoảng cách.';
          return;
        }
        state.settings.thresholds = state.settings.thresholds.filter((x) => x.value !== parseInt(btn.dataset.delTh, 10));
        document.getElementById('thresholdError').textContent = '';
        saveState();
        renderSettings();
      });
    });

    document.querySelectorAll('#arrowStyleGroup .radio-card').forEach((card) => {
      card.setAttribute('aria-checked', String(card.dataset.arrow === state.settings.arrowStyle));
    });
    document.getElementById('stripDiacriticsToggle').checked = state.settings.stripDiacritics;
    document.getElementById('autoDismissToggle').checked = state.settings.autoDismissPhoneNotification;
    document.getElementById('cooldownInput').value = String(state.settings.minCooldownSeconds);
    document.getElementById('companionSelect').value = state.settings.companionApp;

    const preview = formatForBand6({ maneuver: 'TURN_RIGHT', distanceMeters: 150, streetName: 'Đ. Nguyễn Trãi, Q.1', etaText: '8p' });
    document.getElementById('settingsPreviewTitle').textContent = simulateCnFirmwareFont(preview.title);
    document.getElementById('settingsPreviewBody').textContent = simulateCnFirmwareFont(preview.body);
  }

  function renderDevTab() {
    const pill = document.getElementById('devDecisionPill');
    const viewer = document.getElementById('devJsonOutput');
    if (!state.lastDevDecision) {
      pill.textContent = 'CHƯA CHẠY';
      pill.className = 'decision-pill';
      viewer.textContent = JSON.stringify(
        { status: "Chưa có dữ liệu phân tích. Hãy bật đồng bộ, rê xe trên bản đồ hoặc bấm 'Phân tích & Bắn thử'." },
        null,
        2
      );
      return;
    }
    const res = state.lastDevDecision.decision.result;
    pill.textContent = res;
    pill.className = `decision-pill ${res}`;
    viewer.textContent = JSON.stringify(state.lastDevDecision, null, 2);
  }

  function renderBand6() {
    document.getElementById('wfTime').textContent = shortTimeStr();
    document.getElementById('wfBtIcon').textContent = state.env.bluetoothConnected ? 'BT OK' : 'NO BT';
    document.querySelectorAll('.wm-btn').forEach((btn) => btn.classList.toggle('active', btn.dataset.wmode === state.watchMode));

    document.getElementById('watchViewFace').classList.toggle('hidden', state.watchMode !== 'face');
    document.getElementById('watchViewPopup').classList.toggle('hidden', state.watchMode !== 'popup');
    document.getElementById('watchViewInbox').classList.toggle('hidden', state.watchMode !== 'inbox');

    const style = state.settings.arrowStyle;
    const latest = state.bandInbox[0] || null;
    const cleanView = document.getElementById('watchCleanView');
    const miniView = document.getElementById('watchMinimapView');
    const rawView = document.getElementById('watchRawView');

    cleanView.classList.toggle('hidden', style !== 'BAND6_CLEAN');
    miniView.classList.toggle('hidden', style !== 'CONCEPT_MINIMAP');
    rawView.classList.toggle('hidden', style !== 'BAND6_TEXT_RAW');

    document.querySelectorAll('.ws-btn').forEach((btn) => btn.classList.toggle('active', btn.dataset.wstyle === style));

    document.getElementById('popupTime').textContent = latest ? latest.timestamp : shortTimeStr();
    document.getElementById('popupFooterLeft').textContent =
      style === 'CONCEPT_MINIMAP' ? 'Concept · Wear OS' : style === 'BAND6_TEXT_RAW' ? 'Health Text' : 'Band 6 · AMOLED';

    if (!latest) {
      cleanView.dataset.urgency = 'normal';
      document.getElementById('wcIconRing').innerHTML = MANEUVER_SVGS.START;
      document.getElementById('wcPrimaryText').textContent = 'Sẵn sàng';
      document.getElementById('wcUrgencyPill').classList.add('hidden');
      document.getElementById('wcActionText').textContent = 'Chờ tín hiệu';
      document.getElementById('wcStreetText').textContent = 'Bật đồng bộ & rê xe trên bản đồ';
      document.getElementById('wcProgressFill').style.width = '0%';
      document.getElementById('wcEtaText').textContent = '—';

      document.getElementById('popupTitle').textContent = 'Sẵn sàng';
      document.getElementById('popupBody').textContent = 'Bật đồng bộ & rê xe trên bản đồ để nhận tin.';
      document.getElementById('popupCharCount').textContent = '0 kt';
      document.getElementById('teleCharLen').textContent = '0 / 0 kt';
    } else {
      const mKey = latest.maneuver || 'START';
      const uKey = latest.urgencyKey || 'normal';
      cleanView.dataset.urgency = uKey;
      document.getElementById('wcIconRing').innerHTML = MANEUVER_SVGS[mKey] || MANEUVER_SVGS.START;
      document.getElementById('wcPrimaryText').textContent = simulateCnFirmwareFont(latest.distLabel || latest.title);
      const pillEl = document.getElementById('wcUrgencyPill');
      if (latest.urgencyPill) {
        pillEl.textContent = simulateCnFirmwareFont(latest.urgencyPill);
        pillEl.classList.remove('hidden');
      } else {
        pillEl.classList.add('hidden');
      }
      document.getElementById('wcActionText').textContent = simulateCnFirmwareFont(latest.actionLabel || latest.title);
      document.getElementById('wcStreetText').textContent = simulateCnFirmwareFont(latest.streetLabel || latest.body);
      document.getElementById('wcProgressFill').style.width = `${latest.progressPct || 40}%`;
      document.getElementById('wcEtaText').textContent = simulateCnFirmwareFont(latest.etaLabel || '');

      document.getElementById('popupTitle').textContent = simulateCnFirmwareFont(latest.title);
      document.getElementById('popupBody').textContent = simulateCnFirmwareFont(latest.body);
      document.getElementById('popupCharCount').textContent = `${latest.titleLength + latest.bodyLength} kt`;
      document.getElementById('teleCharLen').textContent = `${latest.titleLength} / ${latest.bodyLength} kt`;
    }

    // Always keep Live Concept Mini-Map synced with actual map position
    const dest = getActiveDestination();
    const routes = buildRoutes(dest);
    const activeRoute = routes[state.selectedRouteKey];
    document.getElementById('miniMapRoute').setAttribute('points', activeRoute.points.map((p) => `${p.x},${p.y}`).join(' '));
    document.getElementById('miniMapDest').setAttribute('cx', dest.x);
    document.getElementById('miniMapDest').setAttribute('cy', dest.y);
    document.getElementById('miniMapVehicle').setAttribute('transform', `translate(${state.vehiclePos.x.toFixed(1)}, ${state.vehiclePos.y.toFixed(1)})`);

    const miniReroute = document.getElementById('miniMapReroute');
    if (state.offRouteMeters > OFF_ROUTE_THRESHOLD_M) {
      miniReroute.classList.remove('hidden');
      miniReroute.setAttribute('x1', state.vehiclePos.x);
      miniReroute.setAttribute('y1', state.vehiclePos.y);
      miniReroute.setAttribute('x2', state.snapPoint.x);
      miniReroute.setAttribute('y2', state.snapPoint.y);
    } else {
      miniReroute.classList.add('hidden');
    }
    const worldTx = 90 - state.vehiclePos.x;
    const worldTy = 100 - state.vehiclePos.y;
    document.getElementById('miniMapWorld').setAttribute('transform', `translate(${worldTx.toFixed(1)}, ${worldTy.toFixed(1)})`);

    const miniTop = document.querySelector('.wm-hud-top');
    const isOff = state.offRouteMeters > OFF_ROUTE_THRESHOLD_M;
    miniTop.classList.toggle('danger', isOff);
    const stepForMini = state.activeStep;
    document.getElementById('wmMiniIcon').innerHTML = stepForMini ? MANEUVER_SVGS[stepForMini.maneuver] || MANEUVER_SVGS.START : MANEUVER_SVGS.START;
    document.getElementById('wmMiniDist').textContent = stepForMini
      ? stepForMini.maneuver === 'ARRIVE'
        ? 'ĐÃ ĐẾN'
        : isOff
        ? `${state.offRouteMeters}m`
        : `${stepForMini.distanceMeters}m`
      : 'Sẵn sàng';
    document.getElementById('wmMiniAction').textContent = stepForMini ? maneuverViLabel(stepForMini.maneuver) : 'Chờ dẫn đường';
    document.getElementById('wmMiniStreet').textContent = stepForMini ? shortenStreetName(stepForMini.streetName) : dest.name;

    document.getElementById('inboxCountBadge').textContent = `${state.bandInbox.length}/10`;
    const inboxList = document.getElementById('inboxList');
    inboxList.innerHTML =
      state.bandInbox.length === 0
        ? '<div class="inbox-empty">Hộp thư trống</div>'
        : state.bandInbox
            .map(
              (item) => `
              <div class="inbox-item">
                <div class="inbox-item-title">${escapeHtml(simulateCnFirmwareFont(item.title))}</div>
                <div class="inbox-item-body">${escapeHtml(simulateCnFirmwareFont(item.body))}</div>
                <div class="inbox-item-time">${escapeHtml(item.timestamp)} · ID #${item.id}</div>
              </div>
            `
            )
            .join('');

    document.getElementById('teleVibrateCount').textContent = String(state.stats.vibrateCount);
    document.getElementById('teleBufferCount').textContent = `${state.bandInbox.length} / 10`;
    document.getElementById('teleScreenState').textContent = state.env.bluetoothConnected ? 'Sáng (Active)' : 'Ngoại tuyến';
  }

  function renderAll() {
    renderTopBar();
    renderHeaderAndAlerts();
    renderTabs();
    renderMapTab();
    renderPlacesAndLogs();
    renderSettings();
    renderDevTab();
    renderBand6();
  }

  // --- Actions ---
  function selectDestination(placeId) {
    state.customDropPin = null;
    state.selectedPlaceId = placeId;
    state.vehiclePos = { x: START_PT.x, y: START_PT.y };
    state.snapPoint = { x: START_PT.x, y: START_PT.y };
    state.progressPercent = 0;
    state.offRouteMeters = 0;
    if (state.navStatus === 'ARRIVED' || state.navStatus === 'REROUTING') state.navStatus = 'LISTENING';
    state.throttle = { lastManeuver: null, lastStreet: null, lastPushedThreshold: null, lastPushedAtMs: 0 };
    saveState();
    renderAll();
  }

  function selectRoute(routeKey) {
    state.selectedRouteKey = routeKey;
    const routes = buildRoutes(getActiveDestination());
    const pt = pointAtDistance(routes[routeKey], (state.progressPercent / 100) * routes[routeKey].totalPx);
    state.vehiclePos = { x: pt.x, y: pt.y };
    state.snapPoint = { x: pt.x, y: pt.y };
    state.offRouteMeters = 0;
    saveState();
    renderAll();
    showToast(`Đã chọn ${routeKey === 'PRIMARY' ? 'Tuyến chính' : 'Tuyến thay thế'}`);
  }

  function stopAutoDrive() {
    if (autoDriveTimer) {
      clearInterval(autoDriveTimer);
      autoDriveTimer = null;
    }
    const btn = document.getElementById('btnAutoDrive');
    btn.classList.remove('running');
    document.getElementById('autoDriveLabel').textContent = 'Auto-Drive';
  }

  function toggleAutoDrive() {
    if (autoDriveTimer) {
      stopAutoDrive();
      return;
    }
    if (!hasRequiredPermissions() || !state.syncRunning) {
      const err = document.getElementById('navControlError');
      err.textContent = !hasRequiredPermissions()
        ? `Thiếu quyền bắt buộc: ${missingRequiredNames().join(', ')}.`
        : 'Hãy bấm "Bật đồng bộ" trước khi chạy Auto-Drive.';
      err.classList.remove('hidden');
      return;
    }
    document.getElementById('navControlError').classList.add('hidden');
    state.syncPaused = false;

    const btn = document.getElementById('btnAutoDrive');
    btn.classList.add('running');
    document.getElementById('autoDriveLabel').textContent = 'Dừng Auto';

    autoDriveTimer = setInterval(() => {
      if (state.syncPaused) return;
      const nextPct = Math.min(100, state.progressPercent + 6);
      const routes = buildRoutes(getActiveDestination());
      const activeRoute = routes[state.selectedRouteKey];
      const pt = pointAtDistance(activeRoute, (nextPct / 100) * activeRoute.totalPx);
      moveVehicleTo(pt.x, pt.y, { silentToast: true });
      if (nextPct >= 100) stopAutoDrive();
    }, 650);
  }

  function openPlaceForm(place = null) {
    document.getElementById('placeForm').classList.remove('hidden');
    document.getElementById('placeNameError').textContent = '';
    document.getElementById('placeAddressError').textContent = '';
    if (place) {
      document.getElementById('placeFormTitle').textContent = 'Sửa điểm mẫu';
      document.getElementById('placeIdInput').value = place.id;
      document.getElementById('placeNameInput').value = place.name;
      document.getElementById('placeAddressInput').value = place.address;
      document.getElementById('placeZoneInput').value = `${place.x},${place.y}`;
    } else {
      document.getElementById('placeFormTitle').textContent = 'Thêm điểm mẫu mới';
      document.getElementById('placeIdInput').value = '';
      document.getElementById('placeNameInput').value = '';
      document.getElementById('placeAddressInput').value = '';
    }
    document.getElementById('placeNameInput').focus();
  }
  function closePlaceForm() {
    document.getElementById('placeForm').classList.add('hidden');
  }

  function bindEvents() {
    document.querySelectorAll('.role-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        const role = btn.dataset.role;
        state.role = role;
        document.getElementById('navControlError').classList.add('hidden');
        if (role === 'NEW_USER') {
          stopAutoDrive();
          state.permissions.notificationAccess = false;
          state.permissions.postNotifications = false;
          state.syncRunning = false;
          state.syncPaused = false;
          if (state.activeTab === 'dev') state.activeTab = 'map';
        } else {
          state.permissions.notificationAccess = true;
          state.permissions.postNotifications = true;
          if (role === 'DRIVER' && state.activeTab === 'dev') state.activeTab = 'map';
        }
        saveState();
        renderAll();
        showToast(`Vai trò: ${ROLE_LABELS[role]}`);
      });
    });

    document.getElementById('toggleBt').addEventListener('click', () => {
      state.env.bluetoothConnected = !state.env.bluetoothConnected;
      saveState();
      renderAll();
    });
    document.getElementById('toggleLiveUpdates').addEventListener('click', () => {
      state.env.liveUpdatesIssue = !state.env.liveUpdatesIssue;
      saveState();
      renderAll();
    });
    document.getElementById('toggleCnFirmware').addEventListener('click', () => {
      state.env.cnFirmware = !state.env.cnFirmware;
      saveState();
      renderAll();
    });
    document.getElementById('btnResetDemo').addEventListener('click', () => {
      stopAutoDrive();
      localStorage.removeItem(STORAGE_KEY);
      state = defaultState();
      document.getElementById('navControlError').classList.add('hidden');
      document.getElementById('fontTestError').classList.add('hidden');
      document.getElementById('debugFormError').classList.add('hidden');
      document.getElementById('thresholdError').textContent = '';
      document.getElementById('cooldownError').textContent = '';
      closePlaceForm();
      renderAll();
      showToast('Đã khôi phục toàn bộ dữ liệu mẫu');
    });

    document.querySelectorAll('.tab-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        if (btn.dataset.tab === 'dev' && state.role !== 'DEVELOPER') return;
        state.activeTab = btn.dataset.tab;
        saveState();
        renderTabs();
      });
    });

    document.getElementById('destinationSelect').addEventListener('change', (e) => {
      if (e.target.value !== 'custom-pin') selectDestination(e.target.value);
    });
    document.querySelectorAll('.veh-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.vehicleMode = btn.dataset.veh;
        saveState();
        renderMapTab();
      });
    });
    document.getElementById('btnRoutePrimary').addEventListener('click', () => selectRoute('PRIMARY'));
    document.getElementById('btnRouteAlt').addEventListener('click', () => selectRoute('ALT'));

    document.getElementById('btnStartSync').addEventListener('click', () => {
      const err = document.getElementById('navControlError');
      if (!hasRequiredPermissions()) {
        err.textContent = `Không thể bật đồng bộ: thiếu ${missingRequiredNames().join(' và ')}.`;
        err.classList.remove('hidden');
        return;
      }
      err.classList.add('hidden');
      state.syncRunning = true;
      state.syncPaused = false;
      state.navStatus = 'LISTENING';
      saveState();
      renderAll();
      showToast('Đã bật đồng bộ — đang lắng nghe Google Maps');
    });

    document.getElementById('btnPauseSync').addEventListener('click', () => {
      state.syncPaused = !state.syncPaused;
      saveState();
      renderAll();
      showToast(state.syncPaused ? 'Đã tạm dừng đồng bộ' : 'Đã tiếp tục đồng bộ');
    });

    document.getElementById('btnStopSync').addEventListener('click', () => {
      stopAutoDrive();
      state.syncRunning = false;
      state.syncPaused = false;
      state.navStatus = 'READY';
      state.offRouteMeters = 0;
      saveState();
      renderAll();
      showToast('Đã dừng đồng bộ');
    });

    document.getElementById('btnRerouteNow').addEventListener('click', () => {
      state.vehiclePos = { x: state.snapPoint.x, y: state.snapPoint.y };
      state.offRouteMeters = 0;
      state.navStatus = 'NAVIGATING';
      const routes = buildRoutes(getActiveDestination());
      const activeRoute = routes[state.selectedRouteKey];
      const proj = projectOntoRoute(activeRoute, state.snapPoint.x, state.snapPoint.y);
      const built = buildRawFromProjection(activeRoute, proj, 0);
      processRawNotification(built.raw, { bypassCooldown: true });
    });

    // Interactive SVG Map Dragging
    const svg = document.getElementById('cityMapSvg');
    const marker = document.getElementById('vehicleMarker');
    const clientToSvg = (clientX, clientY) => {
      const rect = svg.getBoundingClientRect();
      return {
        x: ((clientX - rect.left) / rect.width) * 640,
        y: ((clientY - rect.top) / rect.height) * 380
      };
    };
    marker.addEventListener('pointerdown', (e) => {
      e.stopPropagation();
      isDraggingVehicle = true;
      marker.classList.add('dragging');
      marker.setPointerCapture(e.pointerId);
      stopAutoDrive();
    });
    marker.addEventListener('pointermove', (e) => {
      if (!isDraggingVehicle) return;
      const pt = clientToSvg(e.clientX, e.clientY);
      moveVehicleTo(pt.x, pt.y, { silentToast: true });
    });
    const endDrag = () => {
      if (!isDraggingVehicle) return;
      isDraggingVehicle = false;
      marker.classList.remove('dragging');
    };
    marker.addEventListener('pointerup', endDrag);
    marker.addEventListener('pointercancel', endDrag);

    svg.addEventListener('click', (e) => {
      if (isDraggingVehicle) return;
      const pt = clientToSvg(e.clientX, e.clientY);
      if (Math.hypot(pt.x - START_PT.x, pt.y - START_PT.y) < 28) return;
      state.customDropPin = { x: Math.round(pt.x), y: Math.round(pt.y), name: 'Ghim bản đồ' };
      state.offRouteMeters = 0;
      state.vehiclePos = { x: START_PT.x, y: START_PT.y };
      state.snapPoint = { x: START_PT.x, y: START_PT.y };
      state.progressPercent = 0;
      saveState();
      renderAll();
      showToast('Đã thả ghim điểm đến mới trên bản đồ');
    });

    document.getElementById('routeProgressSlider').addEventListener('input', (e) => {
      stopAutoDrive();
      const pct = parseInt(e.target.value, 10);
      const routes = buildRoutes(getActiveDestination());
      const activeRoute = routes[state.selectedRouteKey];
      const pt = pointAtDistance(activeRoute, (pct / 100) * activeRoute.totalPx);
      moveVehicleTo(pt.x, pt.y, { silentToast: true });
    });

    document.getElementById('btnAutoDrive').addEventListener('click', toggleAutoDrive);

    document.getElementById('btnSimOffRoute').addEventListener('click', () => {
      stopAutoDrive();
      if (!hasRequiredPermissions() || !state.syncRunning) {
        document.getElementById('navControlError').textContent = !hasRequiredPermissions()
          ? `Thiếu quyền bắt buộc: ${missingRequiredNames().join(', ')}.`
          : 'Hãy bấm "Bật đồng bộ" trước khi mô phỏng lệch đường.';
        document.getElementById('navControlError').classList.remove('hidden');
        return;
      }
      const routes = buildRoutes(getActiveDestination());
      const activeRoute = routes[state.selectedRouteKey];
      const candidates = [
        { x: state.snapPoint.x + 42, y: state.snapPoint.y - 42 },
        { x: state.snapPoint.x - 42, y: state.snapPoint.y - 42 },
        { x: state.snapPoint.x + 42, y: state.snapPoint.y + 42 },
        { x: state.snapPoint.x - 42, y: state.snapPoint.y + 42 }
      ].map((pt) => {
        const cx = Math.max(24, Math.min(616, pt.x));
        const cy = Math.max(24, Math.min(356, pt.y));
        const distPx = projectOntoRoute(activeRoute, cx, cy).distPx;
        return { x: cx, y: cy, distPx };
      });
      candidates.sort((a, b) => b.distPx - a.distPx);
      moveVehicleTo(candidates[0].x, candidates[0].y);
    });

    document.getElementById('btnSimSpamNoise').addEventListener('click', () => {
      processRawNotification({ title: '200 m', text: 'Rẽ phải vào Đ. Nguyễn Trãi', subText: '8 phút · 2,4 km', ongoing: true, largeIconType: 'TURN_RIGHT' }, { bypassCooldown: true });
      setTimeout(() => {
        processRawNotification({ title: '185 m', text: 'Rẽ phải vào Đ. Nguyễn Trãi', subText: '8 phút · 2,3 km', ongoing: true, largeIconType: 'TURN_RIGHT' });
      }, 220);
    });

    // Place CRUD
    document.getElementById('btnNewPlace').addEventListener('click', () => openPlaceForm(null));
    document.getElementById('btnCancelPlace').addEventListener('click', closePlaceForm);
    document.getElementById('btnCancelPlace2').addEventListener('click', closePlaceForm);
    document.getElementById('placeForm').addEventListener('submit', (e) => {
      e.preventDefault();
      const id = document.getElementById('placeIdInput').value;
      const name = document.getElementById('placeNameInput').value.trim();
      const address = document.getElementById('placeAddressInput').value.trim();
      const [x, y] = document.getElementById('placeZoneInput').value.split(',').map((v) => parseInt(v, 10));

      document.getElementById('placeNameError').textContent = name ? '' : 'Vui lòng nhập tên điểm đến.';
      document.getElementById('placeAddressError').textContent = address ? '' : 'Vui lòng nhập địa chỉ.';
      if (!name || !address) return;

      if (id) {
        const idx = state.places.findIndex((p) => p.id === id);
        if (idx !== -1) state.places[idx] = Object.assign({}, state.places[idx], { name, address, x, y });
        showToast('Đã cập nhật điểm mẫu');
      } else {
        state.places.unshift({ id: `place-${Date.now()}`, name, address, x, y, isDefault: false });
        showToast('Đã thêm điểm mẫu mới');
      }
      closePlaceForm();
      saveState();
      renderAll();
    });

    // Logs search & filter
    document.getElementById('logSearchInput').addEventListener('input', (e) => {
      state.logSearch = e.target.value;
      renderPlacesAndLogs();
    });
    document.querySelectorAll('.filter-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.logFilter = btn.dataset.filter;
        saveState();
        renderPlacesAndLogs();
      });
    });

    // Settings
    document.getElementById('addThresholdForm').addEventListener('submit', (e) => {
      e.preventDefault();
      const input = document.getElementById('newThresholdInput');
      const val = parseInt(input.value, 10);
      const err = document.getElementById('thresholdError');
      if (isNaN(val) || val < 10 || val > 2000) {
        err.textContent = 'Nhập mốc khoảng cách hợp lệ từ 10m đến 2000m.';
        return;
      }
      if (state.settings.thresholds.some((t) => t.value === val)) {
        err.textContent = `Mốc ${val}m đã tồn tại.`;
        return;
      }
      err.textContent = '';
      state.settings.thresholds.push({ value: val, enabled: true });
      input.value = '';
      saveState();
      renderSettings();
    });
    document.querySelectorAll('#arrowStyleGroup .radio-card').forEach((card) => {
      card.addEventListener('click', () => {
        state.settings.arrowStyle = card.dataset.arrow;
        saveState();
        renderSettings();
      });
    });
    document.getElementById('stripDiacriticsToggle').addEventListener('change', (e) => {
      state.settings.stripDiacritics = e.target.checked;
      saveState();
      renderSettings();
    });
    document.getElementById('autoDismissToggle').addEventListener('change', (e) => {
      state.settings.autoDismissPhoneNotification = e.target.checked;
      saveState();
    });
    document.getElementById('companionSelect').addEventListener('change', (e) => {
      state.settings.companionApp = e.target.value;
      saveState();
      renderAll();
    });
    document.getElementById('btnSaveCooldown').addEventListener('click', () => {
      const val = parseInt(document.getElementById('cooldownInput').value, 10);
      const err = document.getElementById('cooldownError');
      if (isNaN(val) || val < 1 || val > 30) {
        err.textContent = 'Thời gian chống spam phải từ 1 đến 30 giây.';
        return;
      }
      err.textContent = '';
      state.settings.minCooldownSeconds = val;
      saveState();
      showToast(`Đã lưu cooldown: ${val} giây`);
    });
    document.getElementById('btnSendFontTest').addEventListener('click', () => {
      const err = document.getElementById('fontTestError');
      if (!state.permissions.postNotifications) {
        err.textContent = 'Thiếu quyền POST_NOTIFICATIONS.';
        err.classList.remove('hidden');
        return;
      }
      if (!state.env.bluetoothConnected) {
        err.textContent = 'Đang mất kết nối Bluetooth Band 6.';
        err.classList.remove('hidden');
        return;
      }
      err.classList.add('hidden');
      processRawNotification(
        { title: '150 m', text: 'Rẽ phải vào Đ. Nguyễn Trãi (Test font)', subText: '8p', ongoing: false, largeIconType: 'TURN_RIGHT' },
        { bypassCooldown: true, overrideSource: 'FONT_TEST', keepDebugInputs: true }
      );
    });

    // Debug & Parser Tab
    document.getElementById('debugForm').addEventListener('submit', (e) => {
      e.preventDefault();
      const err = document.getElementById('debugFormError');
      const title = document.getElementById('rawTitleInput').value.trim();
      const text = document.getElementById('rawTextInput').value.trim();
      const subText = document.getElementById('rawSubTextInput').value.trim();
      const largeIconType = document.getElementById('rawIconSelect').value;
      const ongoing = document.getElementById('rawOngoingInput').checked;
      if (!title && !text && largeIconType === 'NONE') {
        err.textContent = 'Cần nhập ít nhất EXTRA_TITLE, EXTRA_TEXT hoặc chọn largeIcon mẫu.';
        err.classList.remove('hidden');
        return;
      }
      err.classList.add('hidden');
      processRawNotification({ title, text, subText, ongoing, largeIconType }, { keepDebugInputs: true });
    });
    document.getElementById('btnDevSpamTest').addEventListener('click', () => {
      document.getElementById('debugFormError').classList.add('hidden');
      processRawNotification({ title: '200 m', text: 'Rẽ phải vào Đ. Nguyễn Trãi', subText: '8 phút · 2,4 km', ongoing: true, largeIconType: 'TURN_RIGHT' }, { bypassCooldown: true, keepDebugInputs: true });
      setTimeout(() => {
        processRawNotification({ title: '185 m', text: 'Rẽ phải vào Đ. Nguyễn Trãi', subText: '8 phút · 2,3 km', ongoing: true, largeIconType: 'TURN_RIGHT' }, { keepDebugInputs: true });
      }, 220);
    });
    document.getElementById('btnDevOverflow').addEventListener('click', () => {
      if (!hasRequiredPermissions() || !state.env.bluetoothConnected) {
        showToast('Cần đủ quyền & Bluetooth để bơm tin test');
        return;
      }
      document.getElementById('debugFormError').classList.add('hidden');
      let lastEmitted = null;
      let lastStep = null;
      for (let i = 1; i <= 11; i++) {
        lastStep = { maneuver: i % 2 === 0 ? 'TURN_LEFT' : 'TURN_RIGHT', distanceMeters: 500 - i * 20, streetName: `Đường số ${i}`, etaText: `${i}p`, source: 'OVERFLOW_TEST' };
        lastEmitted = emitToBand6(lastStep, formatForBand6(lastStep));
      }
      state.lastDevDecision = {
        step: lastStep,
        decision: { result: 'ALLOW', reason: 'Bơm 11 tin kiểm tra tràn bộ đệm FIFO 10/10' },
        band6Payload: lastEmitted,
        emitterStrategy: `FIFO trim -> giữ đúng ${state.bandInbox.length}/10 tin mới nhất`
      };
      state.watchMode = 'inbox';
      saveState();
      renderAll();
      showToast('Đã bơm 11 tin — Band 6 giữ đúng 10/10 mới nhất');
    });
    document.getElementById('btnDebugClear').addEventListener('click', () => {
      document.getElementById('rawTitleInput').value = '';
      document.getElementById('rawTextInput').value = '';
      document.getElementById('rawSubTextInput').value = '';
      document.getElementById('rawIconSelect').value = 'NONE';
      document.getElementById('debugFormError').classList.add('hidden');
    });

    // Band 6 hardware
    document.getElementById('bandSideButton').addEventListener('click', () => {
      const order = ['face', 'popup', 'inbox'];
      state.watchMode = order[(order.indexOf(state.watchMode) + 1) % order.length];
      saveState();
      renderBand6();
    });
    document.querySelectorAll('.wm-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.watchMode = btn.dataset.wmode;
        saveState();
        renderBand6();
      });
    });
    document.querySelectorAll('.ws-btn').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.settings.arrowStyle = btn.dataset.wstyle;
        state.watchMode = 'popup';
        saveState();
        renderAll();
      });
    });
    document.getElementById('btnClearBandInbox').addEventListener('click', () => {
      state.bandInbox = [];
      saveState();
      renderAll();
      showToast('Đã xóa hộp thư trên HONOR Band 6');
    });
  }

  bindEvents();
  renderAll();
})();
