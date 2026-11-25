import { useState, useRef, useEffect, useId } from 'react';
import { ShieldCheck, X } from 'lucide-react';
import { userErrorMessage } from '../services/userMessages';

export default function TransactionPinModal({ isOpen, onClose, onSubmit, title, confirmLabel, amountLabel, recipient, errorOptions }) {
  const [pin, setPin] = useState(Array(6).fill(''));
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const inputRefs = useRef([]);
  const dialogRef = useRef(null);
  const titleId = useId();

  useEffect(() => {
    if (isOpen) {
      setPin(Array(6).fill(''));
      setError('');
      setSubmitting(false);
      const previousFocus = document.activeElement;
      inputRefs.current[0]?.focus();
      return () => previousFocus?.focus();
    }
  }, [isOpen]);

  if (!isOpen) return null;

  const handleChange = (val, idx) => {
    if (val !== '' && !/^\d$/.test(val)) return;

    const newPin = [...pin];
    newPin[idx] = val;
    setPin(newPin);

    // Auto-focus next input field
    if (val !== '' && idx < 5) {
      inputRefs.current[idx + 1]?.focus();
    }
  };

  const handleKeyDown = (e, idx) => {
    if (e.key === 'Backspace') {
      if (pin[idx] === '' && idx > 0) {
        const newPin = [...pin];
        newPin[idx - 1] = '';
        setPin(newPin);
        inputRefs.current[idx - 1]?.focus();
      } else {
        const newPin = [...pin];
        newPin[idx] = '';
        setPin(newPin);
      }
    }
  };

  const handlePaste = (e) => {
    e.preventDefault();
    const text = e.clipboardData.getData('text').replace(/\D/g, '').slice(0, 6);
    if (text.length === 6) {
      const chars = text.split('');
      setPin(chars);
      inputRefs.current[5]?.focus();
    }
  };

  const handleConfirm = async (e) => {
    e?.preventDefault();
    const pinStr = pin.join('');
    if (pinStr.length === 6 && !submitting) {
      setSubmitting(true);
      setError('');
      try {
        await onSubmit(pinStr);
      } catch (err) {
        setError(userErrorMessage(err, 'We couldn’t complete this request. Please try again.', {
          payment: true,
          ...errorOptions,
        }));
        setPin(Array(6).fill(''));
        setTimeout(() => inputRefs.current[0]?.focus(), 100);
      } finally {
        setSubmitting(false);
      }
    }
  };

  return (
    <div className="modal-overlay" onClick={() => { if (!submitting) onClose(); }}>
      <div ref={dialogRef} role="dialog" aria-modal="true" aria-labelledby={titleId} className="receipt-card" onClick={(e) => e.stopPropagation()} onKeyDown={(e) => {
        if (e.key === 'Escape' && !submitting) onClose();
        if (e.key !== 'Tab') return;
        const controls = dialogRef.current.querySelectorAll('button:not(:disabled), input:not(:disabled)');
        const first = controls[0];
        const last = controls[controls.length - 1];
        if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last?.focus(); }
        if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first?.focus(); }
      }} style={{ maxWidth: 440, padding: 24 }}>
        <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: -8 }}>
          <button aria-label="Close confirmation" disabled={submitting} onClick={onClose} style={{
            background: 'none', border: 'none', cursor: 'pointer', color: 'var(--text-muted)',
            padding: 4, display: 'flex', alignItems: 'center'
          }}>
            <X size={18} />
          </button>
        </div>
        
        <div style={{ textAlign: 'center', marginBottom: 20 }}>
          <div style={{
            width: 48, height: 48, borderRadius: '50%', background: 'rgba(59, 130, 246, 0.1)',
            color: 'var(--accent-primary)', display: 'flex', alignItems: 'center', justifyContent: 'center',
            margin: '0 auto 12px auto'
          }}>
            <ShieldCheck size={24} />
          </div>
          <h2 id={titleId} style={{ fontSize: '1.05rem', fontWeight: 700, color: 'var(--text-primary)', margin: 0 }}>{title}</h2>
          <p style={{ fontSize: '0.78rem', color: 'var(--text-secondary)', marginTop: 4 }}>Check the details and enter your 6-digit PIN.</p>
        </div>

        {amountLabel && <dl className="review-details">{recipient && <><dt>Recipient</dt><dd>{recipient}</dd></>}<dt>Amount</dt><dd>{amountLabel}</dd></dl>}

        {error && (
          <div role="alert" style={{
            color: 'var(--accent-danger)',
            fontSize: '0.8rem',
            textAlign: 'center',
            marginBottom: 16,
            background: 'rgba(239, 68, 68, 0.05)',
            padding: '8px 12px',
            borderRadius: 'var(--radius-sm)',
            border: '1px solid rgba(239, 68, 68, 0.2)'
          }}>
            {error}
          </div>
        )}

        <form onSubmit={handleConfirm}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(6, minmax(0, 42px))', gap: 'clamp(4px, 2vw, 10px)', justifyContent: 'center', marginBottom: 24 }}>
            {pin.map((digit, idx) => (
              <input
                key={idx}
                disabled={submitting}
                aria-label={`PIN digit ${idx + 1}`} inputMode="numeric" type="password"
                maxLength={1}
                value={digit}
                ref={(el) => (inputRefs.current[idx] = el)}
                onChange={(e) => handleChange(e.target.value, idx)}
                onKeyDown={(e) => handleKeyDown(e, idx)}
                onPaste={idx === 0 ? handlePaste : undefined}
                style={{
                  width: '100%',
                  minWidth: 0,
                  height: 46,
                  textAlign: 'center',
                  fontSize: '1.25rem',
                  fontWeight: 600,
                  borderRadius: 6,
                  border: '1px solid var(--border-default)',
                  background: 'var(--bg-muted)',
                  color: 'var(--text-primary)',
                  outline: 'none',
                  transition: 'border-color 0.15s'
                }}
                className="pin-box"
              />
            ))}
          </div>

          <div style={{ display: 'flex', gap: 12 }}>
            <button type="button" className="btn btn-outline" style={{ flex: 1 }} onClick={onClose} disabled={submitting}>
              Cancel
            </button>
            <button 
              type="submit" 
              className="btn btn-primary" 
              style={{ flex: 1 }} 
              disabled={submitting || pin.join('').length !== 6}
            >
              {submitting ? 'Please wait…' : confirmLabel}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
