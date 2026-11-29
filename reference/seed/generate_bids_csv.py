#!/usr/bin/env python3
"""Generate a large synthetic bids CSV for BidGlass auction platform.

Uses only the Python standard library. Produces realistic ascending bid
patterns per auction with seeded randomness for full reproducibility.

Usage:
    python generate_bids_csv.py                        # 1M rows → bids_large.csv
    python generate_bids_csv.py --rows 500000 --out my_bids.csv
"""

import argparse
import csv
import random
import sys
import time
from datetime import datetime, timedelta


# ---------------------------------------------------------------------------
# Constants
# ---------------------------------------------------------------------------
SEED = 42
NUM_AUCTIONS = 500          # distinct auction ids
NUM_BIDDERS = 2000           # distinct bidder ids
BASE_PRICE_MIN = 100         # INR – cheapest starting price
BASE_PRICE_MAX = 500_000     # INR – most expensive starting price
MIN_INCREMENT = 10           # smallest allowed bid bump (INR)
MAX_INCREMENT_FACTOR = 0.08  # max bump as fraction of current price
AUCTION_EPOCH = datetime(2026, 1, 1)  # earliest auction start
AUCTION_SPAN_DAYS = 180      # auctions spread over ~6 months
BID_WINDOW_HOURS = 72        # each auction accepts bids for up to 72 h


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Generate a synthetic bids CSV for BidGlass."
    )
    parser.add_argument(
        "--rows",
        type=int,
        default=1_000_000,
        help="Number of bid rows to generate (default: 1 000 000).",
    )
    parser.add_argument(
        "--out",
        type=str,
        default="bids_large.csv",
        help="Output CSV filename (default: bids_large.csv).",
    )
    return parser.parse_args()


def _iso(dt: datetime) -> str:
    """Return an ISO-8601 timestamp string (no microseconds)."""
    return dt.strftime("%Y-%m-%dT%H:%M:%SZ")


def generate(rows: int, out: str) -> None:
    rng = random.Random(SEED)

    # --- pre-compute per-auction metadata -----------------------------------
    auction_ids = [f"AUC-{i+1:05d}" for i in range(NUM_AUCTIONS)]
    bidder_ids = [f"BID-{i+1:06d}" for i in range(NUM_BIDDERS)]

    # Each auction gets a random start time and a base price.
    auction_meta: dict[str, dict] = {}
    for aid in auction_ids:
        start = AUCTION_EPOCH + timedelta(
            days=rng.randint(0, AUCTION_SPAN_DAYS),
            hours=rng.randint(0, 23),
            minutes=rng.randint(0, 59),
        )
        base = round(rng.uniform(BASE_PRICE_MIN, BASE_PRICE_MAX), 2)
        auction_meta[aid] = {
            "start": start,
            "current_price": base,
            "last_ts": start,
        }

    # --- generate rows ------------------------------------------------------
    t0 = time.monotonic()
    report_every = max(rows // 100, 1)  # progress every 1 %

    with open(out, "w", newline="", encoding="utf-8") as fh:
        writer = csv.writer(fh)
        writer.writerow(["auctionId", "bidderId", "amount", "timestamp"])

        for i in range(rows):
            # pick a random auction
            aid = rng.choice(auction_ids)
            meta = auction_meta[aid]

            # realistic ascending increment
            price = meta["current_price"]
            increment = max(
                MIN_INCREMENT,
                round(rng.uniform(MIN_INCREMENT, price * MAX_INCREMENT_FACTOR), 2),
            )
            new_price = round(price + increment, 2)
            meta["current_price"] = new_price

            # timestamp moves forward a little from the last bid on this auction
            gap = timedelta(
                seconds=rng.randint(1, int(BID_WINDOW_HOURS * 3600 / max(rows // NUM_AUCTIONS, 1)))
            )
            ts = meta["last_ts"] + gap
            meta["last_ts"] = ts

            bidder = rng.choice(bidder_ids)
            writer.writerow([aid, bidder, f"{new_price:.2f}", _iso(ts)])

            # progress indicator
            if (i + 1) % report_every == 0 or i == rows - 1:
                pct = (i + 1) / rows * 100
                elapsed = time.monotonic() - t0
                rate = (i + 1) / elapsed if elapsed else 0
                sys.stdout.write(
                    f"\r  [{pct:5.1f}%]  {i+1:>{len(str(rows))}}/{rows} rows  "
                    f"({rate:,.0f} rows/s)"
                )
                sys.stdout.flush()

    elapsed = time.monotonic() - t0
    print(f"\n✓ Wrote {rows:,} rows to {out} in {elapsed:.1f}s")


def main() -> None:
    args = parse_args()
    if args.rows < 1:
        sys.exit("Error: --rows must be >= 1")
    generate(args.rows, args.out)


if __name__ == "__main__":
    main()
