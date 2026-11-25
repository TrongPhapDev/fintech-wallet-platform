import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Users, CreditCard, ShieldAlert, ChevronRight } from 'lucide-react';
import EmptyActivity from '../../components/EmptyActivity';
import { adminAPI } from '../../services/api';
import { transactionStatus } from '../../services/transactionStatus';
import { formatWalletMoney } from '../../services/walletFormat';
import AdminPage from './AdminPage';
import { formatDate } from './adminFormat';

const overviewMetrics = [
  { field: 'totalUsers', label: 'Total users', icon: Users, to: '/admin/users' },
  { field: 'totalTransactions', label: 'Total transactions', icon: CreditCard, to: '/admin/transactions' },
  { field: 'suspiciousTransactions', label: 'High-value transactions (24h)', icon: ShieldAlert, to: '/admin/suspicious' },
];

export default function AdminOverview() {
  const [stats, setStats] = useState(null);
  const [recentTransactions, setRecentTransactions] = useState([]);
  const [loading, setLoading] = useState(true);

  const fetchOverview = async () => {
    setLoading(true);
    try {
      const [statsRes, transactionsRes] = await Promise.all([
        adminAPI.getStats(),
        adminAPI.getTransactions(0, 5),
      ]);
      setStats(statsRes.data);
      setRecentTransactions(transactionsRes.data.content || []);
    } catch (err) {
      console.error('Failed to load the admin overview:', err);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchOverview();
  }, []);

  return (
    <AdminPage title="Administration" description="Monitor users, transactions and flagged activity." loading={loading}>
      {stats && (
        <div className="admin-metrics">
          {overviewMetrics.map(({ field, label, icon: Icon, to }) => (
            <Link key={field} to={to} className="glass-card admin-metric">
              <span className="admin-metric-icon"><Icon size={21} aria-hidden="true" /></span>
              <ChevronRight className="admin-metric-arrow" size={17} aria-hidden="true" />
              <span className="admin-metric-label">{label}</span>
              <strong className={field === 'suspiciousTransactions' && stats[field] > 0 ? 'admin-metric-alert' : undefined}>
                {stats[field]?.toLocaleString('en-US')}
              </strong>
            </Link>
          ))}
        </div>
      )}
      <section className="table-container" aria-labelledby="admin-recent-title">
        <div className="table-header">
          <h2 className="table-title" id="admin-recent-title">Recent platform transactions</h2>
          <Link className="btn btn-outline" to="/admin/transactions">View all activity</Link>
        </div>
        {recentTransactions.length ? (
          <table>
            <thead><tr><th>Reference</th><th>Date</th><th>Status</th><th className="amount-column">Amount</th></tr></thead>
            <tbody>{recentTransactions.slice(0, 5).map((transaction) => {
              const status = transactionStatus(transaction.status);
              return <tr key={transaction.id}>
                <td>{transaction.transactionRef}</td>
                <td>{formatDate(transaction.createdAt)}</td>
                <td><span className={`badge ${status.badge}`}>{status.label}</span></td>
                <td className="amount-column">{formatWalletMoney(transaction.amount, transaction.currency)}</td>
              </tr>;
            })}</tbody>
          </table>
        ) : (
          <EmptyActivity title={stats ? 'No platform transactions yet' : 'Platform activity unavailable'}>
            {!stats && <button className="btn btn-outline" onClick={fetchOverview}>Try again</button>}
          </EmptyActivity>
        )}
      </section>
    </AdminPage>
  );
}
