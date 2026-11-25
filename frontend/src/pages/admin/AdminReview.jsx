import { useEffect, useState } from 'react';
import { AlertTriangle, AlertCircle, CheckCircle, CreditCard, Eye, FileText, Shield, ShieldAlert, ShieldCheck } from 'lucide-react';
import EmptyActivity from '../../components/EmptyActivity';
import { useToast } from '../../components/Toast';
import { adminAPI } from '../../services/api';
import { formatWalletMoney } from '../../services/walletFormat';
import AdminPage from './AdminPage';
import ReviewDialog from './ReviewDialog';
import ReviewFilters from './ReviewFilters';
import { getFlaggedTransactions, isOpenAlert } from './reviewRules';
import { formatDate } from './adminFormat';
import useAccountStatus from './useAccountStatus';

export default function AdminReview() {
  const toast = useToast();
  const [suspicious, setSuspicious] = useState([]);
  const [loading, setLoading] = useState(true);
  const [reviewError, setReviewError] = useState(false);
  const [allTransactionsForScan, setAllTransactionsForScan] = useState([]);
  const [securityFilter, setSecurityFilter] = useState('ALL'); // 'ALL', 'ACTIVE', 'RESOLVED'
  const [selectedAlert, setSelectedAlert] = useState(null);
  const [selectedAlertOwner, setSelectedAlertOwner] = useState(null);
  const [ownerLoading, setOwnerLoading] = useState(false);

  const [policies, setPolicies] = useState(() => {
    try {
      const saved = localStorage.getItem('security_policies');
      return saved ? JSON.parse(saved) : {
        highValueEnabled: true,
        highValueThreshold: 10000,
        velocityEnabled: true,
        velocityLimit: 5,
        afterHoursEnabled: false,
      };
    } catch (e) {
      return {
        highValueEnabled: true,
        highValueThreshold: 10000,
        velocityEnabled: true,
        velocityLimit: 5,
        afterHoursEnabled: false,
      };
    }
  });

  const [alertResolutions, setAlertResolutions] = useState(() => {
    try {
      const saved = localStorage.getItem('security_alert_resolutions');
      return saved ? JSON.parse(saved) : {};
    } catch (e) {
      return {};
    }
  });

  const [alertNotes, setAlertNotes] = useState(() => {
    try {
      const saved = localStorage.getItem('security_alert_notes');
      return saved ? JSON.parse(saved) : {};
    } catch (e) {
      return {};
    }
  });

  useEffect(() => {
    localStorage.setItem('security_policies', JSON.stringify(policies));
  }, [policies]);

  useEffect(() => {
    localStorage.setItem('security_alert_resolutions', JSON.stringify(alertResolutions));
  }, [alertResolutions]);

  useEffect(() => {
    localStorage.setItem('security_alert_notes', JSON.stringify(alertNotes));
  }, [alertNotes]);
  const { actionLoading, toggleAccount } = useAccountStatus();
  const ownerWallet = selectedAlert?.sourceWalletNumber;

  useEffect(() => {
    setSelectedAlertOwner(null);
    setOwnerLoading(Boolean(ownerWallet));
    if (!ownerWallet) return;
    let active = true;

    const fetchOwner = async () => {
      try {
        const { data } = await adminAPI.getWalletOwner(ownerWallet);
        if (active) setSelectedAlertOwner(data);
      } catch (err) {
        if (active) console.error('Failed to load wallet owner info:', err);
      } finally {
        if (active) setOwnerLoading(false);
      }
    };

    fetchOwner();
    return () => { active = false; };
  }, [ownerWallet]);

  const handleToggleStatus = async (userId) => {
    const updatedUser = await toggleAccount(userId);
    if (updatedUser) setSelectedAlertOwner(current => current?.id === userId ? updatedUser : current);
  };

  const handleNoteChange = (note) => {
    setSelectedAlert(prev => ({ ...prev, notes: note }));
    setAlertNotes(prev => ({ ...prev, [selectedAlert.transactionRef]: note }));
  };

  const handleTogglePolicy = (key) => {
    setPolicies(prev => ({ ...prev, [key]: !prev[key] }));
  };

  const handleUpdatePolicyParam = (key, val) => {
    setPolicies(prev => ({ ...prev, [key]: val }));
  };

  const handleResolveAlert = (txnRef, status, note = '') => {
    const updatedResolutions = {
      ...alertResolutions,
      [txnRef]: status
    };
    setAlertResolutions(updatedResolutions);

    if (note) {
      const updatedNotes = {
        ...alertNotes,
        [txnRef]: note
      };
      setAlertNotes(updatedNotes);
    }

    toast.success(`Alert ${txnRef} marked as ${status.replace('_', ' ')}.`);

    if (selectedAlert && selectedAlert.transactionRef === txnRef) {
      setSelectedAlert(prev => ({
        ...prev,
        resolvedStatus: status,
        notes: note || prev.notes
      }));
    }
  };

  const fetchReview = async () => {
    setLoading(true);
    setReviewError(false);
    try {
      const [alerts, transactions] = await Promise.all([
        adminAPI.getSuspicious(),
        adminAPI.getTransactions(0, 100),
      ]);
      setSuspicious(alerts.data);
      setAllTransactionsForScan(transactions.data.content || []);
    } catch (err) {
      console.error('Failed to load activity to review:', err);
      setReviewError(true);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchReview();
  }, []);

  const flags = getFlaggedTransactions(allTransactionsForScan, suspicious, policies, alertResolutions, alertNotes);
  const openTransactions = new Map(flags.filter(isOpenAlert).map(flag => [flag.transactionRef, flag]));
  const openAmounts = new Map();
  for (const { amount, currency = 'USD' } of openTransactions.values()) {
    openAmounts.set(currency, (openAmounts.get(currency) ?? 0) + Number(amount));
  }
  const flaggedList = flags.filter(flag => securityFilter === 'ALL' || isOpenAlert(flag) === (securityFilter === 'ACTIVE'));
  const hasOpenAlerts = openTransactions.size > 0;
  const activeRulesCount = (policies.highValueEnabled ? 1 : 0) + (policies.velocityEnabled ? 1 : 0) + (policies.afterHoursEnabled ? 1 : 0);

  return (
    <AdminPage title="Activity to review" description="Review flagged transactions and adjust your review filters." loading={loading}>
      {reviewError ? (
        <section className="glass-card" aria-label="Review data unavailable">
          <EmptyActivity title="Could not load review data">
            <button type="button" className="btn btn-outline" onClick={fetchReview}>Try again</button>
          </EmptyActivity>
        </section>
      ) : (
        <div className="security-dashboard">
          {/* KPI Mini-Row */}
          <div className="kpi-row">
            <div className="kpi-card-mini">
              <div className="kpi-icon-wrapper" style={{
                background: hasOpenAlerts ? 'rgba(239, 68, 68, 0.1)' : 'rgba(16, 185, 129, 0.1)',
                color: hasOpenAlerts ? 'var(--accent-danger)' : 'var(--accent-success)'
              }}>
                {hasOpenAlerts ? <ShieldAlert size={20} /> : <ShieldCheck size={20} />}
              </div>
              <div className="kpi-details">
                <span className="kpi-details-label">Review status</span>
                <span className="kpi-details-value" style={{
                  color: hasOpenAlerts ? 'var(--text-withdrawal)' : 'var(--text-deposit)'
                }}>{hasOpenAlerts ? `${openTransactions.size} to review` : 'No open alerts'}</span>
              </div>
            </div>

            <div className="kpi-card-mini">
              <div className="kpi-icon-wrapper" style={{ background: 'rgba(9, 9, 11, 0.05)', color: 'var(--accent-primary)' }}>
                <Shield size={20} />
              </div>
              <div className="kpi-details">
                <span className="kpi-details-label">Active Policies</span>
                <span className="kpi-details-value">{activeRulesCount} of 3 rules</span>
              </div>
            </div>

            <div className="kpi-card-mini">
              <div className="kpi-icon-wrapper" style={{ background: 'rgba(245, 158, 11, 0.1)', color: 'var(--accent-warning)' }}>
                <CreditCard size={20} />
              </div>
              <div className="kpi-details">
                <span className="kpi-details-label">Open flagged amounts</span>
                <span className="kpi-details-value">
                  {openAmounts.size ? Array.from(openAmounts, ([currency, amount]) => (
                    <span className="admin-review-amount" key={currency}>{formatWalletMoney(amount, currency)}</span>
                  )) : formatWalletMoney(0)}
                </span>
              </div>
            </div>
          </div>

          {/* Compliance Table Container */}
          <section className="table-container" aria-labelledby="admin-review-title">
            <div className="table-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <div>
                <h2 className="table-title" id="admin-review-title">Review results ({flaggedList.length})</h2>
                <p className="admin-review-scope">Based on up to 100 recent transactions and available high-value matches.</p>
              </div>
              <div className="admin-review-filters" role="group" aria-label="Filter alerts by review status">
                {[
                  { key: 'ALL', label: 'All alerts' },
                  { key: 'ACTIVE', label: 'Open / In review' },
                  { key: 'RESOLVED', label: 'Closed' }
                ].map(opt => (
                  <button
                    key={opt.key}
                    className="btn btn-sm section-tab"
                    aria-pressed={securityFilter === opt.key}
                    onClick={() => setSecurityFilter(opt.key)}
                  >
                    {opt.label}
                  </button>
                ))}
              </div>
            </div>
            {flaggedList.length === 0 ? (
              <EmptyActivity
                title={flags.length ? 'No alerts match this filter' : 'No alerts in this review'}
                description={flags.length ? 'Choose another status to see more results.' : 'No transactions in the current review match the enabled rules.'}
              />
            ) : (
              <div className="admin-table-scroll" tabIndex={0} role="region" aria-label="Flagged transactions table">
              <table>
                <thead>
                  <tr>
                    <th>Date and time</th>
                    <th>Policy Triggered</th>
                    <th>From wallet</th>
                    <th>To wallet</th>
                    <th>Status</th>
                    <th style={{ textAlign: 'right' }}>Amount</th>
                    <th style={{ textAlign: 'right' }}>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {flaggedList.map((alert) => (
                    <tr key={`${alert.transactionRef}-${alert.flaggedPolicy}`} style={{ background: alert.resolvedStatus === 'OPEN' ? 'rgba(239, 68, 68, 0.02)' : 'transparent' }}>
                      <td>{formatDate(alert.createdAt)}</td>
                      <td>
                        <span className={`badge ${alert.severity === 'CRITICAL' ? 'badge-danger' :
                          alert.severity === 'HIGH' ? 'badge-danger' :
                            alert.severity === 'MEDIUM' ? 'badge-warning' : 'badge-info'
                          }`} style={{ fontWeight: 600 }}>
                          {alert.flaggedPolicy}
                        </span>
                      </td>
                      <td style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}>{alert.sourceWalletNumber || '—'}</td>
                      <td style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}>{alert.destinationWalletNumber || '—'}</td>
                      <td>
                        <span className={`badge ${alert.resolvedStatus === 'OPEN' ? 'badge-danger' :
                          alert.resolvedStatus === 'INVESTIGATING' ? 'badge-warning' :
                            alert.resolvedStatus === 'RESOLVED' ? 'badge-success' : 'badge-secondary'
                          }`}>
                          {alert.resolvedStatus === 'OPEN' ? 'OPEN' :
                            alert.resolvedStatus === 'INVESTIGATING' ? 'In review' :
                              alert.resolvedStatus === 'RESOLVED' ? 'RESOLVED' : 'No issue found'}
                        </span>
                      </td>
                      <td style={{ fontWeight: 600, color: 'var(--text-withdrawal)', textAlign: 'right' }}>
                        {formatWalletMoney(alert.amount, alert.currency)}
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <button
                          className="btn btn-outline btn-sm"
                          onClick={() => setSelectedAlert(alert)}
                          style={{ padding: '2px 8px', fontSize: '0.75rem', display: 'inline-flex', alignItems: 'center', gap: 4 }}
                        >
                          <Eye size={12} />
                          Review
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              </div>
            )}
          </section>
          <ReviewFilters policies={policies} handleTogglePolicy={handleTogglePolicy} handleUpdatePolicyParam={handleUpdatePolicyParam} />
        </div>
      )}
      {selectedAlert && (
        <ReviewDialog
          selectedAlert={selectedAlert}
          selectedAlertOwner={selectedAlertOwner}
          ownerLoading={ownerLoading}
          actionLoading={actionLoading}
          onClose={() => setSelectedAlert(null)}
          onToggleStatus={handleToggleStatus}
          onResolve={handleResolveAlert}
          onNoteChange={handleNoteChange}
        />
      )}
    </AdminPage>
  );
}
