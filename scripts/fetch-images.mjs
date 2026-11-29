// Usage: node scripts/fetch-images.mjs
// Downloads up to 3 title-matched, freely licensed Wikimedia Commons photos per slug.
// Stores local files plus photographer/license credits; it does not hotlink the app to Commons.

import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '..');
const QUERIES_PATH = path.join(ROOT, 'reference', 'seed', 'image-queries.json');
const OUT_DIR = path.join(ROOT, 'frontend', 'public', 'auction-images');
const CREDITS_PATH = path.join(OUT_DIR, 'photo-credits.json');
const REVIEW_PATH = path.join(ROOT, 'docs', 'IMAGES_REVIEW.md');

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function fetchWithRetry(url, options = {}, attempts = 5) {
  let lastError;
  for (let attempt = 0; attempt < attempts; attempt++) {
    try {
      const response = await fetch(url, options);
      if (response.ok) return response;
      const retryable = response.status === 429 || response.status >= 500;
      if (!retryable || attempt === attempts - 1) {
        throw new Error(`HTTP ${response.status}`);
      }
      const retryAfter = Number(response.headers.get('retry-after'));
      const waitMs = Number.isFinite(retryAfter) && retryAfter > 0
        ? retryAfter * 1000
        : Math.min(30000, 3000 * (2 ** attempt));
      console.warn(`Wikimedia returned ${response.status}; retrying in ${Math.ceil(waitMs / 1000)}s`);
      await sleep(waitMs);
    } catch (err) {
      lastError = err;
      if (attempt === attempts - 1 || !/fetch failed|network|timeout|HTTP 429|HTTP 5\d\d/i.test(err.message)) throw err;
      await sleep(Math.min(30000, 3000 * (2 ** attempt)));
    }
  }
  throw lastError;
}

async function fileExists(filePath) {
  try {
    await fs.access(filePath);
    return true;
  } catch {
    return false;
  }
}

function queryWords(query) {
  return query
    .toLowerCase()
    .split(/\s+/)
    .map((w) => w.replace(/[^a-z0-9]/g, ''))
    .filter((w) => w.length >= 2);
}

function altMatchesQuery(alt, words) {
  if (!alt) return false;
  const lower = alt.toLowerCase();
  return words.some((w) => lower.includes(w));
}

function htmlText(value = '') {
  return value.replace(/<[^>]*>/g, '').replace(/&nbsp;/g, ' ').replace(/&amp;/g, '&').replace(/&#39;/g, "'").trim();
}

function metadataValue(metadata, key) {
  return htmlText(metadata?.[key]?.value || '');
}

async function searchCommons(query) {
  const params = new URLSearchParams({
    action: 'query',
    generator: 'search',
    gsrsearch: `filetype:bitmap ${query}`,
    gsrnamespace: '6',
    gsrlimit: '20',
    prop: 'imageinfo',
    iiprop: 'mime|url|extmetadata',
    iiurlwidth: '1100',
    format: 'json',
    origin: '*',
  });
  const res = await fetchWithRetry(`https://commons.wikimedia.org/w/api.php?${params}`, {
    headers: { 'User-Agent': 'BidGlassAuctionDemo/1.0 (student project; local auction UI)' },
  });
  const data = await res.json();
  return Object.values(data.query?.pages || {}).map((page) => {
    const info = page.imageinfo?.[0];
    const meta = info?.extmetadata || {};
    const license = metadataValue(meta, 'LicenseShortName');
    const artistHtml = meta.Artist?.value || '';
    const photographerUrl = artistHtml.match(/href=["']([^"']+)["']/i)?.[1] || info?.descriptionurl;
    const photographer = metadataValue(meta, 'Artist').replace(/\s+from\s+.+$/i, '');
    const description = metadataValue(meta, 'ImageDescription') || metadataValue(meta, 'ObjectName') || page.title.replace(/^File:/, '');
    return {
      id: page.pageid,
      title: page.title,
      src: info?.thumburl || info?.url,
      alt: description,
      photographer: photographer || 'Wikimedia Commons contributor',
      photographerUrl,
      sourceUrl: info?.descriptionurl,
      license,
      licenseUrl: metadataValue(meta, 'LicenseUrl'),
    };
  }).filter((photo) => photo.src && photo.license && /(CC|Creative Commons|public domain|CC0)/i.test(photo.license));
}

async function downloadBinary(url, destPath) {
  const res = await fetchWithRetry(url, { headers: { 'User-Agent': 'BidGlassAuctionDemo/1.0 (student project)' } });
  const buf = Buffer.from(await res.arrayBuffer());
  await fs.writeFile(destPath, buf);
}

async function main() {
  const queries = JSON.parse(await fs.readFile(QUERIES_PATH, 'utf8'));
  await fs.mkdir(OUT_DIR, { recursive: true });

  let existingCredits = {};
  if (await fileExists(CREDITS_PATH)) {
    try {
      existingCredits = JSON.parse(await fs.readFile(CREDITS_PATH, 'utf8'));
    } catch {
      existingCredits = {};
    }
  }

  const usedPhotoIds = new Set();
  const reviewRows = [];
  let downloaded = 0;
  let skipped = 0;
  let warnings = 0;

  const entries = Object.entries(queries);
  for (let idx = 0; idx < entries.length; idx++) {
    const [slug, query] = entries[idx];
    const targetFiles = [1, 2, 3].map((n) => `${slug}-${n}.jpg`);
    const cached = existingCredits[slug] || [];
    const allCachedFilesExist = cached.length >= 3
      && (await Promise.all(cached.map((credit) => fileExists(path.join(OUT_DIR, credit.file))))).every(Boolean);

    if (allCachedFilesExist) {
      skipped += cached.length;
      const alts = existingCredits[slug].map((c) => c.alt || '').join('; ');
      reviewRows.push(`| \`${slug}\` | ${query} | ${cached.map((credit) => credit.file).join(', ')} | ${alts.replace(/\|/g, '/')} | OK (cached) |`);
      continue;
    }

    let photos = [];
    try {
      photos = await searchCommons(query);
    } catch (err) {
      warnings++;
      console.warn(`WARN [${slug}]: ${err.message}`);
      reviewRows.push(`| \`${slug}\` | ${query} | none | — | WARNING: ${err.message} |`);
      await sleep(2500);
      continue;
    }

    const words = queryWords(query);
    const fresh = photos.filter((photo) => !usedPhotoIds.has(photo.id));
    const chosen = fresh
      .map((photo) => ({ ...photo, score: words.filter((word) => `${photo.title} ${photo.alt}`.toLowerCase().includes(word)).length }))
      .filter((photo) => photo.score > 0)
      .sort((a, b) => b.score - a.score)
      .slice(0, 3);

    if (chosen.length === 0) {
      warnings++;
      console.warn(`WARN [${slug}]: no licensed title-matched Commons photos for "${query}"`);
      reviewRows.push(`| \`${slug}\` | ${query} | none | — | WARNING: no matching licensed photo |`);
      await sleep(400);
      continue;
    }

    if (chosen.length < 3) {
      warnings++;
      console.warn(`WARN [${slug}]: only ${chosen.length} licensed matching photo(s)`);
    }

    const slugCredits = [];
    const savedNames = [];
    const alts = [];

    for (let slot = 0; slot < chosen.length; slot++) {
      const photo = chosen[slot];
      usedPhotoIds.add(photo.id);
      const fileName = `${slug}-${slot + 1}.jpg`;
      const destPath = path.join(OUT_DIR, fileName);

      if (await fileExists(destPath)) {
        skipped++;
      } else {
        const imgUrl = photo.src;
        try {
          await downloadBinary(imgUrl, destPath);
          downloaded++;
        } catch (err) {
          warnings++;
          console.warn(`WARN [${fileName}]: ${err.message}`);
        }
      }

      savedNames.push(fileName);
      alts.push(photo.alt || '');
      slugCredits.push({
        file: fileName,
        photographer: photo.photographer || 'Pexels contributor',
        photographerUrl: photo.photographerUrl || photo.sourceUrl,
        sourceUrl: photo.sourceUrl,
        sourceName: 'Wikimedia Commons',
        license: photo.license,
        licenseUrl: photo.licenseUrl,
        alt: photo.alt || '',
      });
    }

    existingCredits[slug] = slugCredits;
    const anyWordMatch = alts.some((a) => altMatchesQuery(a, words));
    const flag = anyWordMatch ? 'OK' : 'WARNING: alt text shares no word with query';
    if (!anyWordMatch) warnings++;

    reviewRows.push(
      `| \`${slug}\` | ${query} | ${savedNames.join(', ')} | ${alts.join(' / ').replace(/\|/g, '/')} | ${flag}; ${chosen.map((photo) => photo.license).join(', ')} |`
    );

    if (idx < entries.length - 1) {
      await sleep(2500);
    }
  }

  await fs.writeFile(CREDITS_PATH, JSON.stringify(existingCredits, null, 2) + '\n', 'utf8');

  const reviewDoc = [
    '# Images Review',
    '',
    'Generated by `scripts/fetch-images.mjs`. Review any rows marked `WARNING`.',
    '',
    '| Slug | Query | Files | Alt text | Status |',
    '|---|---|---|---|---|',
    ...reviewRows,
    '',
  ].join('\n');
  await fs.writeFile(REVIEW_PATH, reviewDoc, 'utf8');

  console.log(`\nSummary: downloaded=${downloaded}, skipped=${skipped}, warnings=${warnings}`);
  console.log(`Credits: ${CREDITS_PATH}`);
  console.log(`Review:  ${REVIEW_PATH}`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
