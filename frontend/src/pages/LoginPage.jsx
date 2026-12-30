import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { getDefaultRouteForRole } from '../services/authService';
import '../styles/corePages.css';

export default function LoginPage() {
  const { user, isAuthenticated, login, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const requestedFrom = location.state?.from;

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      const authData = await login(email.trim(), password);
      const fallbackRoute = getDefaultRouteForRole(authData?.role);
      const target =
        requestedFrom &&
        requestedFrom !== '/login' &&
        requestedFrom !== '/register' &&
        requestedFrom !== '/admin/login'
          ? requestedFrom
          : fallbackRoute;
      navigate(target, { replace: true });
    } catch (err) {
      setError(err.message || 'Invalid email or password.');
    } finally {
      setSubmitting(false);
    }
  }

  if (isAuthenticated && user) {
    const defaultRoute = getDefaultRouteForRole(user.role);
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
              <Link to={defaultRoute} className="em-btn-primary">
                Open Dashboard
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
      <div className="em-auth-shell-single">
        <section className="em-auth-card">
          <span className="em-auth-eyebrow">EduMarket Account</span>
          <h1>Sign In</h1>
          <p className="em-auth-subtitle">
            Sign in with your approved EduMarket account to access your role-scoped workspace.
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

          <div
            style={{
              marginTop: '20px',
              paddingTop: '16px',
              borderTop: '1px solid #e2e8f0',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '12px',
              flexWrap: 'wrap',
            }}
          >
            <span style={{ fontSize: '13px', color: '#64748b' }}>
              Platform administrator?
            </span>
            <Link to="/admin/login" className="em-btn-secondary">
              Admin Login &rarr;
            </Link>
          </div>
        </section>
      </div>
    </div>
  );
}
