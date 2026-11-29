# Demo Auction Image Review

Every seeded demo auction in `reference/seed/auctions.json` was visually inspected against its local image in `frontend/public/auction-images/`. Every `AuctionPhoto` element renders `alt={auction.title}` matching the listed item name.

| Auction | Category | Image filename | Match verified | Loads correctly |
|---|---|---|---|---|
| Apple iPhone 15 Pro Max 256GB – Natural Titanium | Electronics | `iphone15-titanium-1.jpg` | Yes — studio photo of Natural Titanium triple-camera iPhone | Yes |
| Wireless Over-Ear ANC Headphones – Space Gray | Electronics | `wireless-anc-headphones-1.jpg` | Yes — studio photo of Space Gray wireless over-ear headphones on stand | Yes |
| Samsung Galaxy Tab S9 FE 128GB Wi-Fi – Mint | Gadgets | `tab-s9-fe-mint-1.jpg` | Yes — studio photo of Mint tablet with matching stylus | Yes |
| 75% Hot-Swappable Mechanical Keyboard | Gadgets | `hot-swappable-mechanical-keyboard-1.jpg` | Yes — studio photo of 75% mechanical keyboard with coiled cable & rotary knob | Yes |
| Vintage 35mm Rangefinder Film Camera (50mm f/2) | Collectibles | `vintage-35mm-film-camera-1.jpg` | Yes — studio photo of silver/black 35mm rangefinder camera with 50mm f/2 lens | Yes |
| Misty Terrace Landscape Oil Painting (Framed) | Art | `landscape-oil-painting-1.png` | Yes — generated image of framed misty terraced-hillside oil painting | Yes |
| Antique Six-Volume Clothbound Anthology (Vols. I–VI) | Books | `antique-hardcover-book-set-1.png` | Yes — generated studio image of six navy and burgundy clothbound volumes | Yes |
| Classic European Hardcover Comic Album Set | Books | `tintin-collection-1.jpg` | Yes — studio photo of stacked Tintin & Franco-Belgian hardcover comic albums | Yes |
| Classic Silver-Dial Analog Wristwatch | Fashion | `classic-analog-wristwatch-1.jpg` | Yes — studio photo of silver sunburst dress watch on brown leather strap | Yes |
| Banarasi Silk Saree – Handwoven Kadwa Jangla | Fashion | `banarasi-kadwa-1.jpg` | Yes — studio photo of deep maroon silk saree with gold zari motifs | Yes |
| Stainless-Steel Single-Boiler Espresso Machine | Home | `home-espresso-machine-1.jpg` | Yes — studio photo of brushed stainless-steel espresso machine & tamper | Yes |
| Handwoven Geometric Wool Dhurrie Rug | Home | `handwoven-wool-rug-1.jpg` | Yes — studio photo of charcoal, ochre, and ivory flat-weave wool rug | Yes |

## Notes
- Listings are fictional demonstration items for a college-project prototype (no authentic provenance claims). The landscape painting and six-volume book-set images are synthetic AI-generated illustrations, not photographs of actual lots.
- Mismatched stock/text-card placeholder files from earlier drafts were removed from the seed catalog (`auctions-extra.json` cleared to `[]`) and `frontend/src/auctionPhotos.js` (`PHOTO_SLOTS`) preserves each seeded asset extension and points each lot to its matching slot-1 file (JPG photographs, PNG synthetic artwork/book illustration).
- `fallback-electronics.svg` was added alongside the existing category fallback SVGs under `frontend/public/auction-images/fallbacks/`.
