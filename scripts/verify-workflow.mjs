// End-to-end multi-account workflow check for BidGlass (Node 18+, zero dependencies).
// Usage: node scripts/verify-workflow.mjs
// Optional env: BASE_URL=http://localhost:5173 (default)

import assert from 'node:assert/strict';

const BASE_URL = (process.env.BASE_URL || 'http://localhost:5173').replace(/\/$/, '');

const THIRTY_DAY_TITLES = [
  'Studio reference monitor pair',
  'Brass maritime sextant boxed',
  'Charcoal architectural study',
  'Merino wool overcoat camel',
  'Atlas of Indian architecture',
  'Walnut pour-over coffee stand',
];

class CookieClient {
  constructor(name) {
    this.name = name;
    this.cookies = new Map();
  }

  storeCookies(res) {
    const rawList = typeof res.headers.getSetCookie === 'function'
      ? res.headers.getSetCookie()
      : (res.headers.get('set-cookie') ? [res.headers.get('set-cookie')] : []);
    for (const raw of rawList) {
      const first = raw.split(';')[0];
      const eq = first.indexOf('=');
      if (eq <= 0) continue;
      const key = first.slice(0, eq).trim();
      const val = first.slice(eq + 1).trim();
      if (!val || /Max-Age=0/i.test(raw)) {
        this.cookies.delete(key);
      } else {
        this.cookies.set(key, val);
      }
    }
  }

  cookieHeader() {
    if (this.cookies.size === 0) return '';
    return Array.from(this.cookies.entries()).map(([k, v]) => `${k}=${v}`).join('; ');
  }

  async request(method, path, body = undefined) {
    const headers = {};
    const cookie = this.cookieHeader();
    if (cookie) headers.Cookie = cookie;
    if (body !== undefined) headers['Content-Type'] = 'application/json';

    const res = await fetch(`${BASE_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    this.storeCookies(res);
    const text = await res.text();
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = null;
    }
    return { status: res.status, ok: res.ok, json, text };
  }
}

async function readSseEvents(url, cookieHeader, triggerFn) {
  const controller = new AbortController();
  const events = [];
  const res = await fetch(`${BASE_URL}${url}`, {
    headers: cookieHeader ? { Cookie: cookieHeader } : {},
    signal: controller.signal,
  });
  assert.equal(res.status, 200, `SSE ${url} should return 200`);

  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  const pump = (async () => {
    try {
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        const chunks = buffer.split(/\r?\n\r?\n/);
        buffer = chunks.pop() || '';
        for (const chunk of chunks) {
          let eventName = 'message';
          let data = '';
          for (const line of chunk.split(/\r?\n/)) {
            if (line.startsWith('event:')) eventName = line.slice(6).trim();
            if (line.startsWith('data:')) data += line.slice(5).trim();
          }
          if (data) {
            try {
              events.push({ event: eventName, data: JSON.parse(data) });
            } catch {
              events.push({ event: eventName, data });
            }
          }
        }
      }
    } catch {
      // aborted cleanly
    }
  })();

  await new Promise((r) => setTimeout(r, 400));
  await triggerFn();
  await new Promise((r) => setTimeout(r, 700));
  controller.abort();
  await pump;
  return events;
}

async function main() {
  const anon = new CookieClient('anon');
  const admin = new CookieClient('admin');
  const userA = new CookieClient('userA');
  const userB = new CookieClient('userB');
  const userC = new CookieClient('userC');

  console.log(`1. Checking frontend & 30-day seeded auctions via ${BASE_URL}...`);
  const homeHtml = await anon.request('GET', '/');
  assert.equal(homeHtml.status, 200, 'Frontend root should return 200');
  assert.match(homeHtml.text, /BidGlass/i, 'Frontend HTML should include BidGlass');

  const liveRes = await anon.request('GET', '/api/auctions?status=LIVE&size=100');
  assert.equal(liveRes.status, 200);
  const liveItems = liveRes.json?.data?.content || [];
  const minThirtyDaysMs = 29 * 24 * 60 * 60 * 1000;
  for (const title of THIRTY_DAY_TITLES) {
    const match = liveItems.find((a) => a.title === title);
    assert.ok(match, `Missing 30-day fake auction: ${title}`);
    const remainingMs = new Date(match.endTime).getTime() - Date.now();
    assert.ok(remainingMs >= minThirtyDaysMs, `${title} should run for ~30 days`);
  }
  console.log(`   Verified all ${THIRTY_DAY_TITLES.length} 30-day fake auctions are LIVE.`);

  console.log('2. Verifying Admin login, dashboard, and role guards...');
  const adminLogin = await admin.request('POST', '/api/auth/login', {
    email: 'admin@bidglass.local',
    password: 'Admin@12345',
  });
  assert.equal(adminLogin.status, 200, 'Admin login failed');
  assert.equal(adminLogin.json.data.role, 'ADMIN');

  const dash = await admin.request('GET', '/api/admin/dashboard');
  assert.equal(dash.status, 200);
  assert.ok(dash.json.data.liveCount >= THIRTY_DAY_TITLES.length);

  const now = Date.now();
  const createEng = await admin.request('POST', '/api/admin/auctions', {
    title: `Workflow English Lot ${now}`,
    description: 'End-to-end multi-account verification auction.',
    category: 'Gadgets',
    type: 'ENGLISH',
    startPrice: 1000,
    minIncrement: 100,
    startTime: new Date(now - 60_000).toISOString(),
    endTime: new Date(now + 30 * 60_000).toISOString(),
    imageUrl: '',
  });
  assert.equal(createEng.status, 201, `Create English auction failed: ${createEng.text}`);
  const englishId = createEng.json.data.id;

  const createSealed = await admin.request('POST', '/api/admin/auctions', {
    title: `Workflow Sealed Lot ${now}`,
    description: 'End-to-end sealed-bid verification auction.',
    category: 'Art',
    type: 'SEALED_BID',
    startPrice: 2000,
    minIncrement: 200,
    startTime: new Date(now - 60_000).toISOString(),
    endTime: new Date(now + 30 * 60_000).toISOString(),
    imageUrl: '',
  });
  assert.equal(createSealed.status, 201);
  const sealedId = createSealed.json.data.id;

  const unauthBid = await anon.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1000 });
  assert.equal(unauthBid.status, 401, 'Logged-out bid must return 401');

  const adminBid = await admin.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1000 });
  assert.equal(adminBid.status, 403, 'Admin bid must return 403');
  console.log('   Admin controls and 401/403 guards passed.');

  console.log('3. Logging in Account A, Account B, and registering Account C...');
  const loginA = await userA.request('POST', '/api/auth/login', {
    email: 'aarav.sharma@bidglass.local',
    password: 'User@12345',
  });
  assert.equal(loginA.status, 200, 'Account A login failed');

  const loginB = await userB.request('POST', '/api/auth/login', {
    email: 'priya.deshmukh@bidglass.local',
    password: 'User@12345',
  });
  assert.equal(loginB.status, 200, 'Account B login failed');

  const regC = await userC.request('POST', '/api/auth/register', {
    name: 'Workflow Tester',
    email: `workflow.${now}@bidglass.local`,
    password: 'User@12345',
  });
  assert.equal(regC.status, 201, `Account C registration failed: ${regC.text}`);

  console.log('4. Testing multi-account bidding, auto-bid, watchlist, and outbid flow...');
  const watchA = await userA.request('POST', `/api/me/watchlist/${englishId}`);
  assert.equal(watchA.status, 200);
  assert.equal(watchA.json.data.watching, true);

  const bidA1 = await userA.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1000 });
  assert.equal(bidA1.status, 201, `Account A bid failed: ${bidA1.text}`);

  const selfOutbid = await userA.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1100 });
  assert.equal(selfOutbid.status, 400, 'Self-outbid should be rejected');

  const bidB1 = await userB.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1200 });
  assert.equal(bidB1.status, 201, `Account B bid failed: ${bidB1.text}`);

  const bidC1 = await userC.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1400 });
  assert.equal(bidC1.status, 201, `Account C bid failed: ${bidC1.text}`);

  const myBidsA = await userA.request('GET', '/api/me/bids');
  const stateA = myBidsA.json.data.find((b) => b.auctionId === englishId)?.bidState;
  assert.equal(stateA, 'Outbid', 'Account A should see Outbid');

  const myBidsC = await userC.request('GET', '/api/me/bids');
  const stateC = myBidsC.json.data.find((b) => b.auctionId === englishId)?.bidState;
  assert.equal(stateC, 'Winning', 'Account C should see Winning');

  // Account A enables auto-bid up to 2000 -> immediately becomes leader at 1500
  const autoA = await userA.request('PUT', `/api/me/auctions/${englishId}/autobid`, { maxAmount: 2000 });
  assert.equal(autoA.status, 200);

  // Account B places 1700 -> Account A auto-counters to 1800
  const bidB2 = await userB.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1700 });
  assert.equal(bidB2.status, 201);

  const detailAfterAuto = await anon.request('GET', `/api/auctions/${englishId}`);
  assert.equal(Number(detailAfterAuto.json.data.currentPrice), 1800);
  assert.equal(detailAfterAuto.json.data.highestBidderId, loginA.json.data.id);

  console.log('5. Verifying live SSE stream (CONNECTED, VIEWERS, BID_PLACED)...');
  const sseEvents = await readSseEvents(`/api/auctions/${englishId}/stream`, '', async () => {
    const bidB3 = await userB.request('POST', `/api/auctions/${englishId}/bids`, { amount: 1900 });
    assert.equal(bidB3.status, 201);
  });
  assert.ok(sseEvents.some((e) => e.event === 'CONNECTED'), 'Expected SSE CONNECTED');
  assert.ok(sseEvents.some((e) => e.event === 'VIEWERS'), 'Expected SSE VIEWERS');
  assert.ok(sseEvents.some((e) => e.event === 'BID_PLACED' && Number(e.data.currentPrice) === 2000),
    'Expected SSE BID_PLACED for auto-bid counter at 2000');

  console.log('6. Verifying sealed-bid privacy, sparkline, related, leaderboard & demo bots...');
  const sealedA = await userA.request('POST', `/api/auctions/${sealedId}/bids`, { amount: 2500 });
  assert.equal(sealedA.status, 201);
  const sealedHidden = await userB.request('GET', `/api/auctions/${sealedId}/bids`);
  assert.equal(sealedHidden.json.data.bidsVisible, false);
  assert.equal(sealedHidden.json.data.bids.length, 0);
  const sealedB = await userB.request('POST', `/api/auctions/${sealedId}/bids`, { amount: 3000 });
  assert.equal(sealedB.status, 201);

  const engBids = await anon.request('GET', `/api/auctions/${englishId}/bids`);
  assert.ok(engBids.json.data.priceSeries.length >= 4, 'Expected sparkline priceSeries');

  const related = await anon.request('GET', `/api/auctions/${englishId}/related`);
  assert.equal(related.status, 200);

  const lb = await anon.request('GET', '/api/leaderboard');
  assert.equal(lb.status, 200);

  const demoStart = await admin.request('POST', '/api/admin/demo/start');
  assert.equal(demoStart.status, 200);
  assert.equal(demoStart.json.data.running, true);
  const demoStop = await admin.request('POST', '/api/admin/demo/stop');
  assert.equal(demoStop.status, 200);
  assert.equal(demoStop.json.data.running, false);

  console.log('7. Closing test auctions and verifying WON/LOST notifications & logout...');
  const closeEng = await admin.request('POST', `/api/admin/auctions/${englishId}/close`);
  assert.equal(closeEng.status, 200);
  assert.equal(closeEng.json.data.winnerId, loginA.json.data.id);

  const closeSealed = await admin.request('POST', `/api/admin/auctions/${sealedId}/close`);
  assert.equal(closeSealed.status, 200);
  assert.equal(closeSealed.json.data.winnerId, loginB.json.data.id);

  const notifA = await userA.request('GET', '/api/me/notifications?page=0&size=20');
  assert.ok(notifA.json.data.content.some((n) => n.type === 'WON' && n.auctionId === englishId),
    'Account A should receive WON notification');

  const logoutA = await userA.request('POST', '/api/auth/logout');
  assert.equal(logoutA.status, 200);
  const meAfterLogout = await userA.request('GET', '/api/auth/me');
  assert.equal(meAfterLogout.status, 401);

  console.log('\nALL WORKFLOW CHECKS PASSED!');
}

main().catch((err) => {
  console.error('\nWORKFLOW CHECK FAILED:', err);
  process.exit(1);
});
