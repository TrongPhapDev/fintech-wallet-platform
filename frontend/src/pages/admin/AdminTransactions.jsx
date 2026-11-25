import { useEffect, useRef, useState } from 'react';
import EmptyActivity from '../../components/EmptyActivity';
import Pagination from '../../components/Pagination';
import { adminAPI } from '../../services/api';
import { transactionStatus, transactionType } from '../../services/transactionStatus';
import { formatWalletMoney } from '../../services/walletFormat';
import AdminPage from './AdminPage';
import { formatDate } from './adminFormat';

export default function AdminTransactions() {
  const [transactions, setTransactions] = useState([]);
  const [ledgerState, setLedgerState] = useState('loading');
  const ledgerRequest = useRef(0);
  const [txnPage, setTxnPage] = useState(0);
  const [txnTotalPages, setTxnTotalPages] = useState(0);

  useEffect(() => {
    fetchTransactions();
    return () => { ledgerRequest.current += 1; };
  }, [txnPage]);

  const fetchTransactions = async () => {
    const request = ++ledgerRequest.current;
    setLedgerState('loading');
    try {
      const res = await adminAPI.getTransactions(txnPage, 10);
      if (request !== ledgerRequest.current) return;
      setTransactions(res.data.content || []);
      setTxnTotalPages(res.data.totalPages || 0);
      setLedgerState('ready');
    } catch {
      if (request === ledgerRequest.current) setLedgerState('error');
    }
  };

  return (
    <AdminPage title="Money activity" description="Review transaction references, wallet numbers, amounts and statuses.">
      <section className="table-container" aria-labelledby="admin-ledger-title">
        <div className="table-header">
          <h2 id="admin-ledger-title" className="table-title">Transactions</h2>
        </div>
        {ledgerState === 'loading' ? (
          <p className="admin-ledger-loading" role="status">Loading transactions…</p>
        ) : ledgerState === 'error' ? (
          <EmptyActivity title="Could not load transactions">
            <button type="button" className="btn btn-outline" onClick={fetchTransactions}>Try again</button>
          </EmptyActivity>
        ) : (
        <div className="admin-table-scroll" tabIndex={0} role="region" aria-label="Money activity table">
        <table>
          <thead>
            <tr>
              <th>Date and time</th>
              <th>Action</th>
              <th>From wallet</th>
              <th>To wallet</th>
              <th>Reference</th>
              <th>Status</th>
              <th style={{ textAlign: 'right' }}>Amount</th>
            </tr>
          </thead>
          <tbody>
            {!transactions.length && <tr><td colSpan={7}><EmptyActivity title="No transactions found" /></td></tr>}
            {transactions.map((txn) => (
              <tr key={txn.id}>
                <td>{formatDate(txn.createdAt)}</td>
                <td>
                  <span className={`badge ${txn.type === 'DEPOSIT' ? 'badge-success' :
                    txn.type === 'WITHDRAWAL' ? 'badge-danger' : 'badge-info'
                    }`}>
                    {transactionType(txn.type).label}
                  </span>
                </td>
                <td style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}>{txn.sourceWalletNumber || '—'}</td>
                <td style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}>{txn.destinationWalletNumber || '—'}</td>
                <td style={{ fontFamily: 'monospace', fontSize: '0.75rem', color: 'var(--text-secondary)' }}>{txn.transactionRef}</td>
                <td>
                  <span className={`badge ${transactionStatus(txn.status).badge}`}>{transactionStatus(txn.status).label}</span>
                </td>
                <td className="amount-column">{formatWalletMoney(txn.amount, txn.currency)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        </div>
        )}
        <Pagination page={txnPage} totalPages={txnTotalPages} onPageChange={setTxnPage} busy={ledgerState !== 'ready'} />
      </section>
    </AdminPage>
  );
}
