import http from 'k6/http';
import { check, sleep } from 'k6';

// k6 Options: defines VUs, stages and performance thresholds
export const options = {
  stages: [
    { duration: '30s', target: 100 }, // 30s đầu: Tăng dần số lượng user từ 0 lên 100 VUs (Virtual Users)
    { duration: '1m', target: 200 },  // 1 phút tiếp theo: Tăng tiếp số lượng user từ 100 lên 200 VUs
    { duration: '2m', target: 200 },  // 2 phút tiếp theo: Duy trì tải ổn định ở mức 200 VUs đồng thời
    { duration: '30s', target: 0 },   // 30s cuối: Giảm dần số lượng user về 0 (Ramp-down)
  ],
  thresholds: {
    http_req_duration: ['p(95)<200'], // Điều kiện đạt: 95% số request phải có thời gian phản hồi (response time) nhỏ hơn 200ms
    http_req_failed: ['rate<0.01'],    // Điều kiện đạt: Tỷ lệ lỗi (status không phải 2xx/3xx) phải dưới 1%
  },
};


const BASE_URL = 'http://localhost:8080/api';
const headers = { 'Content-Type': 'application/json' };
const transactionPin = '615924';

export function setup() {
  const registration = http.post(`${BASE_URL}/auth/register`, JSON.stringify({
    email: `recipient_${Date.now()}@k6load.com`,
    password: 'Password123!',
    fullName: 'Load test recipient'
  }), { headers });
  if (registration.status !== 201) throw new Error('Could not register the demo recipient');

  const token = registration.json('accessToken');
  const wallet = http.post(`${BASE_URL}/wallets`, '{}', {
    headers: { ...headers, Authorization: `Bearer ${token}` }
  });
  if (wallet.status !== 201) throw new Error('Could not create the demo recipient wallet');
  return { recipientWallet: wallet.json('walletNumber') };
}

export default function ({ recipientWallet }) {
  // Generate a unique registration identity for this VU iteration
  const rand = Math.floor(Math.random() * 1000000);
  const email = `user_${__VU}_${__ITER}_${rand}@k6load.com`.toLowerCase();
  const password = 'Password123!';
  const fullName = `VU ${__VU} Iter ${__ITER}`;

  // 1. User Registration
  const registerPayload = JSON.stringify({
    email: email,
    password: password,
    fullName: fullName,
    phone: `09${Math.floor(10000000 + Math.random() * 90000000)}`
  });

  const registerRes = http.post(`${BASE_URL}/auth/register`, registerPayload, { headers });

  if (!check(registerRes, { 'Register request status is 201': (r) => r.status === 201 })) {
    console.error(`Registration failed: Status ${registerRes.status} - Response: ${registerRes.body}`);
    sleep(1);
    return;
  }

  const authResponse = JSON.parse(registerRes.body);
  const token = authResponse.accessToken;

  const authHeaders = {
    'Content-Type': 'application/json',
    'Authorization': `Bearer ${token}`
  };

  sleep(1);

  // 1.5. Create Wallet
  const createWalletRes = http.post(`${BASE_URL}/wallets`, {}, { headers: authHeaders });
  check(createWalletRes, {
    'Create wallet returns 201': (r) => r.status === 201,
  });

  sleep(1);

  // 2. Query Wallet Profile (Confirm zero initial balance)
  const walletRes = http.get(`${BASE_URL}/wallets/me`, { headers: authHeaders });
  check(walletRes, {
    'Get wallet returns 200': (r) => r.status === 200,
    'Initial balance is exactly 0.00': (r) => JSON.parse(r.body).balance === 0.0,
  });

  sleep(1);

  // 3. Create a pending demo checkout
  const depositIdempotency = `dep-k6-${__VU}-${__ITER}-${rand}`;
  const depositPayload = JSON.stringify({
    amount: 5000.00,
    idempotencyKey: depositIdempotency,
    returnUrl: 'http://localhost:5173/dashboard',
    cancelUrl: 'http://localhost:5173/transfer'
  });

  const depositRes = http.post(`${BASE_URL}/payos/create-payment`, depositPayload, { headers: authHeaders });
  const depositSuccess = check(depositRes, {
    'Checkout is a demo checkout': (r) => r.status === 200 && r.json('simulated') === true
  });
  if (!depositSuccess) return;
  const orderCode = depositRes.json('orderCode');

  sleep(1);

  // 4. Test Idempotency (Repeat deposit request with same idempotency key)
  const retryDepositRes = http.post(`${BASE_URL}/payos/create-payment`, depositPayload, { headers: authHeaders });
  check(retryDepositRes, {
    'Retry returns the same order': (r) => r.status === 200 && r.json('orderCode') === orderCode
  });

  const simulation = http.post(`${BASE_URL}/payos/webhook-simulate`, JSON.stringify({ orderCode }), { headers: authHeaders });
  if (!check(simulation, { 'Demo deposit confirmed': (r) => r.status === 204 })) return;

  const pin = http.post(`${BASE_URL}/auth/set-transaction-pin`, JSON.stringify({ pin: transactionPin }), { headers: authHeaders });
  if (!check(pin, { 'Transaction PIN configured': (r) => r.status === 200 })) return;

  sleep(1);

  // 5. Transfer between demo customer wallets
  const transferIdempotency = `trans-k6-${__VU}-${__ITER}-${rand}`;
  const transferPayload = JSON.stringify({
    destinationWalletNumber: recipientWallet,
    amount: 100.00,
    idempotencyKey: transferIdempotency,
    description: 'K6 Load Test Transfer'
  });

  const transferRes = http.post(`${BASE_URL}/transactions/transfer`, transferPayload, {
    headers: { ...authHeaders, 'X-Transaction-PIN': transactionPin }
  });
  check(transferRes, {
    'Transfer returns 201': (r) => r.status === 201,
    'Transfer transaction status is COMPLETED': (r) => JSON.parse(r.body).status === 'COMPLETED'
  });

  sleep(1);

  // 6. Retrieve Transaction History (Paginated)
  const historyRes = http.get(`${BASE_URL}/transactions/history?page=0&size=10`, { headers: authHeaders });
  check(historyRes, {
    'Transaction history returns 200': (r) => r.status === 200,
    'History response has content': (r) => JSON.parse(r.body).content !== undefined
  });

  sleep(1);
}
