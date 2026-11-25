const statuses = {
  COMPLETED: { label: 'Completed', badge: 'badge-success' },
  PENDING: { label: 'In progress', badge: 'badge-warning' },
  FAILED: { label: 'Failed', badge: 'badge-danger' },
  REVERSED: { label: 'Reversed', badge: 'badge-secondary' },
};

const types = {
  DEPOSIT: { label: 'Money added', badge: 'badge-success' },
  WITHDRAWAL: { label: 'Withdrawal', badge: 'badge-danger' },
  TRANSFER: { label: 'Transfer', badge: 'badge-info' },
  BILL_PAYMENT: { label: 'Bill payment', badge: 'badge-warning' },
};

const billDescriptions = {
  ELECTRICITY: 'Electricity bill',
  WATER: 'Water bill',
  INTERNET: 'Internet bill',
  MOBILE: 'Mobile bill',
};

export function transactionStatus(status) {
  return Object.hasOwn(statuses, status) ? statuses[status] : { label: 'Status unavailable', badge: 'badge-secondary' };
}

export function transactionType(type) {
  return Object.hasOwn(types, type) ? types[type] : { label: 'Other activity', badge: 'badge-secondary' };
}

export function transactionDescription(transaction) {
  const { type, description } = transaction;
  if (type === 'BILL_PAYMENT') {
    const billType = /^(\w+) bill payment$/i.exec(description || '')?.[1].toUpperCase();
    if (Object.hasOwn(billDescriptions, billType)) return billDescriptions[billType];
  }
  if (type === 'DEPOSIT' && description === 'PayOS Deposit') return 'Added by bank transfer';
  if (type === 'DEPOSIT' && description === 'PayOS Demo Deposit') return 'Demo deposit';
  return description;
}
