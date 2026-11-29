/**
 * GlassFilters.jsx
 * ─────────────────────────────────────────────────────────
 * Hidden SVG filter definitions for the BidGlass liquid-glass design system.
 * Render once in App.jsx so every component can reference the filters via
 *   filter="url(#lens)"  or  filter="url(#noise)"
 */

import React from "react";

export default function GlassFilters() {
  return (
    <svg
      width="0"
      height="0"
      style={{ position: "absolute" }}
      aria-hidden="true"
    >
      <defs>
        {/* ── Lens distortion ── */}
        <filter id="lens">
          <feTurbulence
            type="fractalNoise"
            baseFrequency="0.012 0.018"
            numOctaves={2}
            seed={7}
            result="n"
          />
          <feDisplacementMap
            in="SourceGraphic"
            in2="n"
            scale={18}
            xChannelSelector="R"
            yChannelSelector="G"
          />
        </filter>

        {/* ── Subtle background noise texture ── */}
        <filter id="noise">
          <feTurbulence
            type="fractalNoise"
            baseFrequency="0.65"
            numOctaves={3}
            stitchTiles="stitch"
            result="grain"
          />
          <feColorMatrix
            type="saturate"
            values="0"
            in="grain"
            result="mono"
          />
          <feBlend in="SourceGraphic" in2="mono" mode="overlay" />
        </filter>
      </defs>
    </svg>
  );
}
