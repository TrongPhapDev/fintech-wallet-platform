import axios from 'axios';
import { trackRequest } from './requestLoading';

const apiHost = import.meta.env.VITE_API_URL?.trim().replace(/\/+$/, '');
const configuredApiUrl = apiHost && (/^(https?:\/\/|\/)/i.test(apiHost) ? apiHost : 'https://' + apiHost);
const API_BASE_URL = configuredApiUrl
  ? (configuredApiUrl.endsWith('/api') ? configuredApiUrl : configuredApiUrl + '/api')
  : '/api';
let pendingRefresh;
const noRefreshPaths = new Set(['/auth/login', '/auth/register', '/auth/refresh', '/auth/logout']);

const client = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

// ==================== REQUEST INTERCEPTOR ====================
// Automatically attach JWT token to every request
client.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('accessToken');
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
      config._sessionUser = localStorage.getItem('user');
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// ==================== RESPONSE INTERCEPTOR ====================
// Handle 401 errors — attempt token refresh
client.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;

    if (error.response?.status === 401 && originalRequest?.headers?.Authorization &&
        !noRefreshPaths.has(originalRequest.url)) {
      const sessionUser = originalRequest._sessionUser;
      if (localStorage.getItem('user') !== sessionUser) throw error;
      const refreshToken = localStorage.getItem('refreshToken');
      const currentToken = localStorage.getItem('accessToken');
      const endSession = () => {
        if (localStorage.getItem('accessToken') !== currentToken) return;
        localStorage.removeItem('accessToken');
        localStorage.removeItem('refreshToken');
        localStorage.removeItem('user');
        window.location.replace('/login?reason=session-ended');
      };

      if (originalRequest._retry || !refreshToken) {
        endSession();
        throw error;
      }

      originalRequest._retry = true;

      try {
        if (originalRequest.headers.Authorization === `Bearer ${currentToken}`) {
          pendingRefresh ??= axios.post(`${API_BASE_URL}/auth/refresh`, { refreshToken })
            .then(({ data }) => {
              if (localStorage.getItem('refreshToken') !== refreshToken) return;
              localStorage.setItem('accessToken', data.accessToken);
              localStorage.setItem('refreshToken', data.refreshToken);
            })
            .finally(() => { pendingRefresh = undefined; });
          await pendingRefresh;
        }
      } catch (refreshError) {
        if ([400, 401, 403].includes(refreshError.response?.status)) {
          endSession();
          throw error;
        }
        throw refreshError;
      }
      if (!localStorage.getItem('accessToken') || localStorage.getItem('user') !== sessionUser) throw error;
      return client(originalRequest);
    }

    return Promise.reject(error);
  }
);

function sendRequest({ background = false, ...config }) {
  const send = () => client.request(config);
  return background ? send() : trackRequest(send);
}

const api = {
  get: (url, config) => sendRequest({ ...config, method: 'get', url }),
  post: (url, data, config) => sendRequest({ ...config, method: 'post', url, data }),
};

// ==================== AUTH API ====================
export const authAPI = {
  getProfile: (config) => api.get('/auth/me', config),
  register: (data) => api.post('/auth/register', data),
  login: (data) => api.post('/auth/login', data),
  refresh: (refreshToken) => api.post('/auth/refresh', { refreshToken }),
  logout: () => api.post('/auth/logout'),
  changePassword: (data) => api.post('/auth/change-password', data),
  setTransactionPin: (data) => api.post('/auth/set-transaction-pin', data),
  changeTransactionPin: (data) => api.post('/auth/change-transaction-pin', data),
};

// ==================== WALLET API ====================
export const walletAPI = {
  create: () => api.post('/wallets'),
  getMyWallet: (config) => api.get('/wallets/me', config),
  getByNumber: (walletNumber, config) => api.get(`/wallets/${walletNumber}`, config),
  getPerformance: () => api.get('/wallets/me/performance'),
};

// ==================== TRANSACTION API ====================
export const transactionAPI = {
  withdraw: (data, config) => api.post('/transactions/withdraw', data, config),
  transfer: (data, config) => api.post('/transactions/transfer', data, config),
  payBill: (data, config) => api.post('/transactions/pay-bill', data, config),
  getHistory: (page = 0, size = 20, filters = {}, config) =>
    api.get('/transactions/history', { ...config, params: { page, size, ...filters } }),
  getByRef: (ref) => api.get(`/transactions/${ref}`),
};

// ==================== SAVINGS API ====================
export const savingsAPI = {
  getSavings: (config) => api.get('/savings/me', config),
  deposit: (amount) => api.post('/savings/deposit', { amount }),
  withdraw: (amount) => api.post('/savings/withdraw', { amount }),
};

// ==================== LOYALTY API ====================
export const loyaltyAPI = {
  getPoints: () => api.get('/loyalty/me'),
};

// ==================== PAYOS API ====================
export const payOSAPI = {
  createPayment: (data) => api.post('/payos/create-payment', data),
  simulateWebhook: (orderCode) => api.post('/payos/webhook-simulate', { orderCode }),
};

// ==================== ADMIN API ====================
export const adminAPI = {
  getUsers: (page = 0, size = 20, search = '', role = '', isActive = '', config) => {
    let url = `/admin/users?page=${page}&size=${size}`;
    if (search) url += `&search=${encodeURIComponent(search)}`;
    if (role) url += `&role=${role}`;
    if (isActive !== '') url += `&isActive=${isActive}`;
    return api.get(url, config);
  },
  getTransactions: (page = 0, size = 20) =>
    api.get(`/admin/transactions?page=${page}&size=${size}`),
  getSuspicious: () => api.get('/admin/suspicious'),
  getStats: () => api.get('/admin/stats'),
  toggleUserStatus: (userId) => api.post(`/admin/users/${userId}/toggle-status`),
  getWalletOwner: (walletNumber) => api.get(`/admin/wallets/${walletNumber}/owner`),
};

export default client;
