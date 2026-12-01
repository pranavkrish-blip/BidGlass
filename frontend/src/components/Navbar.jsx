import React, { useEffect, useRef, useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../hooks/useToast';
import NotificationBell from './NotificationBell';

export default function Navbar() {
  const { user, logout } = useAuth();
  const { addToast } = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef(null);

  useEffect(() => {
    setMenuOpen(false);
  }, [location.pathname, location.search]);

  useEffect(() => {
    if (!menuOpen) return undefined;
    const onPointerDown = (e) => {
      if (menuRef.current && !menuRef.current.contains(e.target)) setMenuOpen(false);
    };
    const onKeyDown = (e) => {
      if (e.key === 'Escape') setMenuOpen(false);
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [menuOpen]);

  const handleLogout = async () => {
    setMenuOpen(false);
    await logout();
    addToast('Logged out.', 'info');
    navigate('/');
  };

  return (
    <>
      <header className="glass navbar">
        <Link to="/" className="navbar__brand">
          <img src="/brand/bidglass-shield-gavel.png" alt="" aria-hidden="true" className="navbar__brand-mark" />
          BidGlass
        </Link>

        <nav className="navbar__links" aria-label="Primary navigation">
          <NavLink
            to="/"
            end
            className={({ isActive }) => `navbar__link${isActive ? ' navbar__link--active' : ''}`}
          >
            Auctions
          </NavLink>
          <NavLink
            to="/watchlist"
            className={({ isActive }) => `navbar__link${isActive ? ' navbar__link--active' : ''}`}
          >
            Watchlist
          </NavLink>
          <NavLink
            to="/leaderboard"
            className={({ isActive }) => `navbar__link${isActive ? ' navbar__link--active' : ''}`}
          >
            Leaderboard
          </NavLink>
          {user?.role === 'USER' && (
            <NavLink
              to="/my-bids"
              className={({ isActive }) => `navbar__link${isActive ? ' navbar__link--active' : ''}`}
            >
              My bids
            </NavLink>
          )}
          {user?.role === 'ADMIN' && (
            <NavLink
              to="/admin"
              className={({ isActive }) => `navbar__link${isActive ? ' navbar__link--active' : ''}`}
            >
              Admin
            </NavLink>
          )}
        </nav>

        <div className="navbar__actions">
          <NotificationBell />

          {user ? (
            <div className="dropdown-menu" ref={menuRef}>
              <button
                type="button"
                className="avatar-chip"
                onClick={() => setMenuOpen((v) => !v)}
                aria-expanded={menuOpen}
              >
                <span className="avatar-circle">
                  {user.avatarUrl ? (
                    <img src={user.avatarUrl} alt={user.name} />
                  ) : (
                    user.name?.charAt(0)?.toUpperCase() || 'U'
                  )}
                </span>
                <span style={{ fontSize: 'var(--text-sm)', maxWidth: 110, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                  {user.name}
                </span>
              </button>

              {menuOpen && (
                <div className="glass glass--strong dropdown-panel">
                  <div style={{ padding: '8px 12px', fontSize: 'var(--text-xs)', color: 'var(--text-dim)' }}>
                    {user.email}
                  </div>
                  {user.role === 'USER' && (
                    <>
                      <Link to="/my-bids" className="admin-nav__link" onClick={() => setMenuOpen(false)}>
                        My bids
                      </Link>
                      <Link to="/notifications" className="admin-nav__link" onClick={() => setMenuOpen(false)}>
                        Notifications
                      </Link>
                    </>
                  )}
                  <Link to="/watchlist" className="admin-nav__link" onClick={() => setMenuOpen(false)}>
                    Watchlist
                  </Link>
                  <Link to="/leaderboard" className="admin-nav__link" onClick={() => setMenuOpen(false)}>
                    Leaderboard
                  </Link>
                  {user.role === 'ADMIN' && (
                    <Link to="/admin" className="admin-nav__link" onClick={() => setMenuOpen(false)}>
                      Admin dashboard
                    </Link>
                  )}
                  <button
                    type="button"
                    className="btn btn--ghost btn--sm"
                    style={{ justifyContent: 'flex-start', color: 'var(--signal-coral)' }}
                    onClick={handleLogout}
                  >
                    Log out
                  </button>
                </div>
              )}
            </div>
          ) : (
            <div className="navbar__auth">
              <Link to="/login" className="btn btn--secondary btn--sm">
                Log in
              </Link>
              <Link to="/register" className="btn btn--primary btn--sm">
                Register
              </Link>
            </div>
          )}
        </div>
      </header>

      <nav className="glass glass--strong mobile-bar" aria-label="Mobile navigation">
        <NavLink
          to="/"
          end
          className={({ isActive }) => `mobile-bar__item${isActive ? ' mobile-bar__item--active' : ''}`}
        >
          Auctions
        </NavLink>
        <NavLink
          to="/watchlist"
          className={({ isActive }) => `mobile-bar__item${isActive ? ' mobile-bar__item--active' : ''}`}
        >
          Watchlist
        </NavLink>
        <NavLink
          to="/leaderboard"
          className={({ isActive }) => `mobile-bar__item${isActive ? ' mobile-bar__item--active' : ''}`}
        >
          Leaderboard
        </NavLink>
        {user?.role === 'USER' && (
          <NavLink
            to="/my-bids"
            className={({ isActive }) => `mobile-bar__item${isActive ? ' mobile-bar__item--active' : ''}`}
          >
            My bids
          </NavLink>
        )}
        {user?.role === 'ADMIN' && (
          <NavLink
            to="/admin"
            className={({ isActive }) => `mobile-bar__item${isActive ? ' mobile-bar__item--active' : ''}`}
          >
            Admin
          </NavLink>
        )}
      </nav>
    </>
  );
}
