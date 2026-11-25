import EmptyActivity from '../components/EmptyActivity';
import Pagination from '../components/Pagination';
import { createPortal, flushSync } from 'react-dom';
import { formatWalletMoney, formatWalletDate, walletTransactionSign } from '../services/walletFormat';
import { transactionDescription, transactionStatus, transactionType } from '../services/transactionStatus';
import { userErrorMessage } from '../services/userMessages';
import { useState, useEffect, useRef } from 'react';
import { transactionAPI, walletAPI } from '../services/api';
import { RotateCw, ArrowDownLeft, ArrowUpRight, ArrowRightLeft, Receipt, CheckCircle, Copy, Check, X, Download, Printer, AlertTriangle, ChevronDown } from 'lucide-react';
import { useToast } from '../components/Toast';

export default function History() {
  const [walletNumber, setWalletNumber] = useState(null);
  const [transactions, setTransactions] = useState([]);
  const [searchQuery, setSearchQuery] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [printing, setPrinting] = useState(false);
  const [printRows, setPrintRows] = useState(null);
  const requestSequence = useRef(0);
  const [filterType, setFilterType] = useState('ALL');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [selectedTxn, setSelectedTxn] = useState(null);
  const [copiedRef, setCopiedRef] = useState(false);
  const toast = useToast();

  const handleExportCSV = () => {
    if (transactions.length === 0) {
      toast.warning('There are no transactions to export.');
      return;
    }

    const headers = ['Reference', 'Type', 'Amount', 'Currency', 'From wallet', 'To wallet', 'Description', 'Status', 'Date and time'];
    const rows = transactions.map(t => [
      t.transactionRef,
      transactionType(t.type).label,
      t.amount,
      t.currency || 'USD',
      t.sourceWalletNumber || '',
      t.destinationWalletNumber || '',
      transactionDescription(t) || '',
      transactionStatus(t.status).label,
      t.createdAt
    ]);

    const csvContent = "\uFEFF" + [
      headers.join(','),
      ...rows.map(e => e.map(val => `"${String(val).replace(/"/g, '""')}"`).join(","))
    ].join('\n');

    const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.setAttribute("href", url);
    link.setAttribute("download", `transaction_history_${Date.now()}.csv`);
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);

    toast.success('Transactions exported.');
  };

  useEffect(() => {
    fetchHistory();
  }, [page, filterType, appliedSearch]);

  useEffect(() => {
    walletAPI.getMyWallet().then(({ data }) => setWalletNumber(data.walletNumber)).catch(() => {});
  }, []);

  const fetchHistory = async () => {
    const requestId = ++requestSequence.current;
    setError('');
    setLoading(true);
    try {
      const res = await transactionAPI.getHistory(page, 10, { search: appliedSearch, type: filterType === 'ALL' ? undefined : filterType });
      if (requestId !== requestSequence.current) return;
      setTransactions(res.data.content || []);
      setTotalPages(res.data.totalPages || 0);
    } catch (err) {
      if (requestId !== requestSequence.current) return;
      setError(userErrorMessage(err, 'We couldn’t load your activity. Please try again.'));
      toast.error('Failed to load transaction history');
    } finally {
      if (requestId === requestSequence.current) setLoading(false);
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
      case 'WITHDRAWAL':
      case 'BILL_PAYMENT': return 'receipt-icon-danger';
      default: return 'receipt-icon-info';
    }
  };

  const handleCopyRef = (ref) => {
    navigator.clipboard.writeText(ref);
    setCopiedRef(true);
    toast.success('Reference copied to clipboard');
    setTimeout(() => setCopiedRef(false), 2000);
  };

  const filteredTransactions = transactions;

  const exportHistoryPDF = async () => {
    setPrinting(true);
    try {
      const rows = [];
      const filters = { search: appliedSearch, type: filterType === 'ALL' ? undefined : filterType };
      let pageCount = 1;
      for (let index = 0; index < pageCount; index++) {
        const { data } = await transactionAPI.getHistory(index, 100, filters);
        rows.push(...data.content);
        if (index === 0) pageCount = data.totalPages;
      }
      if (!rows.length) {
        toast.warning('No transactions to export.');
        return;
      }
      flushSync(() => setPrintRows(rows));
      const clearPrintRows = () => setPrintRows(null);
      window.addEventListener('afterprint', clearPrintRows, { once: true });
      try {
        window.print();
      } catch (error) {
        window.removeEventListener('afterprint', clearPrintRows);
        clearPrintRows();
        throw error;
      }
    } catch {
      toast.error('Could not prepare the PDF. Try again.');
    } finally {
      setPrinting(false);
    }
  };

  // Skeleton loading rows
  const SkeletonRows = () => (
    <>
      {[...Array(5)].map((_, i) => (
        <tr key={i}>
          <td><div className="skeleton skeleton-text" style={{ width: '120px' }}></div></td>
          <td><div className="skeleton skeleton-text" style={{ width: '80px' }}></div></td>
          <td><div className="skeleton skeleton-text" style={{ width: '100px' }}></div></td>
          <td><div className="skeleton skeleton-text" style={{ width: '100px' }}></div></td>
          <td><div className="skeleton skeleton-text" style={{ width: '110px' }}></div></td>
          <td><div className="skeleton skeleton-text" style={{ width: '70px' }}></div></td>
          <td><div className="skeleton skeleton-text" style={{ width: '80px', marginLeft: 'auto' }}></div></td>
        </tr>
      ))}
    </>
  );

  return (
    <div className="fade-in">
      <div className="page-header">
        <div>
          <h1 className="page-title">Activity</h1>

        </div>
        <div className="history-actions"><button className="btn btn-outline" onClick={exportHistoryPDF} disabled={printing || loading || !!error || !transactions.length}><Printer size={16} />{printing ? 'Preparing…' : 'Save as PDF'}</button>
        <button className="btn btn-outline btn-sm" onClick={handleExportCSV} disabled={loading || !!error || !transactions.length} style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
          <Download size={14} />
          Export page CSV
        </button>
        </div>
      </div>

      {printRows && createPortal(
        <section className="history-print">
          <h1>FintechPay · Activity</h1>
          <table>
            <thead><tr><th>Date</th><th>Reference</th><th>Type</th><th>Status</th><th>Amount</th></tr></thead>
            <tbody>{printRows.map((row) => <tr key={row.id}>
              <td>{formatDate(row.createdAt)}</td><td>{row.transactionRef}</td><td>{transactionType(row.type).label}</td>
              <td>{transactionStatus(row.status).label}</td><td>{walletTransactionSign(row, walletNumber)}{formatCurrency(row.amount, row.currency)}</td>
            </tr>)}</tbody>
          </table>
        </section>, document.body
      )}
      {error && <div className="alert alert-error"><AlertTriangle size={16} /> {error}</div>}

      <form className="activity-toolbar" onSubmit={(event) => {
        event.preventDefault();
        setPage(0);
        setAppliedSearch(searchQuery.trim());
      }}>
        <label>
          <span className="form-label">Search activity</span>
          <input type="search" className="form-input" placeholder="Reference, note, or wallet number" value={searchQuery} onChange={(event) => setSearchQuery(event.target.value)} />
        </label>
        <label>
          <span className="form-label">Type</span>
          <span className="workspace-select">
            <select className="form-input" value={filterType} onChange={(event) => { setPage(0); setFilterType(event.target.value); }}>
              <option value="ALL">All activity</option>
              <option value="TRANSFER">Transfers</option>
              <option value="DEPOSIT">Money added</option>
              <option value="WITHDRAWAL">Withdrawals</option>
              <option value="BILL_PAYMENT">Bill payments</option>
            </select>
            <ChevronDown size={16} aria-hidden="true" />
          </span>
        </label>
        <button className="btn btn-primary activity-search" type="submit">Search</button>
      </form>
      {/* Transactions Table Container */}
      <div className="table-container">
        <div className="table-header">
          <h3 className="table-title">Transactions</h3>
          <button className="btn btn-outline btn-sm" onClick={fetchHistory} id="refresh-history-btn" style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
            <RotateCw size={13} />
            Refresh
          </button>
        </div>

        {loading ? (
          <table className="history-list">
            <thead>
              <tr>
                <th>Date and time</th>
                <th>Type</th>
                <th>From wallet</th>
                <th>To wallet</th>
                <th>Reference</th>
                <th>Status</th>
                <th style={{ textAlign: 'right' }}>Amount</th>
              </tr>
            </thead>
            <tbody><SkeletonRows /></tbody>
          </table>
        ) : filteredTransactions.length === 0 ? (
          <EmptyActivity
            title={error ? 'We couldn’t load your activity' : appliedSearch || filterType !== 'ALL' ? 'No results match your filters' : 'No activity yet'}
            description={error || (!appliedSearch && filterType === 'ALL' ? 'Your payments and transfers will appear here.' : undefined)}
          >
            {error ? <button className="btn btn-outline" onClick={fetchHistory}>Try again</button> : (appliedSearch || filterType !== 'ALL') && <button className="btn btn-outline" onClick={() => { setSearchQuery(''); setAppliedSearch(''); setFilterType('ALL'); setPage(0); }}>Clear filters</button>}
          </EmptyActivity>
        ) : (
          <>
            <table className="history-list">
              <thead>
                <tr>
                  <th>Date and time</th>
                  <th>Type</th>
                  <th>From wallet</th>
                  <th>To wallet</th>
                  <th>Reference</th>
                  <th>Status</th>
                  <th style={{ textAlign: 'right' }}>Amount</th>
                </tr>
              </thead>
              <tbody>
                {filteredTransactions.map((txn) => (
                  <tr key={txn.id} tabIndex={0} onKeyDown={(e) => { if (e.key === "Enter") setSelectedTxn(txn); }} onClick={() => setSelectedTxn(txn)} style={{ cursor: 'pointer' }} title="View details">
                    <td>{formatDate(txn.createdAt)}</td>
                    <td>{getTypeBadge(txn.type)}</td>
                    <td style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}>
                      {txn.sourceWalletNumber || '—'}
                    </td>
                    <td style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}>
                      {txn.destinationWalletNumber || '—'}
                    </td>
                    <td style={{ fontFamily: 'monospace', fontSize: '0.75rem', color: 'var(--text-secondary)' }}>
                      {txn.transactionRef}
                    </td>
                    <td>
                      <span className={`badge ${transactionStatus(txn.status).badge}`}>{transactionStatus(txn.status).label}</span>
                    </td>
                    <td style={{
                      fontWeight: 600,
                      textAlign: 'right',
                      color: txn.type === 'DEPOSIT' ? 'var(--text-deposit)' :
                             (txn.type === 'WITHDRAWAL' || txn.type === 'BILL_PAYMENT') ? 'var(--text-withdrawal)' :
                             'var(--text-primary)'
                    }}>
                      {walletTransactionSign(txn, walletNumber)}
                      {formatCurrency(txn.amount, txn.currency)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>

            <Pagination page={page} totalPages={totalPages} onPageChange={setPage} />
          </>
        )}
      </div>

      {/* Transaction Receipt Modal */}
      {selectedTxn && (
        <div className="modal-overlay" onClick={() => setSelectedTxn(null)}>
          <div className="receipt-card" onClick={(e) => e.stopPropagation()}>
            {/* Header */}
            <div className="receipt-header">
              <div style={{ display: 'flex', justifyContent: 'flex-end', marginBottom: -8 }}>
                <button onClick={() => setSelectedTxn(null)} style={{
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
                {walletTransactionSign(selectedTxn, walletNumber)}{formatCurrency(selectedTxn.amount, selectedTxn.currency)}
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
