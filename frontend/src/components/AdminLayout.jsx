import { Activity, CreditCard, LogOut, ShieldCheck, ShieldAlert, UserRound, Users } from 'lucide-react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

const sections = [
  { to: '/admin', label: 'Overview', icon: Activity },
  { to: '/admin/users', label: 'Accounts', icon: Users },
  { to: '/admin/transactions', label: 'Money activity', icon: CreditCard },
  { to: '/admin/suspicious', label: 'Activity to review', icon: ShieldAlert },
];

export default function AdminLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="admin-shell">
      <header className="admin-topbar">
        <Link className="site-brand" to="/admin">
          <span className="wallet-brand-mark"><ShieldCheck size={20} aria-hidden="true" /></span>
          FintechPay <span className="admin-brand-label">Admin</span>
        </Link>
        <div className="admin-session">
          <NavLink to="/admin/settings" className="btn btn-outline admin-account-link" aria-label="My account">
            <UserRound size={17} aria-hidden="true" /><span>My account</span>
          </NavLink>
          <span className="admin-display-name">{user?.fullName}</span>
          <button className="btn btn-outline" type="button" aria-label="Sign out" onClick={handleLogout}>
            <LogOut size={16} aria-hidden="true" /><span>Sign out</span>
          </button>
        </div>
      </header>
      <aside className="admin-sidebar">
        <nav aria-label="Administration">
          {sections.map(({ to, label, icon: Icon }) => (
            <NavLink end key={to} to={to}><Icon size={18} aria-hidden="true" />{label}</NavLink>
          ))}
        </nav>
      </aside>
      <main className="admin-main" id="admin-content">
        <Outlet />
      </main>
    </div>
  );
}
