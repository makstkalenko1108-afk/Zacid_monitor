/* ABK Monitor / SkyRadar — Static GitHub Pages Tactical Map */
(() => {
  const GEO = window.UKRAINE_GEO || { oblasts: [], raions: [], cities: [] };
  const canvas = document.getElementById("mapCanvas");
  const ctx = canvas.getContext("2d");

  const TARGET_TYPES = {
    uav: { label: "БпЛА / Шахед", src: "assets/uav_green.png", color: "#22e639", speedKmh: 185 },
    reactive: { label: "Реактивний БпЛА", src: "assets/reactive_orange.png", color: "#ff8000", speedKmh: 380 },
    kh101: { label: "Х-101 / КР", src: "assets/kh101_red.png", color: "#ff1e1e", speedKmh: 850 },
    kalibr: { label: "КР «Калібр»", src: "assets/kalibr_purple.png", color: "#d946ef", speedKmh: 820 },
    unknown: { label: "Невстановлений тип", src: "assets/unknown_gray.png", color: "#9ca3af", speedKmh: 220 }
  };

  // Preload sprites
  const sprites = {};
  Object.entries(TARGET_TYPES).forEach(([k, info]) => {
    const img = new Image();
    img.src = info.src;
    img.onload = () => requestDraw();
    sprites[k] = img;
  });

  // Mercator projection helper centered on Ukraine
  const MIN_LAT = 44.1, MAX_LAT = 52.5, MIN_LON = 22.0, MAX_LON = 40.3;
  const MERC_Y = (lat) => Math.log(Math.tan(Math.PI / 4 + (lat * Math.PI) / 360));
  const Y_MIN = MERC_Y(MAX_LAT);
  const Y_MAX = MERC_Y(MIN_LAT);
  const LON_SPAN = MAX_LON - MIN_LON;
  const MERC_RATIO = (Y_MAX - Y_MIN) / ((LON_SPAN * Math.PI) / 180);

  function toNorm(lat, lon) {
    return {
      x: (lon - MIN_LON) / LON_SPAN,
      y: (MERC_Y(lat) - Y_MIN) / (Y_MAX - Y_MIN)
    };
  }

  function fromNorm(nx, ny) {
    const lon = MIN_LON + nx * LON_SPAN;
    const my = Y_MIN + ny * (Y_MAX - Y_MIN);
    const lat = ((2 * Math.atan(Math.exp(my)) - Math.PI / 2) * 180) / Math.PI;
    return { lat, lon };
  }

  // Sutherland-Hodgman half-plane clip for Voronoi raion polygons inside oblasts
  function clipHalfPlane(poly, ax, ay, bx, by) {
    if (poly.length === 0) return [];
    const mx = (ax + bx) * 0.5;
    const my = (ay + by) * 0.5;
    const dx = bx - ax;
    const dy = by - ay;
    const inside = (p) => (p.x - mx) * dx + (p.y - my) * dy <= 1e-9;
    const intersect = (p1, p2) => {
      const d1 = (p1.x - mx) * dx + (p1.y - my) * dy;
      const d2 = (p2.x - mx) * dx + (p2.y - my) * dy;
      const t = d1 / (d1 - d2 + 1e-12);
      return { x: p1.x + t * (p2.x - p1.x), y: p1.y + t * (p2.y - p1.y) };
    };
    const out = [];
    for (let i = 0; i < poly.length; i++) {
      const cur = poly[i];
      const prev = poly[(i + poly.length - 1) % poly.length];
      const curIn = inside(cur);
      const prevIn = inside(prev);
      if (curIn) {
        if (!prevIn) out.push(intersect(prev, cur));
        out.push(cur);
      } else if (prevIn) {
        out.push(intersect(prev, cur));
      }
    }
    return out;
  }

  // Precompute normalized oblast polygons & Voronoi raion polygons
  const oblastPolys = GEO.oblasts.map((ob) => {
    const poly = ob.polygon.map(([lat, lon]) => toNorm(lat, lon));
    const raionSeeds = GEO.raions
      .filter((r) => r.oblastId === ob.id)
      .map((r) => ({ ...r, ...toNorm(r.lat, r.lon) }));

    // Use isotropic aspect when clipping Voronoi so district shapes match geography
    const isoScale = MERC_RATIO;
    const isoOblast = poly.map((p) => ({ x: p.x, y: p.y * isoScale }));
    const raionCells = raionSeeds.map((seed, idx) => {
      let cell = isoOblast;
      for (let j = 0; j < raionSeeds.length; j++) {
        if (idx === j) continue;
        const other = raionSeeds[j];
        cell = clipHalfPlane(cell, seed.x, seed.y * isoScale, other.x, other.y * isoScale);
        if (cell.length < 3) break;
      }
      return cell.map((p) => ({ x: p.x, y: p.y / isoScale }));
    }).filter((c) => c.length >= 3);

    return {
      ...ob,
      poly,
      centerNorm: toNorm(ob.center[0], ob.center[1]),
      raionCells
    };
  });

  const citiesNorm = GEO.cities.map((c) => ({ ...c, ...toNorm(c.lat, c.lon) }));

  // Camera state (defaults to full Ukraine centered cleanly)
  const cam = {
    cx: 0.5,
    cy: 0.48,
    zoom: 1.0,
    targetCx: 0.5,
    targetCy: 0.48,
    targetZoom: 1.0
  };

  function getBaseScale() {
    return Math.min(window.innerWidth * 0.92, window.innerHeight * 0.78 / MERC_RATIO);
  }

  function toScreen(nx, ny) {
    const s = getBaseScale() * cam.zoom;
    return {
      x: window.innerWidth * 0.5 + (nx - cam.cx) * s,
      y: window.innerHeight * 0.5 + (ny - cam.cy) * s * MERC_RATIO
    };
  }

  function fromScreen(sx, sy) {
    const s = getBaseScale() * cam.zoom;
    return {
      x: cam.cx + (sx - window.innerWidth * 0.5) / s,
      y: cam.cy + (sy - window.innerHeight * 0.5) / (s * MERC_RATIO)
    };
  }

  // Targets state (persisted in localStorage & URL hash)
  let targets = loadTargets();
  let selectedTargetId = null;
  let placingType = null;
  let isSimulating = false;
  let lastFrame = performance.now();
  let rafId = null;

  function loadTargets() {
    try {
      if (location.hash.startsWith("#data=")) {
        const parsed = JSON.parse(decodeURIComponent(location.hash.slice(6)));
        if (Array.isArray(parsed)) return parsed;
      }
      const saved = localStorage.getItem("skyradar_web_targets");
      if (saved) {
        const parsed = JSON.parse(saved);
        if (Array.isArray(parsed)) return parsed;
      }
    } catch (_) {}
    return [];
  }

  function saveTargets() {
    try {
      localStorage.setItem("skyradar_web_targets", JSON.stringify(targets));
    } catch (_) {}
    updateStatus();
  }

  function updateStatus() {
    document.getElementById("targetCount").textContent = String(targets.length);
  }

  // Drawing
  function drawStar(x, y, outerR, color) {
    const innerR = outerR * 0.44;
    ctx.beginPath();
    for (let i = 0; i < 10; i++) {
      const a = (i * 36 - 90) * (Math.PI / 180);
      const r = i % 2 === 0 ? outerR : innerR;
      const px = x + Math.cos(a) * r;
      const py = y + Math.sin(a) * r;
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
    ctx.strokeStyle = "rgba(0,0,0,0.85)";
    ctx.lineWidth = 2.4;
    ctx.stroke();
    ctx.fillStyle = color;
    ctx.fill();
  }

  function draw() {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = window.innerWidth;
    const h = window.innerHeight;
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

    // Pure black background
    ctx.fillStyle = "#000000";
    ctx.fillRect(0, 0, w, h);

    // 1. Charcoal oblast landmass fill
    ctx.fillStyle = "#0a0b0e";
    for (const ob of oblastPolys) {
      if (ob.poly.length < 3) continue;
      ctx.beginPath();
      ob.poly.forEach((p, idx) => {
        const sp = toScreen(p.x, p.y);
        if (idx === 0) ctx.moveTo(sp.x, sp.y);
        else ctx.lineTo(sp.x, sp.y);
      });
      ctx.closePath();
      ctx.fill();
    }

    // 2. Crisp white/light-gray raion borders
    ctx.strokeStyle = "rgba(212, 216, 224, 0.72)";
    ctx.lineWidth = Math.max(0.85, Math.min(1.4, cam.zoom * 0.75));
    ctx.lineJoin = "round";
    for (const ob of oblastPolys) {
      for (const cell of ob.raionCells) {
        ctx.beginPath();
        cell.forEach((p, idx) => {
          const sp = toScreen(p.x, p.y);
          if (idx === 0) ctx.moveTo(sp.x, sp.y);
          else ctx.lineTo(sp.x, sp.y);
        });
        ctx.closePath();
        ctx.stroke();
      }
    }

    // 3. Thick crisp white oblast borders
    ctx.strokeStyle = "#ffffff";
    ctx.lineWidth = Math.max(1.8, Math.min(2.8, 1.85 + cam.zoom * 0.25));
    ctx.lineJoin = "round";
    for (const ob of oblastPolys) {
      if (ob.poly.length < 3) continue;
      ctx.beginPath();
      ob.poly.forEach((p, idx) => {
        const sp = toScreen(p.x, p.y);
        if (idx === 0) ctx.moveTo(sp.x, sp.y);
        else ctx.lineTo(sp.x, sp.y);
      });
      ctx.closePath();
      ctx.stroke();
    }

    // 4. Decluttered city labels: gold stars for oblast centers, white dots for towns
    const placedBoxes = [];
    const maxLabels = cam.zoom >= 1.8 ? 106 : 56;
    let drawn = 0;

    for (const c of citiesNorm) {
      if (drawn >= maxLabels) break;
      const isStar = c.tier === "CAPITAL" || c.tier === "METROPOLIS";
      if (!isStar && c.tier === "DISTRICT_TOWN" && cam.zoom < 1.35) continue;
      if (!isStar && c.tier === "REGIONAL_HUB" && cam.zoom < 0.95) continue;

      const sp = toScreen(c.x, c.y);
      if (sp.x < -30 || sp.x > w + 30 || sp.y < -30 || sp.y > h + 30) continue;

      const fontSize = isStar ? 13 : (c.tier === "REGIONAL_HUB" ? 11 : 10);
      ctx.font = `${isStar ? 800 : 600} ${fontSize}px -apple-system, BlinkMacSystemFont, Inter, sans-serif`;
      const tw = ctx.measureText(c.name).width;
      const box = {
        l: sp.x - tw * 0.5 - 4,
        r: sp.x + tw * 0.5 + 4,
        t: sp.y - fontSize - 10,
        b: sp.y + (isStar ? 7 : 4)
      };
      if (placedBoxes.some((b) => !(box.r < b.l || box.l > b.r || box.b < b.t || box.t > b.b))) {
        continue;
      }
      placedBoxes.push(box);
      drawn++;

      if (isStar) {
        drawStar(sp.x, sp.y, c.tier === "CAPITAL" ? 7.5 : 6.0, "#facc15");
      } else {
        ctx.beginPath();
        ctx.arc(sp.x, sp.y, c.tier === "REGIONAL_HUB" ? 2.6 : 2.0, 0, Math.PI * 2);
        ctx.fillStyle = "#ffffff";
        ctx.fill();
      }

      ctx.textAlign = "center";
      ctx.textBaseline = "bottom";
      ctx.lineWidth = 3;
      ctx.strokeStyle = "rgba(0,0,0,0.92)";
      ctx.strokeText(c.name, sp.x, sp.y - (isStar ? 7 : 4));
      ctx.fillStyle = isStar ? "#ffffff" : "#e5e7eb";
      ctx.fillText(c.name, sp.x, sp.y - (isStar ? 7 : 4));
    }

    // 5. Targets with course line + crisp colored icon
    for (const t of targets) {
      const info = TARGET_TYPES[t.type] || TARGET_TYPES.unknown;
      const p = toNorm(t.lat, t.lon);
      const sp = toScreen(p.x, p.y);
      const rad = ((t.heading || 0) * Math.PI) / 180;

      // Directional trajectory ray
      const rayLen = 46;
      const rx = sp.x + Math.sin(rad) * rayLen;
      const ry = sp.y - Math.cos(rad) * rayLen;
      ctx.save();
      ctx.beginPath();
      ctx.setLineDash([5, 4]);
      ctx.moveTo(sp.x, sp.y);
      ctx.lineTo(rx, ry);
      ctx.strokeStyle = info.color;
      ctx.globalAlpha = 0.72;
      ctx.lineWidth = 1.6;
      ctx.stroke();
      ctx.restore();

      // Selection ring
      if (t.id === selectedTargetId) {
        ctx.beginPath();
        ctx.arc(sp.x, sp.y, 24, 0, Math.PI * 2);
        ctx.strokeStyle = "#facc15";
        ctx.lineWidth = 2;
        ctx.stroke();
      }

      // Draw upright PNG sprite rotated to exact heading
      const img = sprites[t.type];
      if (img && img.complete && img.naturalWidth > 0) {
        const iconSize = Math.max(26, Math.min(38, 28 + cam.zoom * 2.5));
        ctx.save();
        ctx.translate(sp.x, sp.y);
        ctx.rotate(rad);
        ctx.drawImage(img, -iconSize / 2, -iconSize / 2, iconSize, iconSize);
        ctx.restore();
      } else {
        ctx.beginPath();
        ctx.arc(sp.x, sp.y, 8, 0, Math.PI * 2);
        ctx.fillStyle = info.color;
        ctx.fill();
      }
    }

    document.getElementById("zoomLabel").textContent = `${cam.zoom.toFixed(1)}x`;
  }

  function requestDraw() {
    if (!rafId) {
      rafId = requestAnimationFrame(tick);
    }
  }

  function tick(now) {
    rafId = null;
    const dt = Math.min(0.1, (now - lastFrame) / 1000);
    lastFrame = now;

    // Smooth camera lerp
    let moving = false;
    ["cx", "cy", "zoom"].forEach((k) => {
      const tk = "target" + k[0].toUpperCase() + k.slice(1);
      const diff = cam[tk] - cam[k];
      if (Math.abs(diff) > 0.0005) {
        cam[k] += diff * 0.22;
        moving = true;
      } else {
        cam[k] = cam[tk];
      }
    });

    // Optional live motion simulation along heading
    if (isSimulating && targets.length > 0) {
      moving = true;
      for (const t of targets) {
        const speedKmh = (TARGET_TYPES[t.type] || TARGET_TYPES.unknown).speedKmh;
        const km = (speedKmh / 3600) * dt * 20; // 20x accelerated preview speed
        const rad = ((t.heading || 0) * Math.PI) / 180;
        t.lat += (km * Math.cos(rad)) / 111.32;
        t.lon += (km * Math.sin(rad)) / (111.32 * Math.cos((t.lat * Math.PI) / 180));
        if (t.lat < MIN_LAT || t.lat > MAX_LAT || t.lon < MIN_LON || t.lon > MAX_LON) {
          t.heading = ((t.heading || 0) + 180) % 360;
        }
      }
    }

    draw();
    if (moving) requestDraw();
  }

  // Pan & Zoom interactions
  let dragging = false;
  let dragMoved = false;
  let lastX = 0, lastY = 0;

  canvas.addEventListener("pointerdown", (e) => {
    dragging = true;
    dragMoved = false;
    lastX = e.clientX;
    lastY = e.clientY;
    canvas.setPointerCapture(e.pointerId);
  });

  canvas.addEventListener("pointermove", (e) => {
    if (!dragging) return;
    const dx = e.clientX - lastX;
    const dy = e.clientY - lastY;
    if (Math.hypot(dx, dy) > 3) dragMoved = true;
    lastX = e.clientX;
    lastY = e.clientY;
    const s = getBaseScale() * cam.zoom;
    cam.cx -= dx / s;
    cam.cy -= dy / (s * MERC_RATIO);
    cam.targetCx = cam.cx;
    cam.targetCy = cam.cy;
    requestDraw();
  });

  canvas.addEventListener("pointerup", (e) => {
    dragging = false;
    if (dragMoved) return;

    const norm = fromScreen(e.clientX, e.clientY);
    const ll = fromNorm(norm.x, norm.y);

    if (placingType) {
      const id = "t_" + Date.now();
      const target = {
        id,
        type: placingType,
        lat: Number(ll.lat.toFixed(4)),
        lon: Number(ll.lon.toFixed(4)),
        heading: 270
      };
      targets.push(target);
      saveTargets();
      selectTarget(id);
      requestDraw();
      return;
    }

    // Hit-test existing target
    let hit = null;
    for (let i = targets.length - 1; i >= 0; i--) {
      const sp = toScreen(toNorm(targets[i].lat, targets[i].lon).x, toNorm(targets[i].lat, targets[i].lon).y);
      if (Math.hypot(sp.x - e.clientX, sp.y - e.clientY) <= 24) {
        hit = targets[i];
        break;
      }
    }
    selectTarget(hit ? hit.id : null);
    requestDraw();
  });

  canvas.addEventListener("wheel", (e) => {
    e.preventDefault();
    const factor = e.deltaY < 0 ? 1.18 : 0.85;
    cam.targetZoom = Math.max(0.7, Math.min(8.0, cam.targetZoom * factor));
    requestDraw();
  }, { passive: false });

  // Inspector UI
  const inspector = document.getElementById("inspector");
  const inspIcon = document.getElementById("inspIcon");
  const inspTitle = document.getElementById("inspTitle");
  const inspHeading = document.getElementById("inspHeading");
  const inspDeg = document.getElementById("inspDeg");

  function selectTarget(id) {
    selectedTargetId = id;
    const t = targets.find((x) => x.id === id);
    if (!t) {
      inspector.classList.remove("visible");
      return;
    }
    const info = TARGET_TYPES[t.type] || TARGET_TYPES.unknown;
    inspIcon.src = info.src;
    inspTitle.textContent = info.label;
    inspHeading.value = String(t.heading || 0);
    inspDeg.textContent = `${t.heading || 0}°`;
    inspector.classList.add("visible");
  }

  inspHeading.addEventListener("input", () => {
    const t = targets.find((x) => x.id === selectedTargetId);
    if (!t) return;
    t.heading = Number(inspHeading.value);
    inspDeg.textContent = `${t.heading}°`;
    saveTargets();
    requestDraw();
  });

  document.getElementById("inspDelete").addEventListener("click", () => {
    targets = targets.filter((x) => x.id !== selectedTargetId);
    selectTarget(null);
    saveTargets();
    requestDraw();
  });

  document.getElementById("inspClose").addEventListener("click", () => {
    selectTarget(null);
    requestDraw();
  });

  // Placing toolbar
  const placeBanner = document.getElementById("placeBanner");
  document.querySelectorAll("[data-place]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const type = btn.dataset.place;
      if (placingType === type) {
        placingType = null;
        btn.classList.remove("active");
        canvas.classList.remove("placing");
        placeBanner.classList.remove("visible");
      } else {
        document.querySelectorAll("[data-place]").forEach((b) => b.classList.remove("active"));
        placingType = type;
        btn.classList.add("active");
        canvas.classList.add("placing");
        placeBanner.textContent = `Натисніть на карту, щоб додати: ${TARGET_TYPES[type].label}`;
        placeBanner.classList.add("visible");
      }
    });
  });

  // Motion toggle & share & clear
  const simBtn = document.getElementById("simBtn");
  simBtn.addEventListener("click", () => {
    isSimulating = !isSimulating;
    simBtn.classList.toggle("active", isSimulating);
    lastFrame = performance.now();
    requestDraw();
  });

  document.getElementById("clearBtn").addEventListener("click", () => {
    if (targets.length === 0) return;
    targets = [];
    selectTarget(null);
    saveTargets();
    requestDraw();
  });

  document.getElementById("shareBtn").addEventListener("click", () => {
    const encoded = encodeURIComponent(JSON.stringify(targets));
    const url = `${location.origin}${location.pathname}#data=${encoded}`;
    if (navigator.clipboard) {
      navigator.clipboard.writeText(url).then(() => {
        const b = document.getElementById("shareBtn");
        const prev = b.textContent;
        b.textContent = "Скопійовано!";
        setTimeout(() => (b.textContent = prev), 1400);
      });
    } else {
      location.hash = `data=${encoded}`;
    }
  });

  // Zoom controls & Region presets
  document.getElementById("zoomIn").addEventListener("click", () => {
    cam.targetZoom = Math.min(8.0, cam.targetZoom * 1.32);
    requestDraw();
  });
  document.getElementById("zoomOut").addEventListener("click", () => {
    cam.targetZoom = Math.max(0.7, cam.targetZoom * 0.76);
    requestDraw();
  });

  document.getElementById("focusAll").addEventListener("click", () => {
    cam.targetCx = 0.5; cam.targetCy = 0.48; cam.targetZoom = 1.0;
    requestDraw();
  });
  document.getElementById("focusWest").addEventListener("click", () => {
    const n = toNorm(49.55, 25.4);
    cam.targetCx = n.x; cam.targetCy = n.y; cam.targetZoom = 2.05;
    requestDraw();
  });
  document.getElementById("focusKyiv").addEventListener("click", () => {
    const n = toNorm(50.45, 30.52);
    cam.targetCx = n.x; cam.targetCy = n.y; cam.targetZoom = 2.6;
    requestDraw();
  });

  window.addEventListener("resize", () => requestDraw());

  updateStatus();
  requestDraw();
})();
