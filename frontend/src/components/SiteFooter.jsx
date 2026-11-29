import React from 'react';
import { Link } from 'react-router-dom';
export default function SiteFooter() {
  return (
    <footer className="container site-footer">
      <Link to="/" className="site-footer__brand">
        <img src="/brand/bidglass-shield-gavel.png" alt="" aria-hidden="true" />
        <span>BidGlass</span>
      </Link>
      <span>Online auction marketplace</span>
    </footer>
  );
}