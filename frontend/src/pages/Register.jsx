import { useFormValidation } from '../components/FormValidation';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import AuthScreen from '../components/AuthScreen';
import AuthField from '../components/AuthField';
import { userErrorMessage } from '../services/userMessages';

export default function Register() {
  const validation = useFormValidation();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [phone, setPhone] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const { register } = useAuth();
  const navigate = useNavigate();

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    if (!validation.validate(e)) return;


    setLoading(true);

    try {
      await register(fullName, email, password, phone || undefined);
      navigate('/dashboard');
    } catch (err) {
      setError(userErrorMessage(err, 'We couldn’t create your account. Please try again.'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthScreen title="Create an account" error={error} alternateLabel="Sign in" alternateTo="/login">
      <form noValidate className="signin-form" onSubmit={handleSubmit}>
        <AuthField id="register-name" {...validation.field('register-name')} error={validation.errors['register-name']} label="Full name" name="fullName" autoComplete="name"
          minLength={2} maxLength={100} value={fullName} onChange={(e) => setFullName(e.target.value)} required />
        <AuthField id="register-email" {...validation.field('register-email')} error={validation.errors['register-email']} label="Email" type="email" name="email" autoComplete="email"
          value={email} onChange={(e) => setEmail(e.target.value)} required />
        <div>
          <AuthField id="register-password" {...validation.field('register-password', 'register-password-hint')} error={validation.errors['register-password']} label="Password" type="password" name="password"
            autoComplete="new-password"
            value={password} onChange={(e) => setPassword(e.target.value)} minLength={8} maxLength={100} required />
          <p className="signin-field-hint" id="register-password-hint">At least 8 characters.</p>
        </div>
        <AuthField id="register-phone" {...validation.field('register-phone')} error={validation.errors['register-phone']} label="Phone number (optional)" type="tel" name="phone" autoComplete="tel"
          maxLength={20} value={phone} onChange={(e) => setPhone(e.target.value)} />
        <button type="submit" className="btn btn-primary btn-full" disabled={loading} id="register-submit">
          {loading ? 'Creating your account…' : 'Create account'}
        </button>
      </form>
    </AuthScreen>
  );
}
