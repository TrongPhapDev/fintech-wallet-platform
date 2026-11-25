import { useFormValidation } from '../components/FormValidation';
import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import AuthScreen from '../components/AuthScreen';
import AuthField from '../components/AuthField';
import { SIGN_IN_AGAIN_MESSAGE, userErrorMessage } from '../services/userMessages';

export default function Login() {
  const validation = useFormValidation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const { state, search } = useLocation();
  const [error, setError] = useState(() => new URLSearchParams(search).get('reason') === 'session-ended' ? SIGN_IN_AGAIN_MESSAGE : '');
  const [loading, setLoading] = useState(false);
  const { login } = useAuth();
  const navigate = useNavigate();

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    if (!validation.validate(e)) return;
    setLoading(true);

    try {
      const user = await login(email, password);
      const destination = state?.walletDestination;
      const customerRoute = ['/bills', '/savings'].includes(destination) ? destination : '/dashboard';
      navigate(user.role === 'ADMIN' ? '/admin' : customerRoute, { replace: true });
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t sign you in. Please try again.', { signIn: true }));
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthScreen title="Sign in" error={error} alternateLabel="Create an account" alternateTo="/register">
      <form noValidate className="signin-form" onSubmit={handleSubmit}>
        <AuthField id="login-email" {...validation.field('login-email')} error={validation.errors['login-email']} label="Email" type="email" name="email" autoComplete="username"
          value={email} onChange={(e) => setEmail(e.target.value)} required />
        <AuthField id="login-password" {...validation.field('login-password')} error={validation.errors['login-password']} label="Password" type="password" name="password" autoComplete="current-password"
          value={password} onChange={(e) => setPassword(e.target.value)} required />
        <Link className="signin-help" to="/help">Trouble signing in?</Link>
        <button type="submit" className="btn btn-primary btn-full" disabled={loading} id="login-submit">
          {loading ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </AuthScreen>
  );
}
