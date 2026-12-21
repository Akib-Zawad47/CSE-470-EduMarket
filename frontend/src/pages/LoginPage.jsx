import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import '../styles/corePages.css';

const DEMO_ACCOUNTS = [
  { role: 'ADMIN', label: 'Admin', email: 'admin@edumarket.test', password: 'EduMarket123!' },
  { role: 'INSTRUCTOR', label: 'Instructor', email: 'rahim@edumarket.test', password: 'EduMarket123!' },
  { role: 'STUDENT', label: 'Student', email: 'tanvir@edumarket.test', password: 'EduMarket123!' },
  { role: 'AFFILIATE', label: 'Affiliate', email: 'kabir@edumarket.test', password: 'EduMarket123!' },
];

export default function LoginPage() {
  const { user, isAuthenticated, login, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const redirectTo = location.state?.from || '/workspace';

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await login(email.trim(), password);
      navigate(redirectTo, { replace: true });
    } catch (err) {
      setError(err.message || 'Invalid email or password.');
    } finally {
      setSubmitting(false);
    }
  }

  function fillDemo(account) {
    setEmail(account.email);
    setPassword(account.password);
    setError('');
  }

  if (isAuthenticated && user) {
    return (
      <div className="em-auth-page">
        <div className="em-auth-shell-single">
          <div className="em-auth-card">
            <span className="em-auth-eyebrow">Active Session</span>
            <h1>You are signed in</h1>
            <p className="em-auth-subtitle">
              Signed in as <strong>{user.name}</strong> ({user.role}) — {user.email}.
            </p>
            <div className="em-auth-actions">
              <Link to="/workspace" className="em-btn-primary">
                Open Workspace
              </Link>
              <Link to="/profile" className="em-btn-secondary">
                My Profile
              </Link>
              <button type="button" className="em-btn-danger-soft" onClick={logout}>
                Sign Out
              </button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="em-auth-page">
      <div className="em-auth-shell">
        <section className="em-auth-card">
          <span className="em-auth-eyebrow">EduMarket Account</span>
          <h1>Sign In</h1>
          <p className="em-auth-subtitle">
            Access your role-isolated workspace, courses, messages, and growth tools.
          </p>

          {error && <div className="em-alert-error">{error}</div>}

          <form onSubmit={handleSubmit} className="em-auth-form">
            <div className="em-field">
              <label htmlFor="login-email">Email Address</label>
              <input
                id="login-email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@edumarket.test"
                required
                autoComplete="email"
              />
            </div>

            <div className="em-field">
              <label htmlFor="login-password">Password</label>
              <input
                id="login-password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Enter your password"
                required
                autoComplete="current-password"
              />
            </div>

            <button type="submit" className="em-btn-primary" disabled={submitting}>
              {submitting ? 'Signing in...' : 'Sign In'}
            </button>
          </form>

          <p className="em-auth-footer-text">
            Don&apos;t have an account? <Link to="/register">Create an account</Link>
          </p>
        </section>

        <aside className="em-demo-panel">
          <h2>Demo Accounts</h2>
          <p>
            Click any seeded account from <code>database/data.sql</code> to auto-fill credentials for quick testing and live demos.
          </p>
          <div className="em-demo-grid">
            {DEMO_ACCOUNTS.map((acct) => (
              <button
                key={acct.email}
                type="button"
                className="em-demo-btn"
                onClick={() => fillDemo(acct)}
              >
                <span className="em-demo-role">{acct.label}</span>
                <span className="em-demo-email">{acct.email}</span>
                <span className="em-demo-creds">password: {acct.password}</span>
              </button>
            ))}
          </div>
        </aside>
      </div>
    </div>
  );
}
