import { AlertTriangle, Clock, RefreshCw, ShieldAlert } from 'lucide-react';
import { formatCurrency } from './adminFormat';

export default function ReviewFilters({ policies, handleTogglePolicy, handleUpdatePolicyParam }) {
  return (
    <div>
      <h2 className="admin-policy-title">
        <ShieldAlert size={14} /> Browser review filters
      </h2>
      <p className="page-subtitle">Rules, review statuses and notes are saved in this browser.</p>
      <div className="policy-settings-grid">
        {/* Policy 1: High Value */}
        <div className="policy-setting-card">
          <div className="policy-header">
            <div>
              <span className="policy-title"><AlertTriangle size={14} /> Large payments and transfers</span>
              <p className="policy-description">Show payments and transfers above the chosen amount.</p>
            </div>
            <label className="switch-container">
              <input
                type="checkbox"
                aria-label="Large payments and transfers"
                className="switch-input"
                checked={policies.highValueEnabled}
                onChange={() => handleTogglePolicy('highValueEnabled')}
              />
              <span className="switch-slider"></span>
            </label>
          </div>
          {policies.highValueEnabled && (
            <div className="policy-controls">
              <span style={{ fontSize: '0.7rem', color: 'var(--text-secondary)' }}>Minimum amount: {formatCurrency(policies.highValueThreshold)}</span>
              <div className="preset-container">
                {[5000, 10000, 25000, 50000].map(val => (
                  <button
                    key={val}
                    aria-pressed={policies.highValueThreshold === val}
                    className={`preset-btn ${policies.highValueThreshold === val ? 'active' : ''}`}
                    onClick={() => handleUpdatePolicyParam('highValueThreshold', val)}
                  >
                    {formatCurrency(val).replace('.00', '')}
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Policy 2: Frequent payments and transfers */}
        <div className="policy-setting-card">
          <div className="policy-header">
            <div>
              <span className="policy-title"><RefreshCw size={14} /> Frequent payments and transfers</span>
              <p className="policy-description">Show wallets that reach the chosen sending limit in the activity being reviewed.</p>
            </div>
            <label className="switch-container">
              <input
                type="checkbox"
                aria-label="Frequent payments and transfers"
                className="switch-input"
                checked={policies.velocityEnabled}
                onChange={() => handleTogglePolicy('velocityEnabled')}
              />
              <span className="switch-slider"></span>
            </label>
          </div>
          {policies.velocityEnabled && (
            <div className="policy-controls">
              <span style={{ fontSize: '0.7rem', color: 'var(--text-secondary)' }}>Show at: {policies.velocityLimit} payments or transfers</span>
              <div className="preset-container">
                {[3, 5, 10].map(val => (
                  <button
                    key={val}
                    aria-pressed={policies.velocityLimit === val}
                    className={`preset-btn ${policies.velocityLimit === val ? 'active' : ''}`}
                    onClick={() => handleUpdatePolicyParam('velocityLimit', val)}
                  >
                    {val}
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Policy 3: Midnight watch */}
        <div className="policy-setting-card">
          <div className="policy-header">
            <div>
              <span className="policy-title"><Clock size={14} /> Overnight activity</span>
              <p className="policy-description">Show payments and transfers from midnight to 4 AM.</p>
            </div>
            <label className="switch-container">
              <input
                type="checkbox"
                aria-label="Overnight activity"
                className="switch-input"
                checked={policies.afterHoursEnabled}
                onChange={() => handleTogglePolicy('afterHoursEnabled')}
              />
              <span className="switch-slider"></span>
            </label>
          </div>
          <div style={{ fontSize: '0.7rem', color: 'var(--text-secondary)', fontStyle: 'italic', paddingTop: 8, borderTop: '1px solid var(--border-default)' }}>
            State: {policies.afterHoursEnabled ? 'Overnight activity included' : 'Overnight activity hidden'}
          </div>
        </div>

      </div>
    </div>
  );
}
