import { AlertTriangle, Wallet } from 'lucide-react';
import { Link } from 'react-router-dom';

export default function AuthScreen({ title, error, alternateLabel, alternateTo, children }) {
  return (
    <div className="signin-page">
      <main className="signin-main">
        <section className="signin-card" aria-labelledby="auth-heading">
          <header className="signin-heading">
            <Link className="site-brand" to="/" aria-label="FintechPay home">
              <Wallet size={24} aria-hidden="true" /> FintechPay
            </Link>
            <h1 id="auth-heading">{title}</h1>
          </header>
          {error && <div className="alert alert-error" role="alert"><AlertTriangle size={16} /> {error}</div>}
          {children}
          <div className="signin-divider"><span>or</span></div>
          <Link className="btn btn-outline btn-full" to={alternateTo}>{alternateLabel}</Link>
        </section>
      </main>
      <footer className="signin-footer">
        <nav aria-label="FintechPay links">
          <Link to="/">Home</Link>
          <Link to="/about">About</Link>
          <Link to="/help">Help</Link>
          <Link to="/security">Security</Link>
        </nav>
      </footer>
    </div>
  );
}
