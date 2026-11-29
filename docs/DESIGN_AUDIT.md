# BidGlass design audit

Baseline: live isolated demo at 375, 768, and 1280 px for visitor, bidder, and admin roles (75 captures). Frontend baseline: 22/22 tests pass; Vite production build succeeds.

## Priorities
1. **Home hierarchy:** the “Ending soon” feature can be empty while listings are live below, creating a large low-value block. Lead with marketplace value and browsing; show a feature only when useful.
2. **375 px layout:** the fixed bottom bar overlays the first auction card; category chips run beyond the viewport. Reserve safe bottom space and make filter overflow intentional and scrollable.
3. **Glass overuse:** keep blur on floating navbar, bid panel, modal, toast, and notification popover. Use opaque surfaces for cards, tables, forms, and long content.
4. **Scan hierarchy:** standardize spacing and type scale; make title, price, remaining time, and bid count easy to scan; align admin table/form labels and actions.
5. **States and controls:** compact empty/loading/error states; consistent SVG icons, visible focus, and 44 px tap targets.
6. **Capture fixture:** ID 1 is not in the running seed data; final detail/payment/edit baselines use seeded ID 74. Earlier invalid-ID captures are replaced.

This phase changes no application behavior or source.
