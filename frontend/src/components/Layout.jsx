import SiteFooter from './SiteFooter';
import { useState, useEffect } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { walletAPI, transactionAPI } from '../services/api';
import { useToast } from './Toast';
import { transactionDescription, transactionStatus, transactionType } from '../services/transactionStatus';
import { getWalletNotification, localizeSavedNotifications } from '../services/walletNotifications';
import { formatWalletDate, hasTimeZone } from '../services/walletFormat';
import { 
  LayoutDashboard, 
  ArrowRightLeft, 
  History as HistoryIcon, 
  ShieldAlert, 
  LogOut, 
  Wallet, 
  Receipt, 
  PiggyBank, 
  Settings as SettingsIcon, 
  Bell, 
  Check, 
  Copy, 
  X,
  ArrowDownLeft,
  ArrowUpRight,
  Sun,
  Moon,
  Printer
} from 'lucide-react';

export default function Layout() {
  const { user, logout, isAdmin } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();

  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [showNotifications, setShowNotifications] = useState(false);
  const [selectedTxn, setSelectedTxn] = useState(null);
  const [copiedRef, setCopiedRef] = useState(false);

  const [theme, setTheme] = useState(localStorage.getItem('theme') || 'light');

  useEffect(() => {
    if (theme === 'dark') {
      document.documentElement.classList.add('dark');
    } else {
      document.documentElement.classList.remove('dark');
    }
    localStorage.setItem('theme', theme);
  }, [theme]);

  const toggleTheme = () => {
    setTheme(prev => prev === 'light' ? 'dark' : 'light');
  };

  const getInitials = (name) => {
    return name
      ?.split(' ')
      .map((n) => n[0])
      .join('')
      .toUpperCase()
      .slice(0, 2) || '??';
  };

  const formatCurrency = (amount) =>
    new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' }).format(amount);

  const getTypeBadge = (type) => {
    const { badge, label } = transactionType(type);
    return <span className={`badge ${badge}`}>{label}</span>;
  };

  const getTypeIcon = (type) => {
    switch (type) {
      case 'DEPOSIT': return <ArrowDownLeft size={22} />;
      case 'WITHDRAWAL': return <ArrowUpRight size={22} />;
      case 'TRANSFER': return <ArrowRightLeft size={22} />;
      case 'BILL_PAYMENT': return <Receipt size={22} />;
      default: return <ArrowRightLeft size={22} />;
    }
  };

  const getReceiptIconClass = (type) => {
    switch (type) {
      case 'DEPOSIT': return 'receipt-icon-success';
      case 'WITHDRAWAL': return 'receipt-icon-danger';
      case 'BILL_PAYMENT': return 'receipt-icon-danger';
      default: return 'receipt-icon-info';
    }
  };

  useEffect(() => {
    if (!user) return;

    const storageKey = `notifications_${user.email}`;
    let savedNotifications = [];
    try {
      const parsed = JSON.parse(localStorage.getItem(storageKey));
      if (Array.isArray(parsed)) {
        const valid = parsed.filter(notification => typeof notification?.title === 'string');
        savedNotifications = localizeSavedNotifications(valid);
        if (savedNotifications.some((notification, index) => notification !== valid[index])) {
          localStorage.setItem(storageKey, JSON.stringify(savedNotifications));
        }
      }
    } catch (err) {
      console.warn('Could not load saved notifications:', err);
    }
    setNotifications(savedNotifications);
    setUnreadCount(savedNotifications.filter(n => !n.read).length);
    const knownRefs = new Set(savedNotifications.map(notification => notification.id));
    let active = true;

    // Initialize known transactions so we do not spam old entries
    const initTransactions = async () => {
      try {
        const needsTimeRefresh = savedNotifications.some(notification => !hasTimeZone(notification.timestamp));
        const res = await transactionAPI.getHistory(0, needsTimeRefresh ? 50 : 10, {}, { background: true });
        if (!active) return;
        const txns = res.data.content || [];
        txns.forEach(t => knownRefs.add(t.transactionRef));
        if (needsTimeRefresh) {
          const transactions = new Map(txns.map(t => [t.transactionRef, t]));
          setNotifications(prev => {
            const updated = prev.map(notification => {
              if (hasTimeZone(notification.timestamp)) return notification;
              const txn = transactions.get(notification.id);
              return hasTimeZone(txn?.createdAt)
                ? { ...notification, timestamp: txn.createdAt, txn }
                : notification;
            });
            if (updated.every((notification, index) => notification === prev[index])) return prev;
            localStorage.setItem(storageKey, JSON.stringify(updated));
            return updated;
          });
        }
      } catch (err) {
        console.error('Failed to initialize transactions history:', err);
      }
    };
    initTransactions();

    // Set polling interval (10 seconds)
    const pollInterval = setInterval(async () => {
      try {
        const res = await transactionAPI.getHistory(0, 10, {}, { background: true });
        const txns = res.data.content || [];
        let newNotificationsAdded = false;

        let myWalletNumber = '';
        try {
          const walletRes = await walletAPI.getMyWallet({ background: true });
          myWalletNumber = walletRes.data.walletNumber;
        } catch (e) {}
        if (!active) return;

        const reversedTxns = [...txns].reverse();
        const newNotifs = [];

        reversedTxns.forEach(t => {
          if (!knownRefs.has(t.transactionRef)) {
            knownRefs.add(t.transactionRef);

            const isIncoming = Boolean(myWalletNumber) && t.destinationWalletNumber === myWalletNumber;
            const { title, message } = getWalletNotification(t, isIncoming);

            const notif = {
              id: t.transactionRef,
              title,
              message,
              timestamp: t.createdAt,
              read: false,
              txn: t
            };

            newNotifs.push(notif);
            newNotificationsAdded = true;

            toast.info(`${title}: ${message}`);
          }
        });

        if (newNotificationsAdded) {
          setNotifications(prev => {
            const updated = [...newNotifs.reverse(), ...prev].slice(0, 50);
            localStorage.setItem(storageKey, JSON.stringify(updated));
            setUnreadCount(updated.filter(n => !n.read).length);
            return updated;
          });
        }
      } catch (err) {
        console.error('Error polling notifications:', err);
      }
    }, 10000);

    return () => {
      active = false;
      clearInterval(pollInterval);
    };
  }, [user]);

  const handleMarkAllAsRead = () => {
    setNotifications(prev => {
      const updated = prev.map(n => ({ ...n, read: true }));
      localStorage.setItem(`notifications_${user.email}`, JSON.stringify(updated));
      setUnreadCount(0);
      return updated;
    });
    toast.success('All notifications marked as read.');
  };

  const handleNotificationClick = (n) => {
    setNotifications(prev => {
      const updated = prev.map(item => item.id === n.id ? { ...item, read: true } : item);
      localStorage.setItem(`notifications_${user.email}`, JSON.stringify(updated));
      setUnreadCount(updated.filter(x => !x.read).length);
      return updated;
    });

    if (n.txn) {
      setSelectedTxn(n.txn);
    }
    setShowNotifications(false);
  };

  const handleCopyRef = (text) => {
    navigator.clipboard.writeText(text);
    setCopiedRef(true);
    setTimeout(() => setCopiedRef(false), 2000);
  };

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="app-layout">
      <header className="product-header">
        <div className="site-width product-header-inner">
          <NavLink to="/dashboard" className="site-brand"><span className="wallet-brand-mark"><Wallet size={19} aria-hidden="true" /></span> FintechPay</NavLink>
          <nav className="product-nav" aria-label="Wallet">
            <NavLink to="/dashboard">Overview</NavLink>
            <NavLink to="/transfer">Move money</NavLink>
            <NavLink to="/history">Activity</NavLink>
            <NavLink to="/bills">Pay bills</NavLink>
            <NavLink to="/savings">Savings</NavLink>
          </nav>
          <div className="product-tools">
          <button
            type="button"
            className="header-icon-button"
            onClick={toggleTheme}
            title={theme === 'light' ? 'Switch to dark mode' : 'Switch to light mode'}
          >
            {theme === 'light' ? <Moon size={20} /> : <Sun size={20} />}
          </button>

          {/* Bell Icon & Notification Dropdown */}
          <div style={{ position: 'relative' }}>
            <button
              type="button"
              className="header-icon-button"
              onClick={() => setShowNotifications(!showNotifications)}
              title="Notifications" aria-expanded={showNotifications}
            >
              <Bell size={20} />
              {unreadCount > 0 && (
                <span style={{
                  position: 'absolute',
                  top: '4px',
                  right: '4px',
                  backgroundColor: '#dc2626',
                  color: '#ffffff',
                  fontSize: '0.65rem',
                  fontWeight: 'bold',
                  borderRadius: '10px',
                  padding: '2px 5px',
                  lineHeight: 1,
                  minWidth: '16px',
                  textAlign: 'center'
                }}>
                  {unreadCount}
                </span>
              )}
            </button>

            {showNotifications && (
              <div className="glass-card notification-panel" style={{
                position: 'absolute',
                top: '48px',
                right: 0,
                width: 'min(320px, calc(100vw - 24px))',
                maxHeight: '400px',
                overflowY: 'auto',
                zIndex: 100,
                padding: 0,
                display: 'flex',
                flexDirection: 'column',
                color: 'var(--text-primary)',
                border: '1px solid var(--border-default)'
              }}>
                <div style={{
                  padding: '12px 16px',
                  borderBottom: '1px solid var(--border-default)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  fontWeight: 600,
                  fontSize: '0.85rem'
                }}>
                  <span>Notifications</span>
                  {unreadCount > 0 && (
                    <button
                      onClick={handleMarkAllAsRead}
                      style={{
                        background: 'none',
                        border: 'none',
                        color: 'var(--accent-primary)',
                        cursor: 'pointer',
                        fontSize: '0.75rem',
                        fontWeight: 500
                      }}
                    >
                      Mark all as read
                    </button>
                  )}
                </div>

                <div style={{ display: 'flex', flexDirection: 'column' }}>
                  {notifications.length === 0 ? (
                    <div style={{
                      padding: '24px',
                      color: 'var(--text-muted)',
                      fontSize: '0.8rem',
                      textAlign: 'center'
                    }}>
                      No notifications yet
                    </div>
                  ) : (
                    notifications.map(n => (
                      <div
                        key={n.id}
                        onClick={() => handleNotificationClick(n)}
                        style={{
                          padding: '12px 16px',
                          borderBottom: '1px solid var(--border-default)',
                          cursor: 'pointer',
                          backgroundColor: n.read ? 'transparent' : 'color-mix(in srgb, var(--accent-primary) 7%, transparent)',
                          transition: 'background 0.2s',
                          display: 'flex',
                          flexDirection: 'column',
                          gap: '2px',
                          textAlign: 'left'
                        }}
                      >
                        <div style={{
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'flex-start'
                        }}>
                          <span style={{
                            fontWeight: n.read ? 500 : 700,
                            fontSize: '0.8rem',
                            color: 'var(--text-primary)'
                          }}>
                            {n.title}
                          </span>
                          {!n.read && (
                            <span style={{
                              width: '6px',
                              height: '6px',
                              borderRadius: '50%',
                              backgroundColor: 'var(--accent-primary)',
                              display: 'inline-block'
                            }}></span>
                          )}
                        </div>
                        <p style={{
                          margin: 0,
                          fontSize: '0.75rem',
                          color: 'var(--text-secondary)',
                          lineHeight: '1.25'
                        }}>
                          {n.message}
                        </p>
                        <span style={{
                          fontSize: '0.65rem',
                          color: 'var(--text-muted)',
                          marginTop: '4px'
                        }}>
                          {formatWalletDate(n.timestamp)}
                        </span>
                      </div>
                    ))
                  )}
                </div>
              </div>
            )}
          </div>
            {isAdmin && <NavLink to="/admin" className="admin-shortcut" aria-label="Open admin area" title="Open admin area"><ShieldAlert size={19} /></NavLink>}
            <NavLink to="/settings" className="account-link" aria-label="Account settings" title="Account settings">{getInitials(user?.fullName)}</NavLink>
            <button type="button" className="header-logout" aria-label="Sign out" onClick={handleLogout}><LogOut size={17} aria-hidden="true" /><span>Sign out</span></button>
          </div>
        </div>
      </header>
      <div className="wallet-workspace">

        {/* Content */}
        <main className="main-content">
          <Outlet />
        </main>
      </div>

      <SiteFooter authenticated />
      {/* Transaction Receipt Modal */}
      {selectedTxn && (
        <div className="modal-overlay" onClick={() => setSelectedTxn(null)}>
          <div className="receipt-card" onClick={(e) => e.stopPropagation()}>
            {/* Header */}
            <div className="receipt-header">
              <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: -8 }}>
                <button onClick={() => setSelectedTxn(null)} style={{
                  background: 'none', border: 'none', cursor: 'pointer', color: 'var(--text-muted)',
                  padding: 4, display: 'flex', alignItems: 'center'
                }}>
                  <X size={18} />
                </button>
              </div>
              <div className={`receipt-icon ${getReceiptIconClass(selectedTxn.type)}`}>
                {getTypeIcon(selectedTxn.type)}
              </div>
              <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', fontWeight: 500 }}>
                {transactionType(selectedTxn.type).label}
              </div>
              <div className="receipt-amount" style={{
                color: selectedTxn.type === 'DEPOSIT' ? 'var(--text-deposit)' :
                       (selectedTxn.type === 'WITHDRAWAL' || selectedTxn.type === 'BILL_PAYMENT') ? 'var(--text-withdrawal)' :
                       'var(--text-primary)'
              }}>
                {selectedTxn.type === 'DEPOSIT' ? '+' : '-'}{formatCurrency(selectedTxn.amount)}
              </div>
              <span className={`badge ${transactionStatus(selectedTxn.status).badge}`} style={{ marginTop: 8 }}>
                {transactionStatus(selectedTxn.status).label}
              </span>
            </div>

            {/* Body */}
            <div className="receipt-body">
              <div className="receipt-row">
                <span className="receipt-label">Reference</span>
                <span className="receipt-value" style={{ display: 'flex', alignItems: 'center', gap: 6, fontFamily: 'monospace', fontSize: '0.78rem' }}>
                  {selectedTxn.transactionRef}
                  <button onClick={() => handleCopyRef(selectedTxn.transactionRef)} style={{
                    background: 'none', border: 'none', cursor: 'pointer', color: 'var(--text-muted)',
                    padding: 0, display: 'flex'
                  }}>
                    {copiedRef ? <Check size={13} color="var(--text-deposit)" /> : <Copy size={13} />}
                  </button>
                </span>
              </div>

              <div className="receipt-row">
                <span className="receipt-label">Type</span>
                <span className="receipt-value">{getTypeBadge(selectedTxn.type)}</span>
              </div>

              <div className="receipt-row">
                <span className="receipt-label">Date & Time</span>
                <span className="receipt-value">{formatWalletDate(selectedTxn.createdAt)}</span>
              </div>

              <div className="receipt-row">
                <span className="receipt-label">Currency</span>
                <span className="receipt-value">{selectedTxn.currency || 'USD'}</span>
              </div>

              {selectedTxn.sourceWalletNumber && (
                <div className="receipt-row">
                  <span className="receipt-label">From Wallet</span>
                  <span className="receipt-value" style={{ fontFamily: 'monospace' }}>{selectedTxn.sourceWalletNumber}</span>
                </div>
              )}

              {selectedTxn.destinationWalletNumber && (
                <div className="receipt-row">
                  <span className="receipt-label">To Wallet</span>
                  <span className="receipt-value" style={{ fontFamily: 'monospace' }}>{selectedTxn.destinationWalletNumber}</span>
                </div>
              )}

              {selectedTxn.description && (
                <div className="receipt-row">
                  <span className="receipt-label">Description</span>
                  <span className="receipt-value">{transactionDescription(selectedTxn)}</span>
                </div>
              )}
            </div>

            {/* Footer */}
            <div className="receipt-footer" style={{ display: 'flex', gap: 12 }}>
              <button className="btn btn-outline btn-full btn-sm" onClick={() => window.print()} style={{ display: 'flex', gap: 6, justifyContent: 'center', alignItems: 'center', flex: 1 }}>
                <Printer size={14} />
                Print
              </button>
              <button className="btn btn-primary btn-full btn-sm" onClick={() => setSelectedTxn(null)} style={{ flex: 1 }}>
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
