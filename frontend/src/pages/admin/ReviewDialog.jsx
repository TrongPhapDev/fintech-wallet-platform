import { X, ShieldAlert, FileText, Info, Users } from 'lucide-react';
import { transactionType } from '../../services/transactionStatus';
import { formatWalletMoney } from '../../services/walletFormat';
import { formatDate } from './adminFormat';

const getRiskColor = (score) => {
  if (score >= 80) return 'var(--accent-danger)';
  if (score >= 60) return 'var(--accent-warning)';
  return 'var(--accent-info)';
};

export default function ReviewDialog({
  selectedAlert, selectedAlertOwner, ownerLoading, actionLoading, onClose, onToggleStatus, onResolve, onNoteChange,
}) {
  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="receipt-card" onClick={(e) => e.stopPropagation()} style={{ maxWidth: 520 }}>
        {/* Header */}
        <div className="receipt-header" style={{ paddingBottom: 16, borderBottom: '1px solid var(--border-default)' }}>
          <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: -8 }}>
            <button onClick={onClose} style={{
              background: 'none', border: 'none', cursor: 'pointer', color: 'var(--text-muted)',
              padding: 4, display: 'flex', alignItems: 'center'
            }}>
              <X size={18} />
            </button>
          </div>
          <div className="avatar-placeholder" style={{
            width: 50, height: 50, borderRadius: '50%', background: 'rgba(239, 68, 68, 0.1)',
            color: 'var(--accent-danger)', display: 'flex', alignItems: 'center', justifyContent: 'center',
            fontSize: '1.25rem', margin: '0 auto 12px auto'
          }}>
            <ShieldAlert size={26} />
          </div>
          <div style={{ fontSize: '1.1rem', color: 'var(--text-primary)', fontWeight: 600 }}>
            Review flagged activity
          </div>
          <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', marginTop: 2 }}>
            Reference: {selectedAlert.transactionRef}
          </div>
          <span className={`badge ${selectedAlert.severity === 'CRITICAL' ? 'badge-danger' :
            selectedAlert.severity === 'HIGH' ? 'badge-danger' :
              selectedAlert.severity === 'MEDIUM' ? 'badge-warning' : 'badge-info'
            }`} style={{ marginTop: 10 }}>
            {selectedAlert.severity} SEVERITY
          </span>
        </div>

        {/* Body */}
        <div className="receipt-body" style={{ padding: '20px 24px', maxHeight: '65vh', overflowY: 'auto' }}>
          {/* Risk Meter */}
          <div className="risk-meter-container">
            <div className="risk-meter-header">
              <span style={{ color: 'var(--text-secondary)' }}>Calculated Risk Score</span>
              <span style={{ color: getRiskColor(selectedAlert.riskScore), fontWeight: 700 }}>{selectedAlert.riskScore}/100</span>
            </div>
            <div className="risk-bar-bg">
              <div className="risk-bar-fill" style={{
                width: `${selectedAlert.riskScore}%`,
                backgroundColor: getRiskColor(selectedAlert.riskScore)
              }}></div>
            </div>
            <p style={{ fontSize: '0.7rem', color: 'var(--text-secondary)', marginTop: 8, lineHeight: 1.3 }}>
              Review the amount, timing, and frequency before deciding what to do.
            </p>
          </div>

          {/* Alert Reason */}
          <div style={{ marginBottom: 16 }}>
            <h4 style={{ fontSize: '0.8rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 4 }}>Why this was flagged</h4>
            <div style={{ fontSize: '0.8rem', color: 'var(--text-secondary)', background: 'var(--bg-muted)', padding: '10px 12px', borderRadius: 'var(--radius-sm)', borderLeft: '3px solid var(--accent-danger)' }}>
              {selectedAlert.flagReason}
            </div>
          </div>

          {/* Transaction Metadata */}
          <div style={{ marginBottom: 16 }}>
            <h4 style={{ fontSize: '0.8rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 6 }}>Activity details</h4>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem' }}>
                <span style={{ color: 'var(--text-secondary)' }}>Amount / Type</span>
                <span style={{ fontWeight: 600, color: 'var(--text-withdrawal)' }}>{formatWalletMoney(selectedAlert.amount, selectedAlert.currency)} ({transactionType(selectedAlert.type).label})</span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem' }}>
                <span style={{ color: 'var(--text-secondary)' }}>From wallet</span>
                <span style={{ fontFamily: 'monospace' }}>{selectedAlert.sourceWalletNumber}</span>
              </div>
              {selectedAlert.destinationWalletNumber && (
                <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem' }}>
                  <span style={{ color: 'var(--text-secondary)' }}>Destination Wallet</span>
                  <span style={{ fontFamily: 'monospace' }}>{selectedAlert.destinationWalletNumber}</span>
                </div>
              )}
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.8rem' }}>
                <span style={{ color: 'var(--text-secondary)' }}>Date and time</span>
                <span>{formatDate(selectedAlert.createdAt)}</span>
              </div>
            </div>
          </div>

          {/* Account Quick-Control */}
          <div style={{ marginBottom: 20, padding: 12, borderRadius: 'var(--radius-sm)', background: 'var(--bg-muted)', border: '1px solid var(--border-default)' }}>
            <h4 style={{ fontSize: '0.8rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 6, display: 'flex', alignItems: 'center', gap: 4 }}>
              <Users size={14} /> Source Account Controls
            </h4>
            {ownerLoading ? (
              <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: '0.8rem', color: 'var(--text-secondary)', padding: '4px 0' }}>
                <div className="spinner" style={{ width: 12, height: 12 }}></div>
                <span>Resolving account details...</span>
              </div>
            ) : selectedAlertOwner ? (
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <div>
                  <div style={{ fontSize: '0.8rem', fontWeight: 600 }}>{selectedAlertOwner.fullName}</div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>{selectedAlertOwner.email}</div>
                  <span className={`badge ${selectedAlertOwner.isActive ? 'badge-success' : 'badge-danger'}`} style={{ marginTop: 4 }}>
                    {selectedAlertOwner.isActive ? 'Active' : 'Suspended'}
                  </span>
                </div>
                <button
                  className={`btn ${selectedAlertOwner.isActive ? 'btn-danger' : 'btn-success'} btn-sm`}
                  onClick={() => onToggleStatus(selectedAlertOwner.id)}
                  disabled={actionLoading}
                  style={{ padding: '4px 10px', fontSize: '0.75rem' }}
                >
                  {actionLoading ? 'Updating...' : (selectedAlertOwner.isActive ? 'Suspend account' : 'Restore access')}
                </button>
              </div>
            ) : (
              <div style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>
                We couldn’t load the wallet owner’s details.
              </div>
            )}
          </div>

          {/* Alert Review decisions */}
          <div>
            <h4 style={{ fontSize: '0.8rem', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 8 }}>Review decision</h4>
            <div style={{ display: 'flex', gap: 6, marginBottom: 12, flexWrap: 'wrap' }}>
              {[
                { key: 'OPEN', label: 'Keep Open' },
                { key: 'INVESTIGATING', label: 'Investigate' },
                { key: 'RESOLVED', label: 'Mark Safe' },
                { key: 'FALSE_POSITIVE', label: 'False Positive' },
              ].map(statusOpt => (
                <button
                  key={statusOpt.key}
                  className={`btn btn-sm ${selectedAlert.resolvedStatus === statusOpt.key ? 'btn-primary' : 'btn-outline'}`}
                  onClick={() => onResolve(selectedAlert.transactionRef, statusOpt.key, selectedAlert.notes)}
                  style={{ fontSize: '0.7rem', padding: '4px 8px', flex: 1, minWidth: '80px' }}
                >
                  {statusOpt.label}
                </button>
              ))}
            </div>

            <div className="form-group" style={{ marginBottom: 0 }}>
              <label className="form-label" style={{ fontSize: '0.7rem' }}>Review note</label>
              <textarea
                className="form-input"
                rows={3}
                placeholder="Add a note about your decision"
                value={selectedAlert.notes}
                onChange={(event) => onNoteChange(event.target.value)}
                style={{ fontSize: '0.8rem', resize: 'vertical' }}
              />
            </div>
          </div>
        </div>

        {/* Footer */}
        <div style={{ padding: '12px 24px 20px 24px', display: 'flex', gap: 8, justifyContent: 'flex-end', borderTop: '1px solid var(--border-default)' }}>
          <button className="btn btn-outline btn-sm" onClick={onClose}>
            Close Panel
          </button>
        </div>
      </div>
    </div>
  );
}
