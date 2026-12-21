#!/usr/bin/env node
/**
 * Repeatable OpenStreetMap settlement extractor for ABK_MONITOR.
 *
 * LICENSE & TOS NOTE:
 * - MapTiler Terms of Service prohibit bulk scraping / mass downloading of vector
 *   tiles to build an offline standalone gazetteer database.
 * - Therefore this script queries OpenStreetMap directly via the public Overpass API
 *   (© OpenStreetMap contributors, ODbL) with NO AI calls and produces compact
 *   per-oblast JSON index files for lazy loading.
 *
 * Usage:
 *   node scripts/extract_osm_places.mjs [--out=scripts/out/places] [--katottg=path/to/katottg.json]
 *
 * Output:
 *   <out>/index.json                 (summary + per-oblast file list)
 *   <out>/<oblast_slug>.json         (compact settlement array for lazy loading)
 *   <out>/qa_report.json             (duplicates & optional KATOTTG diff report)
 */

import fs from "node:fs";
import path from "node:path";

const OVERPASS_ENDPOINTS = [
  "https://overpass-api.de/api/interpreter",
  "https://overpass.kumi.systems/api/interpreter",
];

// Ukraine geographic bounding box (south, west, north, east)
const UKRAINE_BBOX = "44.18,22.13,52.38,40.23";

const PLACE_TYPES = [
  "city",
  "town",
  "village",
  "hamlet",
  "suburb",
  "quarter",
  "neighbourhood",
];

const PLACE_RANK = {
  city: 1,
  town: 2,
  suburb: 3,
  quarter: 4,
  neighbourhood: 5,
  village: 6,
  hamlet: 7,
};

function parseArgs(argv) {
  const args = {
    outDir: "scripts/out/places",
    katottgPath: null,
    dryRun: false,
  };
  for (const raw of argv.slice(2)) {
    if (raw.startsWith("--out=")) args.outDir = raw.slice("--out=".length);
    else if (raw.startsWith("--katottg=")) args.katottgPath = raw.slice("--katottg=".length);
    else if (raw === "--dry-run") args.dryRun = true;
  }
  return args;
}

function buildOverpassQuery() {
  const regex = PLACE_TYPES.join("|");
  return `
[out:json][timeout:180];
(
  node["place"~"^(${regex})$"](${UKRAINE_BBOX});
);
out body;
`.trim();
}

function normalizeName(value) {
  return String(value || "")
    .trim()
    .toLowerCase()
    .replace(/[’'`]/g, "'")
    .replace(/\s+/g, " ");
}

function slugifyOblast(raw) {
  const norm = normalizeName(raw);
  if (!norm) return "unknown_oblast";
  return norm
    .replace(/[^a-zа-яіїєґ0-9]+/gi, "_")
    .replace(/^_+|_+$/g, "")
    .slice(0, 48) || "unknown_oblast";
}

function normalizeElement(el) {
  const tags = el.tags || {};
  const place = tags.place;
  if (!place || !(place in PLACE_RANK)) return null;
  const uk = tags["name:uk"] || tags.name || "";
  const ru = tags["name:ru"] || "";
  const en = tags["name:en"] || "";
  if (!uk && !ru && !en) return null;

  return {
    id: `osm_${el.id}`,
    uk,
    ru,
    en,
    lat: Number(el.lat.toFixed(5)),
    lon: Number(el.lon.toFixed(5)),
    cls: place,
    rank: PLACE_RANK[place],
    oblast: tags["addr:region"] || tags["is_in:state"] || tags["addr:province"] || "",
    raion: tags["addr:district"] || tags["is_in:county"] || "",
    katottg: tags["ref:katottg"] || tags["katottg"] || "",
  };
}

function runQaCheck(items, katottgPath) {
  const seenKeys = new Map();
  const duplicates = [];
  for (const item of items) {
    const key = `${normalizeName(item.uk)}|${item.cls}|${item.lat.toFixed(2)}|${item.lon.toFixed(2)}`;
    if (seenKeys.has(key)) {
      duplicates.push({ first: seenKeys.get(key), duplicate: item.id, name: item.uk });
    } else {
      seenKeys.set(key, item.id);
    }
  }

  let katottgSummary = { checked: false, missingCount: 0, missingSample: [] };
  if (katottgPath && fs.existsSync(katottgPath)) {
    const raw = JSON.parse(fs.readFileSync(katottgPath, "utf8"));
    const refNames = Array.isArray(raw)
      ? raw.map((r) => normalizeName(typeof r === "string" ? r : r.name_uk || r.name || ""))
      : [];
    const present = new Set(items.map((i) => normalizeName(i.uk)));
    const missing = [...new Set(refNames.filter((n) => n && !present.has(n)))];
    katottgSummary = {
      checked: true,
      referenceCount: refNames.length,
      missingCount: missing.length,
      missingSample: missing.slice(0, 100),
    };
  }

  return {
    totalPlaces: items.length,
    duplicateCandidates: duplicates.length,
    duplicatesSample: duplicates.slice(0, 100),
    katottg: katottgSummary,
  };
}

async function fetchOverpassJson(query) {
  let lastError = null;
  for (const endpoint of OVERPASS_ENDPOINTS) {
    try {
      const res = await fetch(endpoint, {
        method: "POST",
        headers: {
          "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
          "User-Agent": "ABK-Monitor-Places-Extractor/1.0 (+ODbL)",
        },
        body: `data=${encodeURIComponent(query)}`,
      });
      if (!res.ok) {
        lastError = new Error(`${endpoint} returned HTTP ${res.status}`);
        continue;
      }
      return await res.json();
    } catch (err) {
      lastError = err;
    }
  }
  throw lastError || new Error("All Overpass endpoints failed");
}

async function main() {
  const args = parseArgs(process.argv);
  const query = buildOverpassQuery();

  if (args.dryRun) {
    console.log("Overpass query (dry-run):");
    console.log(query);
    return;
  }

  console.log("Fetching Ukraine place nodes from OpenStreetMap Overpass API...");
  const payload = await fetchOverpassJson(query);
  const elements = Array.isArray(payload?.elements) ? payload.elements : [];
  const normalized = elements.map(normalizeElement).filter(Boolean);

  const byOblast = new Map();
  for (const item of normalized) {
    const slug = slugifyOblast(item.oblast);
    if (!byOblast.has(slug)) byOblast.set(slug, []);
    byOblast.get(slug).push(item);
  }

  fs.mkdirSync(args.outDir, { recursive: true });
  const shards = [];
  for (const [slug, list] of byOblast.entries()) {
    list.sort((a, b) => a.rank - b.rank || a.uk.localeCompare(b.uk, "uk"));
    const fileName = `${slug}.json`;
    fs.writeFileSync(path.join(args.outDir, fileName), JSON.stringify(list));
    shards.push({ slug, file: fileName, count: list.length });
  }

  shards.sort((a, b) => b.count - a.count);
  const index = {
    source: "OpenStreetMap Overpass API (ODbL)",
    attribution: "© OpenStreetMap contributors",
    generatedAt: new Date().toISOString(),
    totalPlaces: normalized.length,
    shards,
  };
  fs.writeFileSync(path.join(args.outDir, "index.json"), JSON.stringify(index, null, 2));

  const qa = runQaCheck(normalized, args.katottgPath);
  fs.writeFileSync(path.join(args.outDir, "qa_report.json"), JSON.stringify(qa, null, 2));

  console.log(`Done: ${normalized.length} places written across ${shards.length} shards in ${args.outDir}`);
  console.log(`QA: ${qa.duplicateCandidates} duplicate candidates; KATOTTG checked=${qa.katottg.checked}`);
}

main().catch((err) => {
  console.error("Extraction failed:", err?.message || err);
  process.exit(1);
});
