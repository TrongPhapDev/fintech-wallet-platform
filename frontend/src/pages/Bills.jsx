import { FieldError, useFormValidation } from '../components/FormValidation';
import EmptyActivity from '../components/EmptyActivity';
import { formatWalletMoney, formatWalletDate } from '../services/walletFormat';
import { useState, useEffect, useRef } from 'react';
import { walletAPI, transactionAPI } from '../services/api';
import { Zap, Droplet, Wifi, Phone, Receipt, CreditCard, AlertTriangle, CheckCircle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import TransactionPinModal from '../components/TransactionPinModal';
import { paymentAttempt } from '../services/paymentAttempt';
import { PIN_SETUP_MESSAGE, userErrorMessage } from '../services/userMessages';
import { transactionDescription } from '../services/transactionStatus';

export default function Bills() {
  const validation = useFormValidation();
  const { user } = useAuth();
  const pendingPayments = useRef(new Map());
  const [wallet, setWallet] = useState(null);
  const [walletMissing, setWalletMissing] = useState(false);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [success, setSuccess] = useState('');
  const [error, setError] = useState('');
  const [showPinModal, setShowPinModal] = useState(false);

  // Form State
  const [selectedType, setSelectedType] = useState('ELECTRICITY');
  const [amount, setAmount] = useState('');
  
  // Recent Bill Payments
  const [recentBills, setRecentBills] = useState([]);

  useEffect(() => {
    fetchData();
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

      const historyRes = await transactionAPI.getHistory(0, 5, { type: 'BILL_PAYMENT' });
      setRecentBills(historyRes.data.content || []);
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t load your wallet. Please try again.'));
    } finally {
      setLoading(false);
    }
  };

  const getBillerName = (type) => {
    switch (type) {
      case 'ELECTRICITY': return 'State Grid Power Corporation';
      case 'WATER': return 'Metropolitan Water District';
      case 'INTERNET': return 'Gigabit Fiber Networks';
      case 'MOBILE': return 'Global Telecom Wireless';
      default: return 'Utility Service Provider';
    }
  };

  const handlePayBill = (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    if (!validation.validate(e)) return;

    const parsedAmount = parseFloat(amount);
    if (isNaN(parsedAmount) || parsedAmount <= 0) {
      setError('Enter an amount greater than zero.');
      return;
    }

    if (wallet && parsedAmount > wallet.balance) {
      validation.setFieldError('bill-amount', 'There isn’t enough money in your wallet. Add money or enter a smaller amount.');
      return;
    }

    if (!user?.hasTransactionPin) {
      setError(PIN_SETUP_MESSAGE);
      return;
    }

    setShowPinModal(true);
  };

  const executePayBill = async (pinCode) => {
    setError('');
    setSuccess('');
    setSubmitting(true);
    const parsedAmount = parseFloat(amount);

    try {
      const payload = { billType: selectedType, amount: parsedAmount };
      const attempt = paymentAttempt(pendingPayments.current, 'bill', payload);
      const res = await transactionAPI.payBill({ ...payload, idempotencyKey: attempt.idempotencyKey }, {
        headers: {
          'X-Transaction-PIN': pinCode
        }
      });
      
      attempt.complete();
      setSuccess(`Demo payment of ${formatCurrency(parsedAmount)} recorded. Reference: ${res.data.transactionRef}`);
      setAmount('');
      
      // Refresh balance and history
      await fetchData();
      setShowPinModal(false); // Close on success!
    } finally {
      setSubmitting(false);
    }
  };

  const handlePinSubmit = async (pinCode) => {
    await executePayBill(pinCode);
  };

  const formatCurrency = (amount, currency = wallet?.currency) => formatWalletMoney(amount, currency);

  const formatDate = formatWalletDate;

  const getBillIcon = (type, size = 20) => {
    switch (type) {
      case 'ELECTRICITY': return <Zap size={size} color="var(--text-secondary)" />;
      case 'WATER': return <Droplet size={size} color="var(--text-secondary)" />;
      case 'INTERNET': return <Wifi size={size} color="var(--text-secondary)" />;
      case 'MOBILE': return <Phone size={size} color="var(--text-secondary)" />;
      default: return <Receipt size={size} />;
    }
  };

  const billTypes = [
    { type: 'ELECTRICITY', label: 'Electricity', icon: 'ELECTRICITY', placeholder: 'e.g. ELEC-992211' },
    { type: 'WATER', label: 'Water', icon: 'WATER', placeholder: 'e.g. WATR-553344' },
    { type: 'INTERNET', label: 'Internet', icon: 'INTERNET', placeholder: 'e.g. NETX-880011' },
    { type: 'MOBILE', label: 'Mobile Postpaid', icon: 'MOBILE', placeholder: 'e.g. MOBI-774433' },
  ];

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

        {/* Balance Banner Skeleton */}
        <div className="skeleton-card" style={{ marginBottom: 24, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <div>
            <div className="skeleton skeleton-text" style={{ width: '100px', height: '14px' }}></div>
            <div className="skeleton skeleton-text-lg" style={{ width: '180px', height: '28px', marginTop: '6px' }}></div>
          </div>
          <div className="skeleton skeleton-text" style={{ width: '220px', height: '16px' }}></div>
        </div>

        {/* Bills Grid Skeleton */}
        <div className="dashboard-grid">
          {/* Bill Selection Skeleton */}
          <div className="skeleton-card" style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: '16px', padding: '24px' }}>
            <div className="skeleton" style={{ height: '100px', borderRadius: '8px' }}></div>
            <div className="skeleton" style={{ height: '100px', borderRadius: '8px' }}></div>
            <div className="skeleton" style={{ height: '100px', borderRadius: '8px' }}></div>
            <div className="skeleton" style={{ height: '100px', borderRadius: '8px' }}></div>
          </div>

          {/* Form Skeleton */}
          <div className="skeleton-card" style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div className="skeleton skeleton-text" style={{ width: '140px', height: '20px' }}></div>
            <div className="skeleton" style={{ width: '100%', height: '38px', borderRadius: '6px' }}></div>
            <div className="skeleton" style={{ width: '100%', height: '38px', borderRadius: '6px' }}></div>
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
          Create your wallet from Overview before trying a bill payment.
        </p>
      </div>
    );
  }

  return (
    <div className="fade-in">
      <div className="page-header">
        <div>
          <h1 className="page-title">Pay bills</h1>
          <p className="page-subtitle">Practice paying a bill. The amount is taken from your wallet balance, and no money is sent to a provider.</p>
        </div>
      </div>

      {/* Wallet Balance Banner */}
      <div className="glass-card workspace-balance" style={{ marginBottom: 24, padding: '20px 24px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12 }}>
          <div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', textTransform: 'uppercase', letterSpacing: '0.5px', marginBottom: 4 }}>
              Available balance
            </div>
            <div style={{ fontSize: '1.5rem', fontWeight: 700, color: 'var(--text-primary)' }}>
              {formatCurrency(wallet.balance)}
            </div>
          </div>
          <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>
            Wallet number: <span style={{ color: 'var(--text-primary)', fontFamily: 'monospace', fontWeight: 600 }}>{wallet.walletNumber}</span>
          </div>
        </div>
      </div>

      {success && <div className="alert alert-success"><CheckCircle size={16} /> {success}</div>}
      {error && <div className="alert alert-error" role="alert"><AlertTriangle size={16} /> {error}</div>}

      <div className="dashboard-grid">
        {/* Left Card: Pay Bill Form */}
        <div className="glass-card" style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <h3 style={{ fontSize: '0.95rem', fontWeight: 600 }}>Payment details</h3>
          
          {/* Billers Picker */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)', gap: 10, margin: '8px 0' }}>
            {billTypes.map((item) => (
              <button
                key={item.type}
                type="button"
                className="bill-choice"
                aria-pressed={selectedType === item.type}
                onClick={() => {
                  setSelectedType(item.type);
                  setError('');
                  setSuccess('');
                }}
              >
                {getBillIcon(item.icon, 22)}
                <span>{item.label}</span>
              </button>
            ))}
          </div>

          <form noValidate onSubmit={handlePayBill} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <div className="form-group" style={{ marginBottom: 8 }}>
              <label className="form-label" htmlFor="bill-biller">Service provider</label>
              <input
                id="bill-biller"
                type="text"
                className="form-input"
                value={getBillerName(selectedType)}
                disabled
                style={{ background: 'var(--bg-muted)', color: 'var(--text-secondary)' }}
              />
            </div>

            <div className="form-group" style={{ marginBottom: 12 }}>
              <label className="form-label" htmlFor="bill-amount">Amount (USD)</label>
              <input
                id="bill-amount"
                type="number"
                className="form-input"
                placeholder="0.00"
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
                min="0.01"
                step="0.01"
                required
                {...validation.field('bill-amount')}
              />
              <FieldError id="bill-amount" message={validation.errors['bill-amount']} />
            </div>

            <button
              type="submit"
              className="btn btn-full btn-primary"
              disabled={submitting}
              style={{ height: '40px', marginTop: 4 }}
            >
              {submitting ? (
                <><span className="spinner"></span> Please wait…</>
              ) : (
                'Review payment'
              )}
            </button>
          </form>
        </div>

        {/* Right Card: Utility Overview & Recent Payments */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
          {/* Recent Bill Payments Table */}
          <div className="table-container" style={{ margin: 0 }}>
            <div className="table-header">
              <h3 className="table-title">Recent bill payments</h3>
            </div>

            {recentBills.length === 0 ? (
              <EmptyActivity title="No bill payments yet" description="Your bill payments will appear here." />
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Type</th>
                    <th>Ref / Date</th>
                    <th style={{ textAlign: 'right' }}>Amount</th>
                  </tr>
                </thead>
                <tbody>
                  {recentBills.map((txn) => (
                    <tr key={txn.id}>
                      <td>
                        <span className="bill-activity-type">
                          {getBillIcon(txn.description?.split(' ')[0] || 'UTILITY', 14)}
                          <span>{transactionDescription(txn) || 'Bill payment'}</span>
                        </span>
                      </td>
                      <td>
                        <div style={{ fontFamily: 'monospace', fontSize: '0.75rem', color: 'var(--text-secondary)' }}>
                          {txn.transactionRef}
                        </div>
                        <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>
                          {formatDate(txn.createdAt)}
                        </div>
                      </td>
                      <td style={{ fontWeight: 600, textAlign: 'right', color: 'var(--accent-danger)' }}>
                        -{formatCurrency(txn.amount, txn.currency)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </div>
      </div>

      {/* PIN confirmation */}
      <TransactionPinModal
        title="Confirm demo payment"
        confirmLabel="Record demo payment"
        isOpen={showPinModal}
        amountLabel={formatCurrency(Number(amount))}
        recipient={getBillerName(selectedType)}
        onClose={() => setShowPinModal(false)}
        onSubmit={handlePinSubmit}
        submitting={submitting}
      />
    </div>
  );
}
