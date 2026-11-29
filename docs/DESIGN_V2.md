# BidGlass Design V2

## Concept
**Auction Atelier** presents each listing like an object in a considered auction catalogue: quiet paper, confident black type, and warm peach reserved for live moments and action. The supplied shield-and-gavel mark signals trusted bidding and protection; its solid black silhouette stays crisp against light surfaces. Glass is a deliberate floating layer; content remains calm and opaque.

## Logo concept
Use the supplied **shield enclosing a diagonal auction gavel**. Its black silhouette is the primary mark; the checkerboard backdrop has been removed and the mark is used on navigation, auth pages, footer, and browser icons.

## Tokens
| Role | Token | Value |
|---|---|---|
| Paper | `--atelier-paper` | `#FFFCF8` |
| Surface | `--atelier-white` | `#FFFFFF` |
| Text | `--atelier-ink` | `#171411` |
| Secondary text | `--atelier-muted` | `#625A53` |
| Peach | `--atelier-peach` | `#FFB58A` |
| Peach text | `--atelier-peach-ink` | `#9A3D16` |
| Divider | `--atelier-line` | `#E7DDD4` |
| Quiet surface | `--atelier-soft` | `#F5EFE8` |

Palette stays white, peach, black, and warm neutral shades. Small text on peach uses deep peach or black only when contrast is at least 4.5:1.
- **Spacing:** 4, 8, 12, 16, 24, 32, 48, 64 px.
- **Radii:** 8 controls, 14 fields, 20 cards, 28 feature panels, pill chips.
- **Shadows:** control 0 2px 8px #1714110A; card 0 12px 32px #1714110D; overlay 0 24px 64px #1714111A.
- **Blur:** 0 content, 12 px navbar, 20 px bid/modal/toast.
- **Type:** Sora headings, Manrope body/UI; 12/14/16/20/28/40/56 px with 16/20/24/28/36/48/64 px line heights. Tabular figures for prices and timers.

## Glass and motion
Glass only on floating navbar, bid panel, modal, toast, notification popover. Cards/tables/forms use opaque white or warm surfaces with fine dividers. Keep text on opaque backing if blur or peach could reduce contrast.
Three global effects: still peach light field with fine grain; short control press/entrance; subtle image zoom on hover-capable pointers. Disable motion under `prefers-reduced-motion`, blur under `prefers-reduced-transparency`. At most two moving elements per view.
One page signature: Home editorial live-auction feature; detail refractive Bid Lens; login/register calm split composition; My bids/Notifications status grouping; Admin data-first layouts. No effect changes app data or behavior.

## Components
- **Navbar:** compact floating white capsule, custom mark/wordmark, clear active route; mobile bar respects safe area.
- **Hero:** editorial Sora headline, concise description, one high-contrast browse action; useful live summary only.
- **Auction card:** fixed image ratio, opaque body, category/status line, two-line title, tabular price, countdown chip and bid count; image zoom on hover only.
- **Badges:** compact peach/outline or black; never encode status by color alone.
- **Countdown:** tabular digits and explicit close status; peach urgency marker near close, no continuous pulse except under five minutes.
- **Bid panel:** one floating glass focus; price, increment, entry, action, minimum guidance.
- **Bid history:** aligned time, bidder, amount; sealed amounts private until close.
- **Forms:** visible labels, 44 px controls, adjacent errors/help; preserve names, ids, validation, labels, handlers.
- **Tables:** opaque, stable columns, quiet separators, grouped actions; scroll horizontally when narrow.
- **Modals:** high-contrast dialog, restrained scrim, clear action order, large controls.
- **Toasts:** compact floating glass and status icon; clear mobile-bar space.
- **Notifications:** readable message/time order, unread state not color-only.
- **Empty states:** concise copy and one relevant action, no oversized filler.
- **Skeletons:** warm neutral; shimmer only when motion is allowed.
- **Footer:** short brand signature and useful links.

## Page layouts
- **Home:** focused hero/browse action, useful live activity, scrollable filters, image-led grid.
- **Auction detail:** gallery/facts beside one Bid Lens on desktop; stack on mobile.
- **Login/Register:** calm composition and compact form; existing Google sign-in and errors retained.
- **My bids:** status groups and concise rows/cards.
- **Notifications:** unread/read groups with timestamps and useful empty state.
- **Admin:** consistent section headings/actions; metrics first; readable auctions/users tables; guided import; grouped Benchmark Lab; readable diagnostics.

## Approval boundary
Proposal and static preview only. Frontend implementation has not started.
