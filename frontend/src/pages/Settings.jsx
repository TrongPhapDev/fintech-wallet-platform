import { FieldError, useFormValidation } from '../components/FormValidation';
import { userErrorMessage } from '../services/userMessages';
import { useEffect, useState } from 'react';
import { NavLink } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { authAPI } from '../services/api';
import { useToast } from '../components/Toast';
import { Mail, Phone, Shield, Clock, Eye, EyeOff, KeyRound, Lock } from 'lucide-react';

export default function Settings({ security = false, admin = false }) {
  const validation = useFormValidation();
  const { user: sessionUser, updateUser } = useAuth();
  const [profile, setProfile] = useState(null);
  const [profileError, setProfileError] = useState(false);
  const user = profile ?? sessionUser;
  const settingsPath = admin ? '/admin/settings' : '/settings';
  const toast = useToast();

  useEffect(() => {
    if (!admin || security) return;
    const request = new AbortController();
    authAPI.getProfile({ signal: request.signal })
      .then(({ data }) => setProfile(data))
      .catch(() => { if (!request.signal.aborted) setProfileError(true); });
    return () => request.abort();
  }, [admin, security]);

  // Change Password
  const [oldPassword, setOldPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showOldPw, setShowOldPw] = useState(false);
  const [showNewPw, setShowNewPw] = useState(false);
  const [showConfirmPw, setShowConfirmPw] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  // Transaction PIN
  const [pin, setPin] = useState('');
  const [confirmPin, setConfirmPin] = useState('');
  const [oldPin, setOldPin] = useState('');
  const [newPin, setNewPin] = useState('');
  const [confirmNewPin, setConfirmNewPin] = useState('');
  const [pinSubmitting, setPinSubmitting] = useState(false);
  const [showPin, setShowPin] = useState(false);
  const [showConfirmPin, setShowConfirmPin] = useState(false);
  const [showOldPin, setShowOldPin] = useState(false);
  const [showNewPin, setShowNewPin] = useState(false);
  const [showConfirmNewPin, setShowConfirmNewPin] = useState(false);

  const getInitials = (name) => {
    return name?.split(' ').map((n) => n[0]).join('').toUpperCase().slice(0, 2) || '??';
  };

  const formatDate = (dateStr) => {
    if (!dateStr) return '—';
    const d = new Date(dateStr);
    return d.toLocaleDateString('en-US', { year: 'numeric', month: 'long', day: 'numeric' });
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (!validation.validate(e, {
      'settings-confirm-password': newPassword !== confirmPassword ? 'The new passwords do not match' : '',
    })) return;

    setSubmitting(true);
    try {
      await authAPI.changePassword({ oldPassword, newPassword });
      toast.success('Password updated.');
      setOldPassword('');
      setNewPassword('');
      setConfirmPassword('');
    } catch (err) {
      toast.error(userErrorMessage(err, 'We couldn’t update your password. Please try again.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleSetPin = async (e) => {
    e.preventDefault();
    if (!validation.validate(e, {
      'settings-confirm-pin': pin !== confirmPin ? 'The PINs do not match' : '',
    })) return;

    setPinSubmitting(true);
    try {
      const res = await authAPI.setTransactionPin({ pin });
      toast.success('PIN set.');
      updateUser(res.data);
      setPin('');
      setConfirmPin('');
    } catch (err) {
      toast.error(userErrorMessage(err, 'We couldn’t set your PIN. Please try again.'));
    } finally {
      setPinSubmitting(false);
    }
  };

  const handleChangePin = async (e) => {
    e.preventDefault();
    if (!validation.validate(e, {
      'settings-confirm-new-pin': newPin !== confirmNewPin ? 'The new PINs do not match' : '',
    })) return;

    setPinSubmitting(true);
    try {
      const res = await authAPI.changeTransactionPin({ oldPin, newPin });
      toast.success('PIN updated.');
      updateUser(res.data);
      setOldPin('');
      setNewPin('');
      setConfirmNewPin('');
    } catch (err) {
      toast.error(userErrorMessage(err, 'We couldn’t update your PIN. Please try again.'));
    } finally {
      setPinSubmitting(false);
    }
  };

  return (
    <div className="fade-in">
      <div className="page-header">
        <div>
          <h1 className="page-title">{security ? (admin ? 'Password' : 'Password and PIN') : 'Profile'}</h1>
        </div>
      </div>

      <nav className="settings-section-nav" aria-label="Account settings">
        <NavLink end to={settingsPath}>Profile</NavLink>
        <NavLink end to={`${settingsPath}/security`}>{admin ? 'Password' : 'Password and PIN'}</NavLink>
      </nav>
      <div className="settings-content">
        {profileError && <p className="alert alert-error" role="alert">Could not refresh your profile. Showing your session details.</p>}
        {!security && <div id="account-profile" className="account-profile">
          <section className="glass-card profile-identity" aria-labelledby="profile-name">
            <span className="profile-initials" aria-hidden="true">{getInitials(user?.fullName)}</span>
            <h2 id="profile-name">{user?.fullName}</h2>
            <p><Clock size={16} aria-hidden="true" /> Joined {formatDate(user?.createdAt)}</p>
          </section>
          <section className="glass-card profile-details" aria-labelledby="profile-details-title">
            <h2 id="profile-details-title">Account details</h2>
            <dl>
              <div>
                <dt><Mail size={19} aria-hidden="true" /> Email address</dt>
                <dd>{user?.email}</dd>
              </div>
              <div>
                <dt><Phone size={19} aria-hidden="true" /> Phone</dt>
                <dd>{user?.phone || 'Not set'}</dd>
              </div>
              <div>
                <dt><Shield size={19} aria-hidden="true" /> Account role</dt>
                <dd><span className="badge badge-secondary">{user?.role === 'ADMIN' ? 'Admin' : 'Customer'}</span></dd>
              </div>
            </dl>
          </section>
        </div>}

        {security && <div id="account-security" className={`account-security${admin ? ' admin-account-security' : ''}`}>
          {/* Change Password Card */}
          <div className="glass-card">
            <h2 className="security-card-title">
              <KeyRound size={20} aria-hidden="true" />
              Change password
            </h2>
            <p className="security-card-description">
              Change the password you use to sign in.
            </p>

            <form noValidate onSubmit={handleChangePassword} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              <div className="form-group" style={{ marginBottom: 0 }}>
                <label className="form-label" htmlFor="settings-current-password">Current Password</label>
                <div style={{ position: 'relative' }}>
                  <input
                    id="settings-current-password"
                    autoComplete="current-password"
                    type={showOldPw ? 'text' : 'password'}
                    className="form-input"
                    placeholder="Enter current password"
                    value={oldPassword}
                    onChange={(e) => setOldPassword(e.target.value)}
                    required
                    style={{ paddingRight: 40 }}
                    {...validation.field('settings-current-password')}
                  />
                  <button type="button" className="security-visibility" aria-label={`${showOldPw ? 'Hide' : 'Show'} current password`} onClick={() => setShowOldPw(!showOldPw)}>
                    {showOldPw ? <EyeOff size={16} /> : <Eye size={16} />}
                  </button>
                </div>
                <FieldError id="settings-current-password" message={validation.errors['settings-current-password']} />
              </div>

              <div className="form-group" style={{ marginBottom: 0 }}>
                <label className="form-label" htmlFor="settings-new-password">New Password</label>
                <div style={{ position: 'relative' }}>
                  <input
                    id="settings-new-password"
                    autoComplete="new-password"
                    type={showNewPw ? 'text' : 'password'}
                    className="form-input"
                    placeholder="Minimum 8 characters"
                    minLength={8}
                    maxLength={100}
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    required
                    style={{ paddingRight: 40 }}
                    {...validation.field('settings-new-password')}
                  />
                  <button type="button" className="security-visibility" aria-label={`${showNewPw ? 'Hide' : 'Show'} new password`} onClick={() => setShowNewPw(!showNewPw)}>
                    {showNewPw ? <EyeOff size={16} /> : <Eye size={16} />}
                  </button>
                </div>
                <FieldError id="settings-new-password" message={validation.errors['settings-new-password']} />
              </div>

              <div className="form-group" style={{ marginBottom: 0 }}>
                <label className="form-label" htmlFor="settings-confirm-password">Confirm New Password</label>
                <div style={{ position: 'relative' }}>
                  <input
                    id="settings-confirm-password"
                    autoComplete="new-password"
                    type={showConfirmPw ? 'text' : 'password'}
                    className="form-input"
                    placeholder="Re-enter new password"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    required
                    style={{ paddingRight: 40 }}
                    {...validation.field('settings-confirm-password')}
                  />
                  <button type="button" className="security-visibility" aria-label={`${showConfirmPw ? 'Hide' : 'Show'} confirm new password`} onClick={() => setShowConfirmPw(!showConfirmPw)}>
                    {showConfirmPw ? <EyeOff size={16} /> : <Eye size={16} />}
                  </button>
                </div>
                <FieldError id="settings-confirm-password" message={validation.errors['settings-confirm-password']} />
              </div>

              <button type="submit" className="btn btn-primary btn-full" disabled={submitting} style={{ height: 40, marginTop: 4 }}>
                {submitting ? <><span className="spinner"></span> Saving…</> : 'Save new password'}
              </button>
            </form>
          </div>

          {/* Transaction PIN Card */}
          {!admin && <div className="glass-card">
            <h2 className="security-card-title">
              <Lock size={20} aria-hidden="true" />
              {user?.hasTransactionPin ? 'Change PIN' : 'Set up a PIN'}
            </h2>
            <p className="security-card-description">
              {user?.hasTransactionPin 
                ? 'Use your PIN to confirm when you send money, withdraw it, or pay a bill.' 
                : 'Choose a 6-digit PIN to confirm when you send money, withdraw it, or pay a bill.'}
            </p>

            {!user?.hasTransactionPin ? (
              <form noValidate onSubmit={handleSetPin} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label className="form-label" htmlFor="settings-pin">Setup 6-digit PIN</label>
                  <div style={{ position: 'relative' }}>
                    <input
                      id="settings-pin"
                      inputMode="numeric" autoComplete="off"
                      type={showPin ? 'text' : 'password'}
                      className="form-input"
                      placeholder="e.g. 123456"
                      value={pin}
                      onChange={(e) => setPin(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      required
                      maxLength={6}
                      pattern="\d{6}"
                      style={{ paddingRight: 40 }}
                      {...validation.field('settings-pin')}
                    />
                    <button type="button" className="security-visibility" aria-label={`${showPin ? 'Hide' : 'Show'} setup 6-digit pin`} onClick={() => setShowPin(!showPin)}>
                      {showPin ? <EyeOff size={16} /> : <Eye size={16} />}
                    </button>
                  </div>
                  <FieldError id="settings-pin" message={validation.errors['settings-pin']} />
                </div>

                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label className="form-label" htmlFor="settings-confirm-pin">Confirm 6-digit PIN</label>
                  <div style={{ position: 'relative' }}>
                    <input
                      id="settings-confirm-pin"
                      inputMode="numeric" autoComplete="off"
                      type={showConfirmPin ? 'text' : 'password'}
                      className="form-input"
                      placeholder="Re-enter 6-digit PIN"
                      value={confirmPin}
                      onChange={(e) => setConfirmPin(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      required
                      maxLength={6}
                      pattern="\d{6}"
                      style={{ paddingRight: 40 }}
                      {...validation.field('settings-confirm-pin')}
                    />
                    <button type="button" className="security-visibility" aria-label={`${showConfirmPin ? 'Hide' : 'Show'} confirm 6-digit pin`} onClick={() => setShowConfirmPin(!showConfirmPin)}>
                      {showConfirmPin ? <EyeOff size={16} /> : <Eye size={16} />}
                    </button>
                  </div>
                  <FieldError id="settings-confirm-pin" message={validation.errors['settings-confirm-pin']} />
                </div>

                <button type="submit" className="btn btn-primary btn-full" disabled={pinSubmitting} style={{ height: 40, marginTop: 4 }}>
                  {pinSubmitting ? <><span className="spinner"></span> Saving PIN…</> : 'Save PIN'}
                </button>
              </form>
            ) : (
              <form noValidate onSubmit={handleChangePin} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label className="form-label" htmlFor="settings-current-pin">Current PIN</label>
                  <div style={{ position: 'relative' }}>
                    <input
                      id="settings-current-pin"
                      inputMode="numeric" autoComplete="off"
                      type={showOldPin ? 'text' : 'password'}
                      className="form-input"
                      placeholder="Enter 6-digit current PIN"
                      value={oldPin}
                      onChange={(e) => setOldPin(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      required
                      maxLength={6}
                      pattern="\d{6}"
                      style={{ paddingRight: 40 }}
                      {...validation.field('settings-current-pin')}
                    />
                    <button type="button" className="security-visibility" aria-label={`${showOldPin ? 'Hide' : 'Show'} current PIN`} onClick={() => setShowOldPin(!showOldPin)}>
                      {showOldPin ? <EyeOff size={16} /> : <Eye size={16} />}
                    </button>
                  </div>
                  <FieldError id="settings-current-pin" message={validation.errors['settings-current-pin']} />
                </div>

                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label className="form-label" htmlFor="settings-new-pin">New PIN</label>
                  <div style={{ position: 'relative' }}>
                    <input
                      id="settings-new-pin"
                      inputMode="numeric" autoComplete="off"
                      type={showNewPin ? 'text' : 'password'}
                      className="form-input"
                      placeholder="Enter 6-digit new PIN"
                      value={newPin}
                      onChange={(e) => setNewPin(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      required
                      maxLength={6}
                      pattern="\d{6}"
                      style={{ paddingRight: 40 }}
                      {...validation.field('settings-new-pin')}
                    />
                    <button type="button" className="security-visibility" aria-label={`${showNewPin ? 'Hide' : 'Show'} new PIN`} onClick={() => setShowNewPin(!showNewPin)}>
                      {showNewPin ? <EyeOff size={16} /> : <Eye size={16} />}
                    </button>
                  </div>
                  <FieldError id="settings-new-pin" message={validation.errors['settings-new-pin']} />
                </div>

                <div className="form-group" style={{ marginBottom: 0 }}>
                  <label className="form-label" htmlFor="settings-confirm-new-pin">Confirm New PIN</label>
                  <div style={{ position: 'relative' }}>
                    <input
                      id="settings-confirm-new-pin"
                      inputMode="numeric" autoComplete="off"
                      type={showConfirmNewPin ? 'text' : 'password'}
                      className="form-input"
                      placeholder="Re-enter 6-digit new PIN"
                      value={confirmNewPin}
                      onChange={(e) => setConfirmNewPin(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      required
                      maxLength={6}
                      pattern="\d{6}"
                      style={{ paddingRight: 40 }}
                      {...validation.field('settings-confirm-new-pin')}
                    />
                    <button type="button" className="security-visibility" aria-label={`${showConfirmNewPin ? 'Hide' : 'Show'} confirm new pin`} onClick={() => setShowConfirmNewPin(!showConfirmNewPin)}>
                      {showConfirmNewPin ? <EyeOff size={16} /> : <Eye size={16} />}
                    </button>
                  </div>
                  <FieldError id="settings-confirm-new-pin" message={validation.errors['settings-confirm-new-pin']} />
                </div>

                <button type="submit" className="btn btn-primary btn-full" disabled={pinSubmitting} style={{ height: 40, marginTop: 4 }}>
                  {pinSubmitting ? <><span className="spinner"></span> Saving PIN…</> : 'Save new PIN'}
                </button>
              </form>
            )}
          </div>}

        </div>}
      </div>
    </div>
  );
}
