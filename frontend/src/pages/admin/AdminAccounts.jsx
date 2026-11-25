import { useEffect, useRef, useState } from 'react';
import { ChevronDown, Eye, ShieldAlert, X } from 'lucide-react';
import EmptyActivity from '../../components/EmptyActivity';
import Pagination from '../../components/Pagination';
import { adminAPI } from '../../services/api';
import AdminPage from './AdminPage';
import { formatDate } from './adminFormat';
import useAccountStatus from './useAccountStatus';

export default function AdminAccounts() {
  const [users, setUsers] = useState([]);
  const [usersLoading, setUsersLoading] = useState(true);
  const [usersError, setUsersError] = useState(false);
  const [userTotal, setUserTotal] = useState(null);
  const userRequest = useRef(0);
  const [userPage, setUserPage] = useState(0);
  const [userTotalPages, setUserTotalPages] = useState(0);
  const [selectedUser, setSelectedUser] = useState(null);
  const userDetailsTrigger = useRef(null);
  const closeUserDetails = () => {
    setSelectedUser(null);
    userDetailsTrigger.current?.focus({ preventScroll: true });
  };
  const [userSearch, setUserSearch] = useState('');
  const [userRoleFilter, setUserRoleFilter] = useState(''); // '', 'ADMIN', 'USER'
  const [userStatusFilter, setUserStatusFilter] = useState(''); // '', 'true', 'false'
  const { actionLoading, toggleAccount } = useAccountStatus();

  const handleToggleStatus = async (userId) => {
    const updatedUser = await toggleAccount(userId);
    if (!updatedUser) return;
    setSelectedUser(current => current?.id === userId ? updatedUser : current);
    await fetchUsers();
  };

  useEffect(() => {
    setUsersLoading(true);
    setUsersError(false);
    const timer = setTimeout(fetchUsers, 250);
    return () => {
      clearTimeout(timer);
      userRequest.current++;
    };
  }, [userPage, userSearch, userRoleFilter, userStatusFilter]);

  const fetchUsers = async () => {
    const request = ++userRequest.current;
    setUsersLoading(true);
    setUsersError(false);
    try {
      const res = await adminAPI.getUsers(userPage, 10, userSearch, userRoleFilter, userStatusFilter, { background: true });
      if (request !== userRequest.current) return;
      const { content = [], totalPages = 0, totalElements } = res.data;
      setUsers(content);
      setUserTotalPages(totalPages);
      setUserTotal(totalElements ?? (totalPages <= 1 ? content.length : null));
    } catch {
      if (request === userRequest.current) setUsersError(true);
    } finally {
      if (request === userRequest.current) setUsersLoading(false);
    }
  };

  return (
    <AdminPage title="Accounts" description="Find accounts, review their details and manage access.">
      <section className="table-container" aria-label="User accounts">
        <div className="admin-filters">
            <label>
              <span className="form-label">Search accounts</span>
              <input
                type="search"
                className="form-input"
                placeholder="Name, email or phone"
                value={userSearch}
                onChange={(e) => { setUserPage(0); setUserSearch(e.target.value); }}
              />
            </label>

            <label>
              <span className="form-label">Role</span>
              <span className="workspace-select">
                <select
                  className="form-input"
                  value={userRoleFilter}
                  onChange={(e) => { setUserPage(0); setUserRoleFilter(e.target.value); }}
                >
                  <option value="">All roles</option>
                  <option value="ADMIN">ADMIN</option>
                  <option value="USER">USER</option>
                </select>
                <ChevronDown size={16} aria-hidden="true" />
              </span>
            </label>

            <label>
              <span className="form-label">Status</span>
              <span className="workspace-select">
                <select
                  className="form-input"
                  value={userStatusFilter}
                  onChange={(e) => { setUserPage(0); setUserStatusFilter(e.target.value); }}
                >
                  <option value="">All statuses</option>
                  <option value="true">Active</option>
                  <option value="false">Suspended</option>
                </select>
                <ChevronDown size={16} aria-hidden="true" />
              </span>
            </label>

            {/* Clear filters button */}
            {(userSearch || userRoleFilter || userStatusFilter) && (
              <button
                type="button"
                className="btn btn-outline"
                onClick={() => {
                  setUserPage(0);
                  setUserSearch('');
                  setUserRoleFilter('');
                  setUserStatusFilter('');
                }}
              >
                <X size={12} />
                Clear filters
              </button>
            )}
        </div>
        <div role="status" className="admin-results-status">
          {usersLoading ? 'Loading accounts…' : !usersError && userTotal != null
            ? `${userTotal.toLocaleString('en-US')} matching ${userTotal === 1 ? 'account' : 'accounts'}` : ''}
        </div>
        {usersError ? (
          <EmptyActivity title="Could not load accounts">
            <button className="btn btn-outline" type="button" onClick={fetchUsers}>Try again</button>
          </EmptyActivity>
        ) : <div aria-busy={usersLoading} className="admin-table-scroll" tabIndex={0} role="region" aria-label="User directory table">
        <table className="admin-users-table">
          <thead>
            <tr>
              <th>Account</th>
              <th>Role</th>
              <th>Status</th>
              <th>Registered Date</th>
              <th className="admin-user-actions-cell">Actions</th>
            </tr>
          </thead>
          <tbody>
            {users.length === 0 ? (
              <tr>
                <td colSpan={5}>{!usersLoading && <EmptyActivity title="No users found" description="Try adjusting your search or filters." />}</td>
              </tr>
            ) : (
              users.map((u) => (
                <tr key={u.id}>
                  <td className="admin-account-name">
                    <strong>{u.fullName}</strong>
                    <span>{u.email} · #{u.id}</span>
                  </td>
                  <td>
                    <span className={`badge ${u.role === 'ADMIN' ? 'badge-primary' : 'badge-info'}`}>
                      {u.role === 'ADMIN' ? 'Admin' : 'Customer'}
                    </span>
                  </td>
                  <td>
                    <span className={`badge ${u.isActive ? 'badge-success' : 'badge-danger'}`}>
                      {u.isActive ? 'Active' : 'Suspended'}
                    </span>
                  </td>
                  <td>{formatDate(u.createdAt)}</td>
                  <td className="admin-user-actions-cell">
                    <button
                      type="button"
                      className="btn btn-outline admin-user-details-btn"
                      aria-label={`View details for ${u.fullName}`}
                      title="View account details"
                      onClick={(event) => {
                        userDetailsTrigger.current = event.currentTarget;
                        setSelectedUser(u);
                      }}
                    >
                      <Eye size={16} aria-hidden="true" />
                    </button>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
        </div>}
        <Pagination page={userPage} totalPages={userTotalPages} onPageChange={setUserPage} busy={usersLoading || usersError} />
      </section>
      {selectedUser && (
        <div className="modal-overlay" onClick={closeUserDetails}>
          <div className="receipt-card" role="dialog" aria-modal="true" aria-labelledby="admin-user-details-title" onClick={(e) => e.stopPropagation()} onKeyDown={(event) => {
            if (event.key === 'Escape') closeUserDetails();
            if (event.key !== 'Tab') return;
            const controls = event.currentTarget.querySelectorAll('button:not(:disabled)');
            const first = controls[0];
            const last = controls[controls.length - 1];
            if (event.shiftKey && document.activeElement === first) {
              event.preventDefault();
              last?.focus();
            } else if (!event.shiftKey && document.activeElement === last) {
              event.preventDefault();
              first?.focus();
            }
          }} style={{ maxWidth: 480 }}>
            {/* Header */}
            <div className="receipt-header" style={{ paddingBottom: 16, borderBottom: '1px solid var(--border-default)' }}>
              <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: -8 }}>
                <button type="button" autoFocus aria-label="Close account details" onClick={closeUserDetails} style={{
                  background: 'none', border: 'none', cursor: 'pointer', color: 'var(--text-muted)',
                  padding: 4, display: 'flex', alignItems: 'center'
                }}>
                  <X size={18} />
                </button>
              </div>
              <div className="avatar-placeholder" style={{
                width: 56, height: 56, borderRadius: '50%', background: 'rgba(59, 130, 246, 0.1)',
                color: 'var(--accent-primary)', display: 'flex', alignItems: 'center', justifyContent: 'center',
                fontSize: '1.5rem', fontWeight: 700, margin: '0 auto 12px auto'
              }}>
                {selectedUser.fullName?.charAt(0).toUpperCase()}
              </div>
              <h2 id="admin-user-details-title" style={{ fontSize: '1.15rem', color: 'var(--text-primary)', fontWeight: 600 }}>
                {selectedUser.fullName}
              </h2>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: 2 }}>
                {selectedUser.email}
              </div>
              <span className={`badge ${selectedUser.isActive ? 'badge-success' : 'badge-danger'}`} style={{ marginTop: 10 }}>
                {selectedUser.isActive ? 'Active Account' : 'Suspended Account'}
              </span>
            </div>

            {/* Body */}
            <div className="receipt-body" style={{ padding: '20px 24px' }}>
              <div className="receipt-row" style={{ display: 'flex', justifyContent: 'space-between', padding: '8px 0', borderBottom: '1px solid var(--border-default)' }}>
                <span className="receipt-label" style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>User ID</span>
                <span className="receipt-value" style={{ fontWeight: 500, fontSize: '0.85rem' }}>#{selectedUser.id}</span>
              </div>
              <div className="receipt-row" style={{ display: 'flex', justifyContent: 'space-between', padding: '8px 0', borderBottom: '1px solid var(--border-default)' }}>
                <span className="receipt-label" style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Phone Number</span>
                <span className="receipt-value" style={{ fontWeight: 500, fontSize: '0.85rem' }}>{selectedUser.phone || '—'}</span>
              </div>
              <div className="receipt-row" style={{ display: 'flex', justifyContent: 'space-between', padding: '8px 0', borderBottom: '1px solid var(--border-default)' }}>
                <span className="receipt-label" style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Access Level</span>
                <span className="receipt-value" style={{ fontWeight: 500, fontSize: '0.85rem' }}>
                  <span className={`badge ${selectedUser.role === 'ADMIN' ? 'badge-primary' : 'badge-info'}`}>
                    {selectedUser.role === 'ADMIN' ? 'Admin' : 'Customer'}
                  </span>
                </span>
              </div>
              <div className="receipt-row" style={{ display: 'flex', justifyContent: 'space-between', padding: '8px 0', borderBottom: '1px solid var(--border-default)' }}>
                <span className="receipt-label" style={{ color: 'var(--text-secondary)', fontSize: '0.85rem' }}>Registered At</span>
                <span className="receipt-value" style={{ fontWeight: 500, fontSize: '0.85rem' }}>{formatDate(selectedUser.createdAt)}</span>
              </div>

              {/* Actions block inside details modal */}
              <div style={{ marginTop: 24, padding: 16, borderRadius: 'var(--radius-md)', background: 'var(--bg-muted)', border: '1px solid var(--border-default)' }}>
                <h4 style={{ fontSize: '0.85rem', fontWeight: 600, marginBottom: 8, display: 'flex', alignItems: 'center', gap: 6, color: 'var(--text-primary)' }}>
                  <ShieldAlert size={14} color={selectedUser.isActive ? 'var(--text-withdrawal)' : 'var(--text-deposit)'} />
                  Account Security Control
                </h4>
                <p style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', marginBottom: 12, lineHeight: 1.4 }}>
                  {selectedUser.isActive
                    ? 'Suspending this user will immediately revoke active JWT sessions, disabling login access and transaction capabilities.'
                    : 'Activating this user will restore their privileges, allowing login access and financial operations.'
                  }
                </p>
                <button
                  className={`btn ${selectedUser.isActive ? 'btn-danger' : 'btn-success'} btn-sm`}
                  onClick={() => handleToggleStatus(selectedUser.id)}
                  disabled={actionLoading}
                  style={{ width: '100%', justifyContent: 'center' }}
                >
                  {actionLoading ? 'Updating...' : (selectedUser.isActive ? 'Suspend User' : 'Activate User')}
                </button>
              </div>
            </div>

            {/* Footer */}
            <div style={{ padding: '12px 24px 20px 24px', display: 'flex', gap: 8, justifyContent: 'flex-end', borderTop: '1px solid var(--border-default)' }}>
              <button type="button" className="btn btn-outline btn-sm" onClick={closeUserDetails}>
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </AdminPage>
  );
}
