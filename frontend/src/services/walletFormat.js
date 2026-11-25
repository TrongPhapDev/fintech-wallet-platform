const walletDateFormatter = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Ho_Chi_Minh',
  dateStyle: 'medium',
  timeStyle: 'short',
  hourCycle: 'h23',
});

export function formatWalletMoney(amount, currency = 'USD') {
  const units = currency === 'VND' ? 0 : 2;
  return new Intl.NumberFormat('en-US', {
    style: 'currency',
    currency,
    currencyDisplay: currency === 'VND' ? 'symbol' : 'code',
    minimumFractionDigits: units,
    maximumFractionDigits: units,
  }).format(amount);
}

export function hasTimeZone(value) {
  return typeof value === 'string' && /(?:Z|[+-]\d{2}:?\d{2})$/i.test(value);
}

export function formatWalletDate(value) {
  if (typeof value !== 'string' || !value) return '—';
  const date = new Date(hasTimeZone(value) ? value : value + 'Z');
  if (Number.isNaN(date.getTime())) return '—';
  return walletDateFormatter.format(date);
}

export function walletTransactionSign(transaction, walletNumber) {
  if (transaction.type === 'TRANSFER') {
    if (!walletNumber) return '';
    if (transaction.sourceWalletNumber === walletNumber) return '−';
    if (transaction.destinationWalletNumber === walletNumber) return '+';
    return '';
  }
  if (transaction.type === 'DEPOSIT') return '+';
  if (['WITHDRAWAL', 'BILL_PAYMENT'].includes(transaction.type)) return '−';
  return '';
}
