import React from 'react';
import { NavLink, Outlet } from 'react-router-dom';

const ADMIN_LINKS = [
  { to: '/admin', label: 'Dashboard', end: true },
  { to: '/admin/auctions', label: 'Manage auctions', end: true },
  { to: '/admin/auctions/new', label: 'Add item' },
  { to: '/admin/import', label: 'Import CSV' },
  { to: '/admin/users', label: 'Users' },
  { to: '/admin/lab', label: 'Benchmark lab' },
  { to: '/admin/diagnostics', label: 'JVM diagnostics' },
];

export default function AdminLayout() {
  return (
    <div className="admin-shell">
      <aside className="glass admin-nav" aria-label="Admin navigation">
        {ADMIN_LINKS.map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            end={item.end}
            className={({ isActive }) => `admin-nav__link${isActive ? ' admin-nav__link--active' : ''}`}
          >
            {item.label}
          </NavLink>
        ))}
      </aside>
      <section>
        <Outlet />
      </section>
    </div>
  );
}
