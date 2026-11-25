import { formatCurrency } from './adminFormat.js';

export const isOpenAlert = (flag) => flag.resolvedStatus === 'OPEN' || flag.resolvedStatus === 'INVESTIGATING';

export function getFlaggedTransactions(allTransactionsForScan, suspicious, policies, alertResolutions, alertNotes) {
  const flagged = [];
  const walletTxCounts = {};

  allTransactionsForScan.forEach(t => {
    if (t.sourceWalletNumber) {
      if (!walletTxCounts[t.sourceWalletNumber]) walletTxCounts[t.sourceWalletNumber] = [];
      walletTxCounts[t.sourceWalletNumber].push(t);
    }
  });

  const seenRefs = new Set();
  const addFlag = (txn, policyName, severity, riskScore, reason) => {
    const key = `${txn.transactionRef}-${policyName}`;
    if (seenRefs.has(key)) return;
    seenRefs.add(key);

    flagged.push({
      ...txn,
      flaggedPolicy: policyName,
      severity: severity,
      riskScore: riskScore,
      flagReason: reason,
      resolvedStatus: alertResolutions[txn.transactionRef] || 'OPEN',
      notes: alertNotes[txn.transactionRef] || ''
    });
  };

  if (policies.highValueEnabled) {
    const combinedList = [...suspicious, ...allTransactionsForScan];
    combinedList.forEach(t => {
      if (t.amount >= policies.highValueThreshold) {
        const score = Math.min(100, Math.floor(60 + (t.amount / 1000)));
        addFlag(
          t,
          'Large payments and transfers',
          t.amount >= 20000 ? 'CRITICAL' : 'HIGH',
          score,
          `Transaction amount ${formatCurrency(t.amount)} exceeds current policy threshold of ${formatCurrency(policies.highValueThreshold)}`
        );
      }
    });
  }

  if (policies.velocityEnabled) {
    Object.keys(walletTxCounts).forEach(walletNum => {
      const wTxns = walletTxCounts[walletNum];
      if (wTxns.length >= policies.velocityLimit) {
        wTxns.forEach(t => {
          addFlag(
            t,
            'Frequent payments and transfers',
            'MEDIUM',
            70,
            `Wallet ${walletNum} sent money ${wTxns.length} times. The review limit is ${policies.velocityLimit}.`
          );
        });
      }
    });
  }

  if (policies.afterHoursEnabled) {
    const combinedList = [...suspicious, ...allTransactionsForScan];
    combinedList.forEach(t => {
      const time = new Date(t.createdAt);
      const hours = time.getHours();
      if (hours >= 0 && hours < 4) {
        addFlag(
          t,
          'Overnight activity',
          'LOW',
          45,
          `Processed at ${time.toLocaleTimeString('en-US', { hour: '2-digit', minute: '2-digit' })} in the midnight window (12:00 AM - 4:00 AM)`
        );
      }
    });
  }

  return flagged.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
}
