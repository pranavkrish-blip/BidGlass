# Ended-Auction History Generation Rules (`SeedLoader`)

Insert `ENDED` items from `reference/seed/auctions-extra.json` directly into JPA repositories (bypassing live `BidService` validation and locks).

## 1. Outcome & Bid Generation
- If `timing.outcome == "UNSOLD"` or `timing.bidCount == 0`: save with `status = ENDED`, `currentPrice = startPrice`, `winnerId = null`, `highestBidderId = null`, and 0 `Bid` rows.
- If `timing.outcome == "SOLD"` (`bidCount > 0`):
  - Let `endTime = now - endedMinutesAgo`, `startTime = endTime - (bidCount * 35 minutes)`.
  - Generate `bidCount` ascending `Bid` rows: first bid `>= startPrice`; each next bid adds `minIncrement * (1..3)`.
  - Space timestamps 6–60 minutes apart chronologically; final bid lands 2–10 minutes before `endTime`.
  - Set `winnerId = highestBidderId = lastBid.bidderId`, `currentPrice = lastBid.amount`, `status = ENDED`.

## 2. Bidder Pool (11 accounts total)
Draw bidders in varied order (no consecutive self-bids for `ENGLISH` items):
- **Real demo users** (already in `users.json`, `bot = false`):
  - Aarav Sharma (`aarav.sharma@bidglass.local`), Priya Deshmukh (`priya.deshmukh@bidglass.local`), Rohan Mehta (`rohan.mehta@bidglass.local`), Ananya Iyer (`ananya.iyer@bidglass.local`), Vikram Patil (`vikram.patil@bidglass.local`)
- **6 fictional bot users** (seed with `role = USER`, `bot = true`, excluded from leaderboards):
  - Diya Nair (`diya.nair@demo.bidglass`), Kabir Verma (`kabir.verma@demo.bidglass`), Meera Joshi (`meera.joshi@demo.bidglass`), Siddharth Rao (`siddharth.rao@demo.bidglass`), Tanya Kapoor (`tanya.kapoor@demo.bidglass`), Arjun Kulkarni (`arjun.kulkarni@demo.bidglass`)

## 3. Historical Notifications
Create `WON` (for winner) and `LOST` (once per unique losing bidder) notifications **only** when the bidder has `bot = false`. Never generate notifications for bot accounts.
