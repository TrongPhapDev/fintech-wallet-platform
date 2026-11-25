import './landing.css';
import { useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight, ArrowUpRight, History, PiggyBank, Receipt, ShieldCheck, Wallet } from 'lucide-react';
import SiteFooter from '../components/SiteFooter';
import { useAuth } from '../context/AuthContext';

const features = [
  { title: 'Send money between wallets', description: 'Look up recipients by wallet number and review the amount before confirming.', icon: ArrowUpRight },
  { title: 'Track transactions', description: 'See the status, reference, and receipt for each transaction.', icon: History },
  { title: 'Pay bills', description: 'Try a practice bill payment using your wallet balance.', icon: Receipt },
  { title: 'Set money aside', description: 'Move money between your main wallet and savings as needed.', icon: PiggyBank },
];

export default function Landing() {
  const { isAuthenticated, isAdmin } = useAuth();
  const photoStage = useRef(null);

  useEffect(() => {
    const stage = photoStage.current;
    const motion = window.matchMedia('(prefers-reduced-motion: reduce)');
    let frame = 0;

    function update() {
      frame = 0;
      if (motion.matches) return;
      const { top, height } = stage.getBoundingClientRect();
      const viewportHeight = stage.firstElementChild.clientHeight;
      const scrollOffset = window.scrollY;
      const stageStart = top + scrollOffset;
      const revealEnd = Math.max(1, stageStart + (height - viewportHeight) * 0.82);
      const progress = Math.max(0, Math.min(1, scrollOffset / revealEnd));
      stage.style.setProperty('--photo-reveal', progress);
    }

    function schedule() {
      if (!frame) frame = requestAnimationFrame(update);
    }

    update();
    window.addEventListener('scroll', schedule, { passive: true });
    window.addEventListener('resize', schedule);
    motion.addEventListener('change', schedule);
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener('scroll', schedule);
      window.removeEventListener('resize', schedule);
      motion.removeEventListener('change', schedule);
    };
  }, []);

  return (
    <div className="landing">
      <header className="public-header">
        <div className="site-width public-header-inner">
          <Link className="site-brand" to="/"><Wallet size={24} /> FintechPay</Link>
          <nav aria-label="Main navigation"><a href="#features">Features</a><Link to="/help">Help</Link></nav>
          <div className="public-actions">
            <Link className="btn btn-outline" to="/login">Sign in</Link>
            <Link className="btn btn-primary" to="/register">Sign up</Link>
          </div>
        </div>
      </header>
      <main>
        <section className="landing-hero">
          <div className="site-width landing-intro">
            <h1>Send money with ease.<br />See where it goes.</h1>
            <p>Split a bill, pay for essentials, and keep track of every transaction in one wallet.</p>
          </div>
          <div className="landing-photo-stage" ref={photoStage}>
            <div className="landing-photo-sticky">
              <div className="landing-photo-frame">
                <div className="landing-photo-brand" aria-hidden="true">
                  <Wallet size={24} strokeWidth={2.2} />
                  <span>FintechPay</span>
                </div>
                <div className="landing-photo-media">
                  <img className="landing-photo" src="/landing-friends.jpg" width="1536" height="1024"
                    alt="Three friends looking at a phone over lunch" fetchPriority="high" />
                  <p className="landing-photo-caption">Split the bill with friends</p>
                </div>
              </div>
            </div>
          </div>
        </section>
        <div className="site-width landing-stories">
          <section className="landing-story">
            <div className="landing-story-copy">
              <h2>Pay bills from your wallet</h2>
              <p>Choose a bill type, enter your customer ID, and review the amount before paying.</p>
              <Link className="btn btn-outline" to={isAuthenticated && !isAdmin ? '/bills' : '/login'} state={{ walletDestination: '/bills' }}>
                Go to bill payments <ArrowRight size={16} />
              </Link>
            </div>
            <img src="/landing-bills.jpg" width="1086" height="1448" loading="lazy" decoding="async"
              alt="A phone and bills on a table by a window" />
          </section>
          <section className="landing-story landing-story-reversed">
            <div className="landing-story-copy">
              <h2>Save for what’s next</h2>
              <p>Move money from your main wallet to savings and check your savings balance anytime.</p>
              <Link className="btn btn-outline" to={isAuthenticated && !isAdmin ? '/savings' : '/login'} state={{ walletDestination: '/savings' }}>
                Go to savings <ArrowRight size={16} />
              </Link>
            </div>
            <img src="/landing-savings.jpg" width="1086" height="1448" loading="lazy" decoding="async"
              alt="A person using their phone by a café window" />
          </section>
        </div>
        <section id="features" className="site-width landing-section">
          <h2>One wallet for everyday spending</h2>
          <div className="feature-grid">
            {features.map(({ title, description, icon: Icon }) => (
              <article key={title}><Icon size={25} /><h3>{title}</h3><p>{description}</p></article>
            ))}
          </div>
        </section>
        <section id="security" className="landing-security">
          <div className="site-width landing-section security-layout">
            <div><ShieldCheck size={28} /><h2>Review before you send</h2></div>
            <div>
              <p>Check the recipient and amount, then confirm with your 6-digit PIN. You can check the result in Activity.</p>
              <Link className="landing-text-link" to="/security">Learn about account security <ArrowRight size={16} /></Link>
            </div>
          </div>
        </section>
      </main>
      <SiteFooter />
    </div>
  );
}
