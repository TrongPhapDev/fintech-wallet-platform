import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { performance } from 'node:perf_hooks';

const base = new URL(process.argv[2] || 'http://127.0.0.1:58080');
assert.equal(base.hostname, '127.0.0.1', 'Use an isolated, loopback-only demo backend');
assert.equal(base.protocol, 'http:');
assert.ok(base.port && base.port !== '8080', 'Use a dedicated test port');
assert.equal(process.env.LEDGER_TEST_DEMO, 'true', 'Set LEDGER_TEST_DEMO=true for a disposable test database');

const run = randomUUID().slice(0, 12);
const password = 'Fixture-' + randomUUID();
const pin = '615924';
const timings = [];

async function call(path, { body, token, withPin = false } = {}) {
  const started = performance.now();
  const response = await fetch(new URL('/api' + path, base), {
    method: body ? 'POST' : 'GET',
    headers: {
      'Content-Type': 'application/json',
      ...(token && { Authorization: 'Bearer ' + token }),
      ...(withPin && { 'X-Transaction-PIN': pin }),
    },
    body: body && JSON.stringify(body),
    signal: AbortSignal.timeout(30000),
  });
  const result = await response.text();
  return {
    status: response.status,
    data: result ? JSON.parse(result) : null,
    elapsed: performance.now() - started,
  };
}

function expectStatus(result, status, label) {
  assert.equal(result.status, status, label + ' returned ' + (result.data?.error || result.status));
  return result.data;
}

async function createWallet(label, amount) {
  const auth = expectStatus(await call('/auth/register', { body: {
    email: `ledger-${run}-${label}@example.test`, fullName: 'Ledger Fixture', password,
  } }), 201, 'Register');
  const token = auth.accessToken;
  const wallet = expectStatus(await call('/wallets', { body: {}, token }), 201, 'Create wallet');
  expectStatus(await call('/auth/set-transaction-pin', { body: { pin }, token }), 200, 'Set PIN');
  const checkout = expectStatus(await call('/payos/create-payment', { body: {
    amount, idempotencyKey: `ledger-${run}-deposit-${label}`,
    returnUrl: new URL('/dashboard', base).href, cancelUrl: new URL('/transfer', base).href,
  }, token }), 200, 'Create checkout');
  assert.equal(checkout.simulated, true, 'Only mock deposits can be confirmed by this test');
  const confirm = () => call('/payos/webhook-simulate', { body: { orderCode: checkout.orderCode }, token });
  for (const response of await Promise.all([confirm(), confirm()])) expectStatus(response, 204, 'Confirm demo deposit');
  const initial = expectStatus(await call('/wallets/me', { token }), 200, 'Read initial balance');
  assert.equal(initial.balance, amount, 'Duplicate deposit callback must credit only once');
  return { id: wallet.id, token, walletNumber: wallet.walletNumber };
}

async function write(path, wallet, body) {
  const result = await call(path, { body, token: wallet.token, withPin: true });
  timings.push(result.elapsed);
  return result;
}

const [receiver, ...senders] = await Promise.all([
  createWallet('receiver', 100),
  ...Array.from({ length: 4 }, (_, index) => createWallet('sender-' + index, 100)),
]);

const send = (wallet, index, amount) => write('/transactions/transfer', wallet, {
  destinationWalletNumber: receiver.walletNumber, amount, idempotencyKey: `ledger-${run}-transfer-${index}`,
});
const transfers = await Promise.all(Array.from({ length: 32 }, (_, index) => send(senders[index % 4], index, 2)));
transfers.forEach(result => expectStatus(result, 201, 'Concurrent transfer'));

const retries = await Promise.all(Array.from({ length: 8 }, () => send(senders[0], 'replay', 7)));
const references = retries.map(result => expectStatus(result, 201, 'Retry transfer').transactionRef);
assert.equal(new Set(references).size, 1, 'Retries should return one transaction');

expectStatus(await write('/transactions/pay-bill', senders[1], {
  billType: 'WATER', amount: 5, idempotencyKey: `ledger-${run}-bill`,
}), 201, 'Demo bill');

const withdrawals = await Promise.all(Array.from({ length: 8 }, (_, index) => write('/transactions/withdraw', senders[2], {
  amount: 20, idempotencyKey: `ledger-${run}-withdraw-${index}`,
})));
assert.equal(withdrawals.filter(result => result.status === 201).length, 4);
assert.equal(withdrawals.filter(result => result.status === 400 && result.data?.error === 'INSUFFICIENT_BALANCE').length, 4);

const wallets = [receiver, ...senders];
const balances = [171, 77, 79, 4, 84];
for (const [index, wallet] of wallets.entries()) {
  const result = expectStatus(await call('/wallets/me', { token: wallet.token }), 200, 'Verify balance');
  assert.equal(result.balance, balances[index], 'Wallet balance is inconsistent');
}

const history = expectStatus(await call('/transactions/history?type=TRANSFER&search=' + references[0], {
  token: senders[0].token,
}), 200, 'Search wallet history');
assert.equal(history.content.length, 1);
assert.equal(history.content[0].transactionRef, references[0]);

timings.sort((a, b) => a - b);
console.log(JSON.stringify({
  run, wallets: wallets.map(({ id, walletNumber }) => ({ id, walletNumber })),
  completedTransactions: 43, measuredRequests: timings.length,
  p95Ms: Math.round(timings[Math.ceil(timings.length * 0.95) - 1]), balances,
}, null, 2));
