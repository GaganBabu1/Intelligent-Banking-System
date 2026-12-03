import { Link } from 'react-router-dom';
import Brand from './Brand';
import '../styles/Welcome.css';

const Welcome = () => (
  <main className="welcome-page">
    <header className="welcome-nav">
      <div className="welcome-nav-inner">
        <Link className="brand-link" to="/" aria-label="BankHub home">
          <Brand />
        </Link>
        <nav className="welcome-links" aria-label="Main navigation">
          <a href="#overview">Overview</a>
          <a href="#security">Security</a>
          <a href="#support">Support</a>
        </nav>
        <div className="welcome-nav-actions">
          <Link className="button button-secondary" to="/login">Login</Link>
          <Link className="button button-primary" to="/register">Get Started</Link>
        </div>
      </div>
    </header>

    <section className="welcome-hero" id="overview">
      <div className="hero-copy">
        <p className="eyebrow"><span className="eyebrow-dot" /> PRIVATE-GRADE BANKING</p>
        <h1>Private-grade control over every rupee.</h1>
        <p className="hero-description">
          BankHub gives you instant account creation, real-time balance verification,
          and complete transaction visibility—engineered for speed and security.
        </p>
        <div className="hero-actions">
          <Link className="button button-primary" to="/register">Create Account</Link>
          <Link className="button button-secondary" to="/login">Sign In</Link>
        </div>
      </div>

      <section className="account-preview" id="security" aria-label="Account preview">
        <div className="preview-heading">
          <div>
            <p className="preview-label">Account Status</p>
            <p className="account-state"><span className="status-dot" /> ACTIVE</p>
          </div>
          <span className="audit-badge">Security Audit</span>
        </div>
        <div className="preview-divider" />
        <div className="balance-block">
          <p className="preview-label">Total Balance</p>
          <p className="balance-value">₹1,50,000.00</p>
        </div>
        <div className="limit-block">
          <div className="limit-heading">
            <p className="preview-label">Daily Transfer Limit</p>
            <p className="limit-value">₹5,00,000</p>
          </div>
          <div className="limit-track" role="img" aria-label="Daily transfer limit usage preview">
            <span />
          </div>
          <p className="limit-caption">Transfer controls active</p>
        </div>
        <div className="preview-footer">
          <span className="ledger-icon" aria-hidden="true">✓</span>
          <span>Ledger verified just now</span>
          <span className="live-indicator">LIVE</span>
        </div>
      </section>
    </section>

    <section className="spec-strip" id="support" aria-label="BankHub features">
      <div className="spec-item">
        <span className="spec-index">01</span>
        <div><h2>Instant Setup</h2><p>Get active in minutes</p></div>
      </div>
      <div className="spec-item">
        <span className="spec-index">02</span>
        <div><h2>Multi-Layer Security</h2><p>End-to-end encryption</p></div>
      </div>
      <div className="spec-item">
        <span className="spec-index">03</span>
        <div><h2>Real-time Verification</h2><p>Instant balance and ledger updates</p></div>
      </div>
    </section>
    <footer className="welcome-footer">
      <Brand />
      <p>Private-grade control, built around you.</p>
    </footer>
  </main>
);

export default Welcome;
