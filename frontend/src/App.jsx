import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { ToastProvider } from './components/Toast';
import ProtectedRoute from './components/ProtectedRoute';
import AdminRoute from './components/AdminRoute';
import AdminLayout from './components/AdminLayout';
import Login from './pages/Login';
import Register from './pages/Register';
import Dashboard from './pages/Dashboard';
import Transfer from './pages/Transfer';
import History from './pages/History';
import AdminOverview from './pages/admin/AdminOverview';
import AdminAccounts from './pages/admin/AdminAccounts';
import AdminTransactions from './pages/admin/AdminTransactions';
import AdminReview from './pages/admin/AdminReview';
import Bills from './pages/Bills';
import Savings from './pages/Savings';
import Settings from './pages/Settings';
import Layout from './components/Layout';
import Landing from './pages/Landing';
import Information from './pages/Information';
import './theme.css';
import './index.css';
import './product.css';

function App() {
  return (
    <AuthProvider>
      <ToastProvider>
        <Router>
          <Routes>
            {/* Public Routes */}
            <Route path="/" element={<Landing />} />
            <Route path="/about" element={<Information page="about" />} />
            <Route path="/help" element={<Information page="help" />} />
            <Route path="/security" element={<Information page="security" />} />
            <Route path="/login" element={<Login />} />
            <Route path="/register" element={<Register />} />

            {/* Protected Routes (User) */}
            <Route element={<ProtectedRoute />}>
              <Route element={<Layout />}>
                <Route path="/dashboard" element={<Dashboard />} />
                <Route path="/transfer" element={<Transfer />} />
                <Route path="/bills" element={<Bills />} />
                <Route path="/savings" element={<Savings />} />
                <Route path="/history" element={<History />} />
                <Route path="/settings" element={<Settings key="profile" />} />
                <Route path="/settings/security" element={<Settings key="security" security />} />
              </Route>
            </Route>

            {/* Admin Routes */}
            <Route element={<AdminRoute />}>
              <Route element={<AdminLayout />}>
                <Route path="/admin/settings" element={<Settings key="admin-profile" admin />} />
                <Route path="/admin/settings/security" element={<Settings key="admin-security" admin security />} />
                <Route path="/admin" element={<AdminOverview />} />
                <Route path="/admin/users" element={<AdminAccounts />} />
                <Route path="/admin/transactions" element={<AdminTransactions />} />
                <Route path="/admin/suspicious" element={<AdminReview />} />
                <Route path="/admin/:section" element={<Navigate to="/admin" replace />} />
              </Route>
            </Route>

            {/* Default redirect */}
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Router>
      </ToastProvider>
    </AuthProvider>
  );
}

export default App;
