import React, { useEffect, useState } from 'react';
import { api } from '../../api/client';

export default function Users() {
  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    api
      .get('/api/admin/users')
      .then((u) => setUsers(u || []))
      .finally(() => setLoading(false));
  }, []);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-header__title">Users</h1>
          <p className="page-header__sub">Registered bidders and administrators.</p>
        </div>
      </div>

      {loading ? (
        <div className="skeleton" style={{ height: 220 }} />
      ) : (
        <div className="glass" style={{ padding: 12 }}>
          <div className="table-scroll">
            <table className="glass-table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Name</th>
                  <th>Email</th>
                  <th>Role</th>
                </tr>
              </thead>
              <tbody>
                {users.map((u) => (
                  <tr key={u.id}>
                    <td className="tabular-nums">{u.id}</td>
                    <td>{u.name}</td>
                    <td style={{ color: 'var(--text-dim)' }}>{u.email}</td>
                    <td>
                      <span className={`badge ${u.role === 'ADMIN' ? 'badge--sealed' : 'badge--live'}`}>
                        {u.role}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
