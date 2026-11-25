export const PIN_SETUP_MESSAGE = 'Set up a 6-digit PIN in Settings > Password and PIN, then try again.';
export const SIGN_IN_AGAIN_MESSAGE = 'Your session ended. Sign in again to continue.';

const knownMessages = new Map([
  ['Account is deactivated', 'This account is suspended. Contact support if you need help.'],
  ['Incorrect current password', 'The current password is incorrect. Check it and try again.'],
  ['Transaction PIN not set. Please set a transaction PIN in settings first.', PIN_SETUP_MESSAGE],
  ['Transaction PIN is not set yet.', PIN_SETUP_MESSAGE],
  ['Transaction PIN is required.', 'Enter your 6-digit PIN.'],
  ['Incorrect transaction PIN.', 'That PIN does not match. Check it and try again.'],
  ['Incorrect old transaction PIN', 'The current PIN is incorrect. Check it and try again.'],
  ['Transaction PIN is already set. Use change-pin to update it.', 'You already have a PIN. Refresh this page and choose Change PIN.'],
  ['Cannot transfer to your own wallet', 'Enter a wallet number that belongs to someone else.'],
  ['The two wallets use different currencies.', 'These wallets use different currencies. Choose a wallet that uses the same currency.'],
  ['This request has already been used for a different payment.', 'Check Activity before trying this payment again.'],
  ['User already has a wallet', 'You already have a wallet. Open Overview to see it.'],
  ['PayOS requires an active USD customer wallet.', 'You need an active USD wallet to add money by bank transfer.'],
  ['This checkout request has already been used.', 'This payment link was already used. Check Activity before adding money again.'],
  ['Amount must be positive', 'Enter an amount greater than zero.'],
]);

const fieldMessages = {
  fullName: 'Enter a name between 2 and 100 characters.',
  email: 'Enter a valid email address.',
  password: 'Check your password and try again.',
  currentPassword: 'Enter your current password.',
  newPassword: 'Enter a new password between 8 and 100 characters.',
  phone: 'Use 20 characters or fewer for your phone number.',
  pin: 'Enter a 6-digit PIN.',
  transactionPin: 'Enter a 6-digit PIN.',
  currentPin: 'Enter your current 6-digit PIN.',
  oldPin: 'Enter your current 6-digit PIN.',
  newPin: 'Enter a new 6-digit PIN.',
  destinationWalletNumber: 'Enter the wallet number of the person you’re sending money to.',
  amount: 'Enter an amount of at least 0.01.',
  description: 'Use 500 characters or fewer for your note.',
  billType: 'Choose the type of bill you want to pay.',
};

export function userErrorMessage(error, fallback, {
  signIn = false, payment = false, missing, balance,
  verify = 'Check Activity before trying again.',
} = {}) {
  const { status, data } = error?.response ?? {};
  const message = typeof data?.message === 'string' ? data.message : '';
  if (status === 401) return signIn ? 'The email or password is incorrect. Check both and try again.' : SIGN_IN_AGAIN_MESSAGE;
  if (status === 402 || data?.error === 'INSUFFICIENT_BALANCE') {
    return balance || 'There isn’t enough money in your wallet. Enter a smaller amount or add money first.';
  }
  if (status === 403) return 'This action isn’t available for your account.';
  if (status === 404 && missing) return missing;
  if (status === 423 || data?.error === 'LOCK_ACQUISITION_FAILED') {
    return 'Another update to your wallet is in progress. Wait a moment, then try again.';
  }
  if (status === 429) return 'Too many attempts. Wait a moment, then try again.';
  if (!status && error?.request) {
    return payment
      ? `We lost the connection. ${verify}`
      : 'We couldn’t connect. Check your internet connection and try again.';
  }
  if (payment && (status === 408 || status >= 500)) {
    return `We couldn’t confirm the result. ${verify}`;
  }
  if (status === 400 || status === 409 || status === 422) {
    if (knownMessages.has(message)) return knownMessages.get(message);
    if (message.startsWith('Email already registered:')) return 'This email is already in use. Sign in or use a different email.';
    const fields = data?.validationErrors;
    if (fields && typeof fields === 'object') {
      const messages = Object.entries(fieldMessages)
        .filter(([field]) => Object.hasOwn(fields, field))
        .map(([field, copy]) => field === 'password' && !signIn ? 'Use a password between 8 and 100 characters.' : copy);
      if (messages.length) return messages.join(' ');
    }
  }
  return fallback;
}
