import { FieldError, useFormValidation } from '../components/FormValidation';
import { formatWalletMoney } from '../services/walletFormat';
import { useState, useEffect, useRef } from 'react';
import { useSearchParams } from 'react-router-dom';
import { walletAPI, transactionAPI, payOSAPI } from '../services/api';
import { ArrowRightLeft, ArrowDown, ArrowUp, Plus, Copy, Check, AlertTriangle, CheckCircle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import TransactionPinModal from '../components/TransactionPinModal';
import { paymentAttempt, paymentKey } from '../services/paymentAttempt';
import { PIN_SETUP_MESSAGE, userErrorMessage } from '../services/userMessages';

export default function Transfer() {
  const validation = useFormValidation();
  const { user } = useAuth();
  const pendingPayments = useRef(new Map());
  const [activeTab, setActiveTab] = useState('transfer');
  const [wallet, setWallet] = useState(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [success, setSuccess] = useState('');
  const [error, setError] = useState('');
  const [showPinModal, setShowPinModal] = useState(false);
  const [pinAction, setPinAction] = useState(null); // 'transfer' or 'withdraw'

  // Transfer form
  const [destWallet, setDestWallet] = useState('');
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [copied, setCopied] = useState(false);

  // Recipient lookup states
  const [resolvedOwnerName, setResolvedOwnerName] = useState('');
  const [resolvingOwner, setResolvingOwner] = useState(false);
  const [resolveError, setResolveError] = useState('');

  const handleCopy = (text) => {
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  // PayOS Modal State
  const [showPayOSModal, setShowPayOSModal] = useState(false);
  const [checkout, setCheckout] = useState(null);
  const pendingCheckout = useRef(null);
  const [payOSAmount, setPayOSAmount] = useState(0);
  const [simulating, setSimulating] = useState(false);

  const [searchParams] = useSearchParams();
  const toParam = searchParams.get('to');

  useEffect(() => {
    fetchWallet();
  }, []);

  useEffect(() => {
    if (toParam) {
      setDestWallet(toParam);
      setActiveTab('transfer');
    }
  }, [toParam]);

  // Debounced effect to resolve destination wallet owner
  useEffect(() => {
    let active = true;
    setResolvingOwner(false);
    if (!destWallet) {
      setResolvedOwnerName('');
      setResolveError('');
      return;
    }

    const cleaned = destWallet.replace(/\s+/g, '').toUpperCase();
    if (cleaned.length < 5) {
      setResolvedOwnerName('');
      setResolveError('');
      return;
    }

    setResolveError('');
    setResolvedOwnerName('');
    setResolvingOwner(true);

    const delayDebounceFn = setTimeout(async () => {
      try {
        const res = await walletAPI.getByNumber(cleaned, { background: true });
        if (!active) return;
        if (res.data && res.data.ownerFullName) {
          setResolvedOwnerName(res.data.ownerFullName);
          setResolveError('');
        } else {
          setResolveError('We couldn’t find that wallet. Check the wallet number and try again.');
          setResolvedOwnerName('');
        }
      } catch (err) {
        if (!active) return;
        setResolveError(userErrorMessage(err, 'We couldn’t check that wallet. Please try again.', {
          missing: 'We couldn’t find an active wallet with that number. Check the number and try again.',
        }));
        setResolvedOwnerName('');
      } finally {
        if (active) setResolvingOwner(false);
      }
    }, 500);

    return () => {
      active = false;
      clearTimeout(delayDebounceFn);
    };
  }, [destWallet]);

  const fetchWallet = async () => {
    try {
      const res = await walletAPI.getMyWallet();
      setWallet(res.data);
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t load your wallet. Refresh this page to try again.', {
        missing: 'Create your wallet from Overview before moving money.',
      }));
    } finally {
      setLoading(false);
    }
  };

  const handleTransfer = (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    if (!validation.validate(e)) return;

    if (resolvingOwner || !resolvedOwnerName) {
      validation.setFieldError('dest-wallet', 'Check the recipient’s wallet number and try again');
      return;
    }
    if (wallet && Number(amount) > Number(wallet.balance)) {
      validation.setFieldError('amount', 'Enter an amount within your available balance or add money first');
      return;
    }

    if (!user?.hasTransactionPin) {
      setError(PIN_SETUP_MESSAGE);
      return;
    }

    setPinAction('transfer');
    setShowPinModal(true);
  };

  const executeTransfer = async (pinCode) => {
    setError('');
    setSuccess('');
    setSubmitting(true);

    const cleanedDestWallet = destWallet.replace(/\s+/g, '').toUpperCase();

    try {
      const payload = {
        destinationWalletNumber: cleanedDestWallet,
        amount: parseFloat(amount),
        description: description || 'Transfer',
      };
      const attempt = paymentAttempt(pendingPayments.current, 'transfer', payload);
      const res = await transactionAPI.transfer({ ...payload, idempotencyKey: attempt.idempotencyKey }, {
        headers: {
          'X-Transaction-PIN': pinCode
        }
      });
      attempt.complete();
      setSuccess(`Money sent. Reference: ${res.data.transactionRef}`);
      setDestWallet('');
      setAmount('');
      setDescription('');
      fetchWallet(); // Refresh balance
      setShowPinModal(false); // Close on success!
    } finally {
      setSubmitting(false);
    }
  };

  const handleDeposit = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    if (!validation.validate(e)) return;
    setSubmitting(true);

    try {
      const depositAmount = Number(amount);
      if (pendingCheckout.current?.amount !== depositAmount) {
        pendingCheckout.current = { amount: depositAmount, key: paymentKey() };
      }
      const res = await payOSAPI.createPayment({
        amount: depositAmount,
        returnUrl: window.location.origin + '/dashboard?payos=success',
        cancelUrl: window.location.origin + '/dashboard?payos=cancel',
        idempotencyKey: pendingCheckout.current.key
      });
      
      setCheckout(res.data);
      setPayOSAmount(depositAmount);
      pendingCheckout.current = null;
      setShowPayOSModal(true);
      
      setAmount('');
      setDescription('');
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t open the bank payment page. Please try again.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleSimulatePayment = async () => {
    setSimulating(true);
    setError('');
    setSuccess('');
    try {
      await payOSAPI.simulateWebhook(checkout.orderCode);
      setSuccess(`Demo deposit confirmed. Order #${checkout.orderCode}.`);
      setShowPayOSModal(false);
      fetchWallet(); // Update UI balance
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t confirm the demo deposit. Check Activity before trying again.', { payment: true }));
    } finally {
      setSimulating(false);
    }
  };

  const handleWithdraw = (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    if (!validation.validate(e)) return;

    if (!user?.hasTransactionPin) {
      setError(PIN_SETUP_MESSAGE);
      return;
    }

    setPinAction('withdraw');
    setShowPinModal(true);
  };

  const executeWithdraw = async (pinCode) => {
    setError('');
    setSuccess('');
    setSubmitting(true);

    try {
      const payload = {
        amount: parseFloat(amount),
        description: description || 'Withdrawal',
      };
      const attempt = paymentAttempt(pendingPayments.current, 'withdraw', payload);
      const res = await transactionAPI.withdraw({ ...payload, idempotencyKey: attempt.idempotencyKey }, {
        headers: {
          'X-Transaction-PIN': pinCode
        }
      });
      attempt.complete();
      setSuccess(`Money withdrawn. Reference: ${res.data.transactionRef}`);
      setAmount('');
      setDescription('');
      fetchWallet();
      setShowPinModal(false); // Close on success!
    } finally {
      setSubmitting(false);
    }
  };

  const handlePinSubmit = async (pinCode) => {
    if (pinAction === 'transfer') {
      await executeTransfer(pinCode);
    } else if (pinAction === 'withdraw') {
      await executeWithdraw(pinCode);
    }
  };

  const formatCurrency = formatWalletMoney;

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

        {/* Form Skeleton */}
        <div className="skeleton-card" style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* Tabs skeleton */}
          <div style={{ display: 'flex', gap: '12px', borderBottom: '1px solid var(--border-default)', paddingBottom: '12px' }}>
            <div className="skeleton" style={{ width: '100px', height: '32px', borderRadius: '4px' }}></div>
            <div className="skeleton" style={{ width: '100px', height: '32px', borderRadius: '4px' }}></div>
            <div className="skeleton" style={{ width: '100px', height: '32px', borderRadius: '4px' }}></div>
          </div>
          {/* Input skeleton */}
          <div className="skeleton skeleton-text" style={{ width: '140px', height: '16px' }}></div>
          <div className="skeleton" style={{ width: '100%', height: '38px', borderRadius: '6px' }}></div>
          <div className="skeleton" style={{ width: '100%', height: '38px', borderRadius: '6px' }}></div>
        </div>
      </div>
    );
  }

  return (
    <div className="fade-in">
      <div className="page-header">
        <div>
          <h1 className="page-title">Move money</h1>
          <p className="page-subtitle">Send to another wallet, add money or withdraw.</p>
        </div>
      </div>

      {/* Tab Buttons */}
      <div className="section-controls">
        {['transfer', 'deposit', 'withdraw'].map((tab) => (
          <button
            key={tab}
            className="btn section-tab"
            aria-pressed={activeTab === tab}
            onClick={() => { setActiveTab(tab); validation.clearErrors(); setError(''); setSuccess(''); setAmount(''); setDestWallet(''); }}
            id={`tab-${tab}`}
            style={{ display: 'flex', gap: 6, alignItems: 'center' }}
          >
            {tab === 'transfer' ? <ArrowRightLeft size={13} /> : tab === 'deposit' ? <ArrowDown size={13} /> : <ArrowUp size={13} />}
            {tab === 'transfer' ? 'Send money' : tab === 'deposit' ? 'Add money' : 'Withdraw'}
          </button>
        ))}
      </div>

      <div className="transfer-layout">
      {/* Transaction Form Container */}
      <div className="glass-card transfer-card">
        {success && <div className="alert alert-success"><CheckCircle size={16} /> {success}</div>}
        {error && !showPayOSModal && <div className="alert alert-error" role="alert"><AlertTriangle size={16} /> {error}</div>}

        <form noValidate onSubmit={
          activeTab === 'transfer' ? handleTransfer :
            activeTab === 'deposit' ? handleDeposit :
              handleWithdraw
        }>
          {activeTab === 'transfer' && (
            <div className="form-group">
              <label className="form-label" htmlFor="dest-wallet">Recipient wallet number</label>
              <input
                id="dest-wallet"
                type="text"
                className="form-input"
                placeholder="e.g. WLT-A1B2C3D4"
                value={destWallet}
                onChange={(e) => setDestWallet(e.target.value)}
                required
                {...validation.field('dest-wallet')}
              />
              <FieldError id="dest-wallet" message={validation.errors['dest-wallet']} />
              {resolvingOwner && (
                <div style={{
                  fontSize: '0.8rem',
                  color: 'var(--text-secondary)',
                  marginTop: 10,
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8,
                  padding: '8px 12px',
                  backgroundColor: 'var(--bg-muted, rgba(244, 244, 245, 0.5))',
                  border: '1px dashed var(--border-default)',
                  borderRadius: '6px'
                }}>
                  <span className="spinner" style={{ width: 12, height: 12, borderWidth: '2px', display: 'inline-block' }}></span>
                  Checking wallet details...
                </div>
              )}
              {resolvedOwnerName && (
                <div style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 10,
                  marginTop: 10,
                  padding: '10px 14px',
                  borderRadius: '6px',
                  backgroundColor: 'rgba(16, 185, 129, 0.06)',
                  border: '1px solid rgba(16, 185, 129, 0.15)',
                  color: 'var(--accent-success)',
                  fontSize: '0.85rem',
                  fontWeight: 500
                }} className="fade-in">
                  <span style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    width: '24px',
                    height: '24px',
                    borderRadius: '50%',
                    backgroundColor: '#137552',
                    color: '#ffffff',
                    fontSize: '0.75rem',
                    fontWeight: 700,
                    boxShadow: '0 2px 4px rgba(16, 185, 129, 0.2)'
                  }}>
                    {resolvedOwnerName.charAt(0).toUpperCase()}
                  </span>
                  <span>
                    Recipient: <strong style={{ fontWeight: 600 }}>{resolvedOwnerName}</strong>
                  </span>
                </div>
              )}
              {resolveError && (
                <div style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8,
                  marginTop: 10,
                  padding: '10px 14px',
                  borderRadius: '6px',
                  backgroundColor: 'rgba(239, 68, 68, 0.05)',
                  border: '1px solid rgba(239, 68, 68, 0.15)',
                  color: 'var(--accent-danger)',
                  fontSize: '0.82rem',
                  fontWeight: 500
                }} className="fade-in">
                  <AlertTriangle size={14} style={{ flexShrink: 0 }} />
                  <span>{resolveError}</span>
                </div>
              )}
            </div>
          )}

          <div className="form-group">
            <label className="form-label" htmlFor="amount">Amount (USD)</label>
            <input
              id="amount"
              type="number"
              className="form-input"
              placeholder="0.00"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
              min="0.01"
              step="0.01"
              required
              style={{ marginBottom: 12 }}
              {...validation.field('amount')}
            />
            <FieldError id="amount" message={validation.errors['amount']} />
            
            {/* Quick Presets */}
            <div className="amount-presets" role="group" aria-label="Preset amounts">
              {[10, 50, 100, 500].map((preset) => (
                <button
                  type="button"
                  key={preset}
                  className="btn btn-outline btn-sm"
                  onClick={() => setAmount(preset.toString())}
                >
                  {preset}
                </button>
              ))}
            </div>
          </div>

          <div className="form-group">
            <label className="form-label" htmlFor="description">Note (optional)</label>
            <input
              id="description"
              type="text"
              className="form-input"
              placeholder="What is this for?"
              maxLength={500}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </div>

          <button
            type="submit"
            className="btn btn-full btn-primary"
            disabled={submitting || !wallet || (activeTab === 'transfer' && resolvingOwner)}
            id="submit-transaction"
            style={{ marginTop: 12, height: '40px' }}
          >
            {submitting ? (
              <><span className="spinner"></span> Please wait…</>
            ) : (
              <>
                {activeTab === 'transfer' ? 'Review transfer' :
                  activeTab === 'deposit' ? 'Continue to payment' : 'Review withdrawal'}
              </>
            )}
          </button>
        </form>
      </div>

      {/* Balance Summary Banner */}
      {wallet && (
        <div className="glass-card transfer-balance workspace-balance">
          <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-start', gap: 12 }}>
            <div>
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)', textTransform: 'uppercase', letterSpacing: '0.5px', marginBottom: 4 }}>
                Available balance
              </div>
              <div style={{ fontSize: '1.5rem', fontWeight: 700, color: 'var(--text-primary)' }}>
                {formatCurrency(wallet.balance, wallet.currency)}
              </div>
            </div>
            <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', display: 'flex', alignItems: 'center', gap: 6 }}>
              Wallet number: <span style={{ color: 'var(--text-primary)', fontFamily: 'monospace', fontWeight: 600 }}>{wallet.walletNumber}</span>
              <button
                type="button"
                onClick={() => handleCopy(wallet.walletNumber)}
                style={{ background: 'none', border: 'none', cursor: 'pointer', padding: 2, display: 'flex', alignItems: 'center', color: 'var(--text-secondary)' }}
                title="Copy wallet number"
              >
                {copied ? <Check size={13} style={{ color: 'var(--accent-success)' }} /> : <Copy size={13} />}
              </button>
            </div>
          </div>
        </div>
      )}

      </div>
      {/* PayOS Modal Overlay */}
      {showPayOSModal && (
        <div style={{
          position: 'fixed',
          top: 0,
          left: 0,
          right: 0,
          bottom: 0,
          backgroundColor: 'rgba(9, 9, 11, 0.4)',
          
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          zIndex: 1000,
          padding: 16
        }}>
          <div className="glass-card" style={{ maxWidth: 450, width: '100%', display: 'flex', flexDirection: 'column', gap: 16, background: 'var(--bg-card)', boxShadow: 'var(--shadow-lg)' }}>
            <h3 style={{ fontSize: '1.1rem', fontWeight: 700, letterSpacing: '-0.5px', color: 'var(--text-primary)' }}>
              Add money by bank transfer
            </h3>
            
            <p style={{ fontSize: '0.85rem', color: 'var(--text-secondary)', lineHeight: 1.5 }}>
              {checkout.simulated ? 'This is a demo checkout. No bank transfer is needed.'
                : 'Complete your bank transfer in PayOS. Your wallet balance updates when PayOS confirms your payment.'}
            </p>

            <div style={{ padding: '16px', background: 'var(--bg-muted)', border: '1px solid var(--border-default)', borderRadius: 'var(--radius-sm)' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: 8 }}>
                <span>Order number</span>
                <span style={{ fontWeight: 600, color: 'var(--text-primary)', fontFamily: 'monospace' }}>#{checkout.orderCode}</span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem', color: 'var(--text-secondary)', marginBottom: 8 }}>
                <span>Amount (USD):</span>
                <span style={{ fontWeight: 600, color: 'var(--text-primary)' }}>${payOSAmount?.toFixed(2)}</span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem', color: 'var(--text-secondary)' }}>
                <span>Amount (VND):</span>
                <span style={{ fontWeight: 600, color: 'var(--accent-success)' }}>{formatWalletMoney(checkout.amountVnd, 'VND')}</span>
              </div>
            </div>

            {error && <div className="alert alert-error" role="alert"><AlertTriangle size={16} /> {error}</div>}
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {checkout.checkoutUrl && <a
                href={checkout.checkoutUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="btn btn-primary btn-full"
                style={{ height: '40px', textDecoration: 'none', display: 'flex', gap: 6, alignItems: 'center', justifyContent: 'center' }}
              >
                Continue to PayOS
              </a>}
              
              {checkout.simulated && <button
                type="button"
                className="btn btn-outline btn-full"
                disabled={simulating}
                onClick={handleSimulatePayment}
                style={{ height: '40px', borderColor: 'var(--accent-success)', color: 'var(--accent-success)', display: 'flex', gap: 6, alignItems: 'center', justifyContent: 'center' }}
              >
                {simulating ? <span className="spinner"></span> : 'Confirm demo deposit'}
              </button>}
              
              <button
                type="button"
                className="btn btn-outline btn-full"
                onClick={() => setShowPayOSModal(false)}
                style={{ height: '40px' }}
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}

      {/* PIN confirmation */}
      <TransactionPinModal
        title={pinAction === 'withdraw' ? 'Confirm withdrawal' : 'Confirm transfer'}
        confirmLabel={pinAction === 'withdraw' ? 'Withdraw money' : 'Send money'}
        errorOptions={pinAction === 'transfer' ? { missing: 'We couldn’t find the recipient’s wallet. Check the wallet number and try again.' } : undefined}
        isOpen={showPinModal} amountLabel={formatCurrency(Number(amount))} recipient={pinAction === 'transfer' ? [resolvedOwnerName, destWallet].filter(Boolean).join(' · ') : undefined}
        onClose={() => setShowPinModal(false)}
        onSubmit={handlePinSubmit}
        submitting={submitting}
      />
    </div>
  );
}
