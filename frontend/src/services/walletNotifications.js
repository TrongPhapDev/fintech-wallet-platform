import { formatWalletMoney } from './walletFormat.js';
import { transactionDescription } from './transactionStatus.js';

// Older versions stored these titles verbatim in localStorage.
const legacyTitles = new Map([
  ['Nạp tiền thành công', 'Deposit completed'],
  ['Rút tiền thành công', 'Withdrawal completed'],
  ['Thanh toán hóa đơn', 'Bill payment completed'],
  ['Nhận tiền chuyển khoản', 'Money received'],
  ['Chuyển tiền thành công', 'Money sent'],
  ['Giao dịch mới', 'Transaction update'],
]);

const statusTitles = {
  PENDING: 'Still in progress',
  FAILED: 'Transaction failed',
  REVERSED: 'Transaction reversed',
};

export function getWalletNotification(txn, isIncoming) {
  const amount = formatWalletMoney(txn.amount, txn.currency || 'USD');
  let title = statusTitles[txn.status] || 'Transaction update';
  let message = `Amount: ${amount}`;

  if (txn.status === 'COMPLETED') {
    switch (txn.type) {
      case 'DEPOSIT':
        title = 'Deposit completed';
        message = `${amount} was added to your wallet.`;
        break;
      case 'WITHDRAWAL':
        title = 'Withdrawal completed';
        message = `${amount} was withdrawn from your wallet.`;
        break;
      case 'BILL_PAYMENT':
        title = 'Bill payment completed';
        message = `A demo payment of ${amount} was recorded in your wallet.`;
        break;
      case 'TRANSFER':
        title = isIncoming ? 'Money received' : 'Money sent';
        message = isIncoming
          ? `You received ${amount} from wallet ${txn.sourceWalletNumber}.`
          : `You sent ${amount} to wallet ${txn.destinationWalletNumber}.`;
        break;
    }
  }

  return { title, message: transactionDescription(txn) || message };
}

export function localizeSavedNotifications(notifications) {
  return notifications.map(notification => {
    const title = legacyTitles.get(notification.title);
    if (!title) {
      if (notification.txn) {
        const description = transactionDescription(notification.txn);
        if (description && notification.message === notification.txn.description && notification.message !== description) {
          return { ...notification, message: description };
        }
      }
      return notification;
    }
    if (!notification.txn) return { ...notification, title };

    const copy = getWalletNotification(notification.txn, title === 'Money received');
    return { ...notification, ...copy };
  });
}
