# 03 — DESIGN SPEC: "Liquid Glass" auction house

## Concept
BidGlass feels like a night-time auction gallery seen through frosted glass. A saturated, slowly drifting colour field sits behind everything; every surface is translucent glass that bends and blurs it. Boldness is spent in ONE place: the live **Bid Lens** on the auction page (a refractive glass panel with a rolling price). Everything else stays calm and quiet.
Audience: students/young adults bidding on collectibles, gadgets, art. Tone: clear, confident, plain words. Single dark-glass theme (no light mode required).

## Tokens
| Token | Value | Use |
|---|---|---|
| --ink-deep | #0E1B3D | page base (deep indigo-navy) |
| --haze-violet | #6A4DFF | background blob, secondary accent |
| --tide | #1FB6C9 | primary actions, links, focus ring |
| --signal-coral | #FF6B5E | outbid / ending soon / destructive |
| --win-mint | #3DDC97 | winning / success |
| --text | rgba(255,255,255,.94) | primary text |
| --text-dim | rgba(255,255,255,.68) | secondary text (keep >= 4.5:1 on glass) |
| --glass-fill | linear-gradient(135deg, rgba(255,255,255,.20), rgba(255,255,255,.06)) | panels |
| --glass-border | rgba(255,255,255,.28) | 1px edge |
| --radius-lg / md / sm | 28px / 18px / 12px | panels / cards+inputs / chips (vary radius by hierarchy) |
Type: Display **Sora** (600/700) for headings and prices; UI/body **Manrope** (400/500/600). Prices use `font-variant-numeric: tabular-nums`. Scale 12/14/16/20/28/40/56. Body line length <= 70ch. Sentence case everywhere; no ALL-CAPS labels, no eyebrow labels, no decorative numbering.
Background: fixed layer of 3 blurred radial blobs (violet, tide, a small coral) drifting very slowly (60–90 s loop) over --ink-deep; add faint noise (SVG data-URI) at 4% to avoid banding.

## Glass recipe (use as the base for `.glass`)
```css
.glass{
  background:var(--glass-fill);
  backdrop-filter:blur(22px) saturate(170%);
  -webkit-backdrop-filter:blur(22px) saturate(170%);
  border:1px solid var(--glass-border);
  border-radius:var(--radius-lg);
  box-shadow:
    inset 1.5px 1.5px 0 rgba(255,255,255,.55),   /* specular top-left edge */
    inset -1px -1px 0 rgba(255,255,255,.10),
    0 20px 50px rgba(4,8,28,.38);
}
.glass--strong{ background:linear-gradient(135deg,rgba(255,255,255,.30),rgba(255,255,255,.10)); }
@supports not (backdrop-filter:blur(1px)){ .glass{ background:rgba(24,36,80,.88);} }
@media (prefers-reduced-transparency:reduce){ .glass{ backdrop-filter:none; background:rgba(24,36,80,.92);} }
```
**Bid Lens (the memorable element):** progressive enhancement on Chromium via inline SVG filter (`<GlassFilters/>` component, rendered once in App):
`<filter id="lens"><feTurbulence type="fractalNoise" baseFrequency="0.012 0.018" numOctaves="2" seed="7" result="n"/><feDisplacementMap in="SourceGraphic" in2="n" scale="18" xChannelSelector="R" yChannelSelector="G"/></filter>` applied as `backdrop-filter:url(#lens) blur(14px)` inside `@supports`. Must degrade to the normal glass. The price inside rolls digit-by-digit when a new bid lands (CSS transform on tabular digits) and the panel edge pulses once in --tide; if outbid it pulses --signal-coral.

## Components
Navbar (floating glass pill, logo "BidGlass", links Auctions / My bids, bell with count badge, avatar menu with **Log out**; admins also see Admin). Buttons: primary (tide fill + glass highlight), secondary (glass), danger (coral), ghost; min height 44px; visible 3px focus ring. Inputs: glass fields, label above, required marked with `*` and `aria-required`, inline error text in coral below the field. Status badges: Live (mint), Ending soon (coral, pulsing dot), Ended (dim), Sealed (violet). Toast: bottom-right stack, glass, auto-dismiss 5 s, `aria-live=polite`. Bell dropdown: glass panel, unread dot, "Mark all as read". Confirm modal for delete/close. Skeleton shimmer for loading. Empty states with one action ("No live auctions right now. Check back soon." / "Add the first item").

## Layouts (ASCII)
Home
```
[ BidGlass   Auctions  My bids        (bell) (avatar v) ]   <- floating pill
 Find your next win                      [search______] 
 [Live][Ending soon][Ended]   category: [All v]
 ┌card────────┐ ┌card────────┐ ┌card────────┐
 │ image      │ │            │ │            │   3 cols desktop, 2 tablet, 1 mobile
 │ title      │ │            │ │            │   card: price, bids count, countdown, badge
 └────────────┘ └────────────┘ └────────────┘
```
Auction detail
```
 ┌──────── image gallery (large) ───────┐ ┌──── Bid Lens ─────────────┐
 │                                      │ │ Current bid   ₹ 12,450     │
 │                                      │ │ Ends in 02:14:09  [badge]  │
 └──────────────────────────────────────┘ │ Your bid [______] *        │
 Description (glass)                       │ [ Place bid ]  Min ₹12,500 │
 Bid history (glass table, live)           └───────────────────────────┘
```
Logged out: Bid Lens shows **Log in to bid** (primary) + "Create account" (secondary).
Admin form: two-column glass form (Title*, Category*, Type*, Start price*, Min increment*, Start time*, End time*, Image URL, Description*) with live preview card at right; buttons **Save item**, Cancel. Currency symbol configurable via `VITE_CURRENCY` (default ₹).
Login: centered glass card over the field; email + password, **Log in**, divider "or", Google button, link to Register.

## Motion & accessibility
Only: slow background drift, Bid Lens price roll + one edge pulse, toast slide-in, modal fade. No scroll-triggered entrances, no hover jiggle on every card (hover = slight brighten only). Respect `prefers-reduced-motion` (stop drift, no roll). Contrast >= 4.5:1 for text; keyboard reachable everything; countdown announced to screen readers only at minute marks and the last 10 s.
Responsive: 375 px minimum; navbar collapses to bottom tab bar on mobile (Auctions, My bids, Alerts, Account).
Copy rules: buttons are verbs ("Place bid", "Save item", "Log out"); errors say what happened + how to fix; success toasts reuse the button verb ("Bid placed", "Item saved").
