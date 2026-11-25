import { userErrorMessage } from '../services/userMessages';
import { formatWalletMoney, formatWalletDate, walletTransactionSign } from '../services/walletFormat';
import { transactionDescription, transactionStatus, transactionType } from '../services/transactionStatus';
import { useState, useEffect } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { walletAPI, transactionAPI, loyaltyAPI } from '../services/api';
import {
  Send,
  Plus,
  Wallet,
  PiggyBank,
  ChevronRight,
  Copy,
  Check,
  X,
  CheckCircle,
  ArrowDownLeft,
  ArrowUpRight,
  ArrowRightLeft,
  Receipt,
  Printer,
  AlertTriangle
} from 'lucide-react';
import EmptyActivity from '../components/EmptyActivity';

const walletActions = [
  { to: '/transfer', label: 'Send money', icon: Send },
  { to: '/bills', label: 'Pay a bill', icon: Receipt },
  { to: '/savings', label: 'Savings', icon: PiggyBank },
];

export default function Dashboard() {
  const [searchParams] = useSearchParams();
  const paymentReturn = searchParams.get('payos');
  const [wallet, setWallet] = useState(null);
  const [walletMissing, setWalletMissing] = useState(false);
  const [transactions, setTransactions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [creating, setCreating] = useState(false);
  const [error, setError] = useState('');
  const [loyaltyPoints, setLoyaltyPoints] = useState(0);

  // Credit Card Interactive State
  const [copiedAddress, setCopiedAddress] = useState(false);
  const [selectedTxn, setSelectedTxn] = useState(null);
  const [copiedRef, setCopiedRef] = useState(false);

  const handleCopyAddress = (text) => {
    navigator.clipboard.writeText(text);
    setCopiedAddress(true);
    setTimeout(() => setCopiedAddress(false), 2000);
  };



  useEffect(() => {
    fetchData();
  }, []);

  const fetchData = async () => {
    setLoading(true);
    setError('');
    try {
      const walletRes = await walletAPI.getMyWallet().catch((err) => {
        if (err.response?.status === 404) return null;
        throw err;
      });
      setWalletMissing(!walletRes);
      if (!walletRes) {
        setWallet(null);
        return;
      }
      setWallet(walletRes.data);

      const historyRes = await transactionAPI.getHistory(0, 5);
      setTransactions(historyRes.data.content || []);

      try {
        const pointsRes = await loyaltyAPI.getPoints();
        setLoyaltyPoints(pointsRes.data.points || 0);
      } catch (pointsErr) {
        console.error('Failed to load loyalty points:', pointsErr);
      }


    } catch (err) {
      setWalletMissing(false);
      setError(userErrorMessage(err, 'We couldn’t load your wallet. Please try again.'));
    } finally {
      setLoading(false);
    }
  };

  const handleCreateWallet = async () => {
    setCreating(true);
    try {
      const res = await walletAPI.create();
      setWallet(res.data);
      setWalletMissing(false);
      setError('');
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t create your wallet. Please try again.'));
    } finally {
      setCreating(false);
    }
  };

  const formatCurrency = formatWalletMoney;

  const formatDate = formatWalletDate;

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

  const handleCopyRef = (text) => {
    navigator.clipboard.writeText(text);
    setCopiedRef(true);
    setTimeout(() => setCopiedRef(false), 2000);
  };



  if (loading) {
    return (
      <div className="fade-in">
        {/* Header Skeleton */}
        <div className="page-header" style={{ borderBottom: 'none' }}>
          <div>
            <div className="skeleton skeleton-text-lg" style={{ width: '220px', height: '32px' }}></div>
            <div className="skeleton skeleton-text" style={{ width: '350px', height: '16px', marginTop: '8px' }}></div>
          </div>
        </div>

        {/* Dashboard Grid Skeleton */}
        <div className="dashboard-grid">
          {/* Left Side: Cards + Chart + Table */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
            {/* Balance Card Skeleton */}
            <div className="skeleton-card" style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
              <div className="skeleton skeleton-text" style={{ width: '120px', height: '16px' }}></div>
              <div className="skeleton skeleton-text-lg" style={{ width: '240px', height: '36px' }}></div>
              <div style={{ display: 'flex', gap: '12px' }}>
                <div className="skeleton" style={{ width: '100px', height: '36px', borderRadius: '6px' }}></div>
                <div className="skeleton" style={{ width: '100px', height: '36px', borderRadius: '6px' }}></div>
              </div>
            </div>

            {/* Performance Chart Skeleton */}
            <div className="skeleton-card" style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
              <div className="skeleton skeleton-text" style={{ width: '160px', height: '20px' }}></div>
              <div className="skeleton" style={{ width: '100%', height: '240px', borderRadius: '8px' }}></div>
            </div>

            {/* Recent activity Table Skeleton */}
            <div className="skeleton-card" style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
              <div className="skeleton skeleton-text" style={{ width: '180px', height: '20px' }}></div>
              <div className="skeleton-row">
                <div className="skeleton-circle"></div>
                <div className="skeleton skeleton-text" style={{ flex: 1 }}></div>
                <div className="skeleton skeleton-text" style={{ width: '80px' }}></div>
              </div>
              <div className="skeleton-row">
                <div className="skeleton-circle"></div>
                <div className="skeleton skeleton-text" style={{ flex: 1 }}></div>
                <div className="skeleton skeleton-text" style={{ width: '80px' }}></div>
              </div>
            </div>
          </div>

          {/* Right Side: Cards */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
            <div className="skeleton-card">
              <div className="skeleton skeleton-text" style={{ width: '100px', height: '16px' }}></div>
              <div className="skeleton skeleton-text-lg" style={{ width: '150px', height: '28px', marginTop: '8px' }}></div>
            </div>
            <div className="skeleton-card">
              <div className="skeleton skeleton-text" style={{ width: '100px', height: '16px' }}></div>
              <div className="skeleton skeleton-text-lg" style={{ width: '150px', height: '28px', marginTop: '8px' }}></div>
            </div>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="fade-in">
      <div className="page-header">
        <div>
          <h1 className="page-title">My wallet</h1>
        </div>
      </div>
      {error && (
        <div className="alert alert-error" role="alert">
          <AlertTriangle size={16} /> {error}
          {!walletMissing && <button className="btn btn-outline" onClick={fetchData}>Try again</button>}
        </div>
      )}
      {paymentReturn === 'success' && (
        <div className="alert payment-return" role="status">
          Your wallet updates once PayOS confirms the deposit. <Link to="/history">View activity</Link>
        </div>
      )}
      {paymentReturn === 'cancel' && (
        <div className="alert payment-return" role="status">
          You returned from checkout. <Link to="/history">Check the deposit status</Link>
        </div>
      )}

      {walletMissing && !wallet ? (
        /* Prompt Wallet Creation */
        <div className="glass-card" style={{ textAlign: 'center', padding: '50px 20px', margin: '40px auto', maxWidth: 600 }}>
          
          <h2 style={{ marginBottom: 12, fontWeight: 700, letterSpacing: '-0.5px' }}>Create your wallet</h2>
          <p style={{ color: 'var(--text-secondary)', marginBottom: 24, fontSize: '0.9rem', lineHeight: 1.6 }}>
            Create a wallet to send and receive money.
          </p>
          <button
            className="btn btn-primary"
            onClick={handleCreateWallet}
            disabled={creating}
            id="create-wallet-btn"
            style={{ display: 'flex', gap: 8, margin: '0 auto' }}
          >
            <Plus size={16} />
            {creating ? 'Creating your wallet…' : 'Create wallet'}
          </button>
        </div>
      ) : wallet && (
        <div className="wallet-home">
          <section className="wallet-home-balance glass-card" aria-labelledby="wallet-balance-title">
            <div>
              <h2 className="overview-label" id="wallet-balance-title">Available balance</h2>
              <strong className="overview-balance">{formatCurrency(wallet.balance, wallet.currency)}</strong>
              <Link className="btn btn-primary" to="/transfer" id="quick-transfer-btn"><Send size={17} /> Send money</Link>
            </div>
            <span className="wallet-balance-icon" aria-hidden="true"><Wallet size={32} /></span>
          </section>

          <aside className="wallet-home-side" aria-label="Wallet tools and details">
            <section className="glass-card wallet-shortcuts">
              <h2>Quick actions</h2>
              <div className="wallet-action-list">
                {walletActions.map(({ to, label, icon: Icon }) => (
                  <Link key={to} to={to}><span><Icon size={21} aria-hidden="true" /></span>{label}</Link>
                ))}
              </div>
            </section>
            <section className="glass-card wallet-detail-card">
              <h2>Wallet details</h2>
              <dl className="wallet-detail-list">
                <dt>Wallet number</dt>
                <dd><button type="button" className="wallet-copy" onClick={() => handleCopyAddress(wallet.walletNumber)} aria-label={copiedAddress ? 'Wallet number copied' : 'Copy wallet number'}>{wallet.walletNumber} {copiedAddress ? <Check size={15} /> : <Copy size={15} />}</button></dd>
                <dt>Status</dt><dd><span className={`badge ${wallet.isActive ? 'badge-success' : 'badge-secondary'}`}>{wallet.isActive ? 'Active' : 'Disabled'}</span></dd>
                <dt>Loyalty points</dt><dd>{loyaltyPoints.toLocaleString('en-US')}</dd>
              </dl>
            </section>
          </aside>

          <section className="glass-card wallet-activity" aria-labelledby="recent-activity-title">
            <div className="wallet-activity-heading">
              <h2 id="recent-activity-title">Recent activity</h2>
              <Link className="btn btn-outline btn-sm" to="/history">View history <ChevronRight size={15} aria-hidden="true" /></Link>
            </div>
            {transactions.length === 0 ? (
              <EmptyActivity title={error ? 'We couldn’t load your activity' : 'No activity yet'}
                description={!error && 'Your payments and transfers will appear here.'} />
            ) : (
              <ul className="wallet-activity-list">
                {transactions.map((txn) => {
                  const status = transactionStatus(txn.status);
                  const sign = walletTransactionSign(txn, wallet.walletNumber);
                  return (
                    <li key={txn.id}>
                      <button type="button" className="wallet-activity-row" onClick={() => setSelectedTxn(txn)}>
                        <span className="wallet-activity-icon" aria-hidden="true">{getTypeIcon(txn.type)}</span>
                        <span className="wallet-activity-details">
                          {getTypeBadge(txn.type)}
                          <span>{txn.transactionRef} <span aria-hidden="true">·</span> {formatDate(txn.createdAt)}</span>
                        </span>
                        <span className="wallet-activity-result">
                          <strong>{sign}{formatCurrency(txn.amount, txn.currency)}</strong>
                          <span className={`badge ${status.badge}`}>{status.label}</span>
                        </span>
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </section>
        </div>
      )}

      {/* Transaction Receipt Modal */}
      {selectedTxn && (
        <div className="modal-overlay" onClick={() => setSelectedTxn(null)}>
          <div className="receipt-card" onClick={(e) => e.stopPropagation()}>
            {/* Header */}
            <div className="receipt-header">
              <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: -8 }}>
                <button type="button" aria-label="Close receipt" onClick={() => setSelectedTxn(null)} style={{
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
                {walletTransactionSign(selectedTxn, wallet.walletNumber)}{formatCurrency(selectedTxn.amount, selectedTxn.currency)}
              </div>
              <span className={`badge ${transactionStatus(selectedTxn.status).badge}`} style={{ marginTop: 8 }}>
                <CheckCircle size={10} style={{ marginRight: 4 }} />{transactionStatus(selectedTxn.status).label}</span>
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
                <span className="receipt-value">{formatDate(selectedTxn.createdAt)}</span>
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
