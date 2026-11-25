import { FieldError, useFormValidation } from '../components/FormValidation';
import { formatWalletMoney } from '../services/walletFormat';
import { userErrorMessage } from '../services/userMessages';
import { useState, useEffect } from 'react';
import { walletAPI, savingsAPI } from '../services/api';
import { PiggyBank, TrendingUp, ArrowDownLeft, ArrowUpRight, Percent, ShieldCheck, AlertTriangle, CheckCircle } from 'lucide-react';

export default function Savings() {
  const validation = useFormValidation();
  const [wallet, setWallet] = useState(null);
  const [walletMissing, setWalletMissing] = useState(false);
  const [savings, setSavings] = useState(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [success, setSuccess] = useState('');
  const [error, setError] = useState('');

  // Action Form State
  const [actionType, setActionType] = useState('deposit'); // 'deposit' or 'withdraw'
  const [amount, setAmount] = useState('');

  useEffect(() => {
    fetchData();

    // Auto-refresh balances every 10 seconds to catch interest compounding in real time
    const intervalId = setInterval(() => {
      silentRefresh();
    }, 10000);

    return () => clearInterval(intervalId);
  }, []);

  const fetchData = async () => {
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

      const savingsRes = await savingsAPI.getSavings();
      setSavings(savingsRes.data);
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t load your savings. Please try again.'));
    } finally {
      setLoading(false);
    }
  };

  const silentRefresh = async () => {
    try {
      const walletRes = await walletAPI.getMyWallet({ background: true }).catch((err) => {
        if (err.response?.status === 404) return null;
        throw err;
      });
      setWalletMissing(!walletRes);
      if (!walletRes) {
        setWallet(null);
        return;
      }
      setWallet(walletRes.data);

      const savingsRes = await savingsAPI.getSavings({ background: true });
      setSavings(savingsRes.data);
    } catch (err) {
      console.error('Silent balance refresh failed', err);
    }
  };

  const handleAction = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    if (!validation.validate(e)) return;

    const parsedAmount = parseFloat(amount);
    if (isNaN(parsedAmount) || parsedAmount <= 0) {
      setError('Enter an amount greater than zero.');
      return;
    }

    if (actionType === 'deposit' && wallet && parsedAmount > wallet.balance) {
      validation.setFieldError('alloc-amount', 'There isn’t enough money in your main wallet. Enter a smaller amount.');
      return;
    }

    if (actionType === 'withdraw' && savings && parsedAmount > savings.balance) {
      validation.setFieldError('alloc-amount', 'There isn’t enough money in your savings. Enter a smaller amount.');
      return;
    }

    setSubmitting(true);
    try {
      if (actionType === 'deposit') {
        const res = await savingsAPI.deposit(parsedAmount);
        setSavings(res.data);
        setSuccess(`Moved ${formatCurrency(parsedAmount)} to your savings.`);
      } else {
        const res = await savingsAPI.withdraw(parsedAmount);
        setSavings(res.data);
        setSuccess(`Moved ${formatCurrency(parsedAmount)} back to your main wallet.`);
      }
      
      setAmount('');
      // Refresh wallet balance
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
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t move your money. Please try again.', {
        payment: true,
        verify: 'Check your wallet and savings balances before trying again.',
        balance: actionType === 'deposit' ? 'There isn’t enough money in your main wallet.' : 'There isn’t enough money in your savings.',
      }));
    } finally {
      setSubmitting(false);
    }
  };

  const formatCurrency = (amount) => formatWalletMoney(amount, wallet?.currency);

  if (loading) {
    return (
      <div className="fade-in">
        {/* Header Skeleton */}
        <div className="page-header" style={{ borderBottom: 'none' }}>
          <div>
            <div className="skeleton skeleton-text-lg" style={{ width: '180px', height: '32px' }}></div>
            <div className="skeleton skeleton-text" style={{ width: '320px', height: '16px', marginTop: '8px' }}></div>
          </div>
        </div>

        {/* Savings Grid Skeleton */}
        <div className="dashboard-grid">
          {/* Left Column: Pocket Card Skeleton */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
            <div className="skeleton-card" style={{ height: '200px', display: 'flex', flexDirection: 'column', gap: '16px' }}>
              <div className="skeleton skeleton-text" style={{ width: '120px', height: '16px' }}></div>
              <div className="skeleton skeleton-text-lg" style={{ width: '220px', height: '36px' }}></div>
              <div className="skeleton skeleton-text" style={{ width: '180px', height: '14px', marginTop: 'auto' }}></div>
            </div>
            {/* Interest accrual info skeleton */}
            <div className="skeleton-card" style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
              <div className="skeleton skeleton-text" style={{ width: '140px', height: '16px' }}></div>
              <div className="skeleton skeleton-text" style={{ width: '100%', height: '12px' }}></div>
              <div className="skeleton skeleton-text" style={{ width: '100%', height: '12px' }}></div>
            </div>
          </div>

          {/* Right Column: Savings Forms Skeleton */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
            <div className="skeleton-card" style={{ height: '240px', display: 'flex', flexDirection: 'column', gap: '16px' }}>
              <div className="skeleton skeleton-text" style={{ width: '160px', height: '20px' }}></div>
              <div className="skeleton" style={{ width: '100%', height: '38px', borderRadius: '6px' }}></div>
              <div className="skeleton" style={{ width: '100%', height: '38px', borderRadius: '6px' }}></div>
            </div>
          </div>
        </div>
      </div>
    );
  }

  if (!wallet && !walletMissing) {
    return <section className="glass-card" role="alert">
      <h1 className="page-title">We couldn’t load your wallet</h1>
      <p>{error || 'Reload the page to try again.'}</p>
      <button className="btn btn-outline" onClick={() => window.location.reload()}>Try again</button>
    </section>;
  }

  if (!wallet) {
    return (
      <div className="glass-card" style={{ textAlign: 'center', padding: '50px 20px', margin: '40px auto', maxWidth: 600 }}>
        <h2 style={{ marginBottom: 12, fontWeight: 700, letterSpacing: '-0.5px' }}>Create your wallet first</h2>
        <p style={{ color: 'var(--text-secondary)', marginBottom: 24, fontSize: '0.9rem', lineHeight: 1.6 }}>
          Create your wallet from Overview to start saving.
        </p>
      </div>
    );
  }

  return (
    <div className="fade-in">
      <div className="page-header">
        <div>
          <h1 className="page-title">Savings</h1>
          <p className="page-subtitle">Move money between your main wallet and savings.</p>
        </div>
      </div>

      {success && <div className="alert alert-success"><CheckCircle size={16} /> {success}</div>}
      {error && <div className="alert alert-error" role="alert"><AlertTriangle size={16} /> {error}</div>}

      <div className="dashboard-grid">
        {/* Left Column: Piggy Bank Balance & Growth Rates */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
          <section className="glass-card workspace-balance">
            <h2 className="overview-label">Savings balance</h2>
            <strong className="overview-balance">{savings ? formatCurrency(savings.balance) : '—'}</strong>
            {savings && <p className="page-subtitle">Example interest rate: {savings.interestRate}%</p>}
          </section>
          {/* Primary Wallet Funding details */}
          <div className="glass-card" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>Main wallet balance</div>
              <div style={{ fontSize: '1.25rem', fontWeight: 700, color: 'var(--text-primary)', marginTop: 2 }}>
                {formatCurrency(wallet.balance)}
              </div>
            </div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', textAlign: 'right' }}>
              Wallet number: <span style={{ fontFamily: 'monospace', fontWeight: 600, color: 'var(--text-primary)' }}>{wallet.walletNumber}</span>
            </div>
          </div>
        </div>

        {/* Right Column: Transaction Action Card */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
          <div className="glass-card" style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
            <h3 style={{ fontSize: '0.95rem', fontWeight: 600 }}>Move money</h3>
            
            {/* Toggle Action Tabs */}
            <div style={{ display: 'flex', gap: 8, borderBottom: '1px solid var(--border-default)', paddingBottom: 12 }}>
              <button
                type="button"
                className="btn section-tab btn-sm"
                aria-pressed={actionType === 'deposit'}
                style={{ flex: 1, display: 'flex', gap: 6, justifyContent: 'center' }}
                onClick={() => {
                  setActionType('deposit');
                  setError('');
                  setSuccess('');
                  setAmount('');
                }}
              >
                <ArrowDownLeft size={14} />
                Add to savings
              </button>
              <button
                type="button"
                className="btn section-tab btn-sm"
                aria-pressed={actionType === 'withdraw'}
                style={{ flex: 1, display: 'flex', gap: 6, justifyContent: 'center' }}
                onClick={() => {
                  setActionType('withdraw');
                  setError('');
                  setSuccess('');
                  setAmount('');
                }}
              >
                <ArrowUpRight size={14} />
                Withdraw
              </button>
            </div>

            <form noValidate onSubmit={handleAction} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <dl className="review-details savings-route">
                <dt>From</dt><dd>{actionType === 'deposit' ? 'Main wallet' : 'Savings'}</dd>
                <dt>To</dt><dd>{actionType === 'deposit' ? 'Savings' : 'Main wallet'}</dd>
              </dl>
              <div className="form-group" style={{ marginBottom: 12 }}>
                <label className="form-label" htmlFor="alloc-amount">Amount (USD)</label>
                <input
                  id="alloc-amount"
                  type="number"
                  className="form-input"
                  placeholder="0.00"
                  value={amount}
                  onChange={(e) => setAmount(e.target.value)}
                  min="0.01"
                  step="0.01"
                  required
                  {...validation.field('alloc-amount')}
                />
                <FieldError id="alloc-amount" message={validation.errors['alloc-amount']} />
              </div>

              <button
                type="submit"
                className="btn btn-full btn-primary"
                disabled={submitting}
                style={{ height: '40px', marginTop: 4 }}
              >
                {submitting ? (
                  <><span className="spinner"></span> Moving money…</>
                ) : (
                  actionType === 'deposit' ? 'Move to savings' : 'Move to main wallet'
                )}
              </button>
            </form>
          </div>

        </div>
      </div>
    </div>
  );
}
