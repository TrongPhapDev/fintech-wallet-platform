import { useEffect, useRef } from 'react';
import { ArrowLeft, ArrowRight, CircleHelp, ShieldCheck, Wallet } from 'lucide-react';
import { Link } from 'react-router-dom';
import SiteFooter from '../components/SiteFooter';
import { useAuth } from '../context/AuthContext';

const pages = {
  about: {
    title: 'About FintechPay',
    introduction: 'Check your balance, send money, and track your wallet activity in one place.',
    icon: Wallet,
    sections: [
      ['Send money between wallets', 'Enter the recipient’s wallet number and review the details before confirming with your 6-digit PIN.'],
      ['Track activity', 'Find transactions by reference, note, or wallet number. Open a transaction to check its status and details.'],
      ['Manage your balance', 'Check your wallet balance, move money into savings, or review past bill payments.'],
    ],
  },
  help: {
    title: 'Help',
    introduction: 'Find answers to common questions about using your wallet.',
    icon: CircleHelp,
    sections: [
      ['Where is my wallet number?', 'Open Overview to find your wallet number alongside your balance. Use the copy button to copy it.'],
      ['What should I do if a payment or transfer is still in progress?', 'Open Activity to check the status. Wait for it to finish before trying again.'],
      ['How do I save a receipt?', 'Open a transaction in Activity and choose Print receipt. In the print dialog, select Save as PDF.'],
      ['Where do I set my PIN?', 'Open Settings, then choose Password and PIN.'],
    ],
  },
  security: {
    title: 'Account security',
    introduction: 'Keep your sign-in details private and review transactions before you confirm them.',
    icon: ShieldCheck,
    sections: [
      ['Password and PIN', 'Use Account settings to update your password or set or change your PIN. Keep both private.'],
      ['Verify the recipient', 'Check the name, wallet number, and amount on the review screen before entering your PIN.'],
      ['Using a shared device', 'Sign out after using your wallet. To look up a transaction, use its reference in Activity.'],
    ],
  },
};

export default function Information({ page }) {
  const { isAuthenticated, isAdmin } = useAuth();
  const heading = useRef(null);
  const { title, introduction, icon: Icon, sections } = pages[page];
  const home = isAdmin ? '/admin' : isAuthenticated ? '/dashboard' : '/';
  const action = isAuthenticated && page === 'security'
    ? (isAdmin ? '/admin/settings/security' : '/settings/security') : isAuthenticated ? home : '/login';
  const actionLabel = isAuthenticated && page === 'security' ? 'Open account settings'
    : isAdmin ? 'Open admin area' : isAuthenticated ? 'Open wallet' : 'Sign in';

  useEffect(() => {
    window.scrollTo(0, 0);
    heading.current?.focus({ preventScroll: true });
  }, [page]);

  return (
    <div className="information-page">
      <header className="public-header">
        <div className="site-width public-header-inner">
          <Link className="site-brand" to={home}><Wallet size={24} /> FintechPay</Link>
          <div className="public-actions"><Link className="btn btn-outline" to={action}>{actionLabel}<ArrowRight size={16} /></Link></div>
        </div>
      </header>
      <main>
        <section className="information-hero">
          <div className="site-width information-content">
            <Link className="information-back" to={home}><ArrowLeft size={16} />{isAuthenticated ? 'Back to overview' : 'Back to home'}</Link>
            <Icon size={32} aria-hidden="true" />
            <h1 ref={heading} tabIndex={-1}>{title}</h1>
            <p>{introduction}</p>
          </div>
        </section>
        <div className="site-width information-content information-sections">
          {sections.map(([name, description]) => page === 'help' ? (
            <details key={name}><summary>{name}</summary><p>{description}</p></details>
          ) : (
            <section key={name}><h2>{name}</h2><p>{description}</p></section>
          ))}
        </div>
      </main>
      <SiteFooter authenticated={isAuthenticated && !isAdmin} />
    </div>
  );
}
