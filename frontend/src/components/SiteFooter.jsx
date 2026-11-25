import { ArrowUpRight, Mail, Phone } from 'lucide-react';
import { Link, NavLink } from 'react-router-dom';

export default function SiteFooter({ authenticated = false }) {
  return (
    <footer className="site-footer">
      <div className="site-width site-footer-inner">
        <div className="footer-brand">
          <Link className="site-brand" to={authenticated ? '/dashboard' : '/'}>FintechPay</Link>
          <p>A digital wallet for everyday payments.</p>
        </div>
        <nav className="footer-links" aria-label="Explore FintechPay">
          <span className="footer-heading">Explore</span>
          <NavLink to="/about">About</NavLink>
          <NavLink to="/help">Help</NavLink>
          <NavLink to="/security">Security</NavLink>
        </nav>
        <nav className="footer-links" aria-label="FintechPay account">
          <span className="footer-heading">Account</span>
          {authenticated ? (
            <><Link to="/history">Activity</Link><Link to="/settings">Account settings</Link></>
          ) : (
            <><Link to="/login">Sign in</Link><Link to="/register">Create an account</Link></>
          )}
        </nav>
        <div className="footer-links footer-contact">
          <span className="footer-heading" id="footer-contact-heading">Contact</span>
          <address aria-labelledby="footer-contact-heading">
            <a href="mailto:letrongphap.work@gmail.com">
              <Mail size={16} aria-hidden="true" />
              <span>letrongphap.work@gmail.com</span>
            </a>
            <a href="tel:+84358059277">
              <Phone size={16} aria-hidden="true" />
              <span>0358059277</span>
            </a>
            <a href="https://github.com/TrongPhapDev" target="_blank" rel="noopener noreferrer" aria-label="github.com/TrongPhapDev (opens in a new tab)">
              <ArrowUpRight size={16} aria-hidden="true" />
              <span>github.com/TrongPhapDev</span>
            </a>
          </address>
        </div>
      </div>
    </footer>
  );
}
