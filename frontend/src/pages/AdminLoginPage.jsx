import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { getDefaultRouteForRole } from '../services/authService';
import '../styles/corePages.css';

export default function AdminLoginPage() {
  const { user, isAuthenticated, adminLogin, logout } = useAuth();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await adminLogin(email.trim(), password);
      navigate('/admin', { replace: true });
    } catch (err) {
      setError(err.message || 'Administrator authentication failed.');
    } finally {
      setSubmitting(false);
    }
  }

  if (isAuthenticated && user) {
    const isAdmin = String(user.role || '').toUpperCase() === 'ADMIN';
    if (isAdmin) {
      return (
        <div className="em-auth-page">
          <div className="em-auth-shell-single">
            <div className="em-auth-card">
              <span className="em-auth-eyebrow">Administrator Session</span>
              <h1>Signed in as Administrator</h1>
              <p className="em-auth-subtitle">
                Authenticated as <strong>{user.name}</strong> ({user.email}).
              </p>
              <div className="em-auth-actions">
                <Link to="/admin" className="em-btn-primary">
                  Open Admin Portal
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
          <div className="em-auth-card">
            <span className="em-auth-eyebrow">Restricted Area</span>
            <h1>Administrator Access Required</h1>
            <p className="em-auth-subtitle">
              You are currently signed in as <strong>{user.name}</strong> ({user.role}).
              Ordinary marketplace accounts cannot access the Admin Portal.
            </p>
            <div className="em-auth-actions">
              <Link to={getDefaultRouteForRole(user.role)} className="em-btn-primary">
                Return to My Dashboard
              </Link>
              <button type="button" className="em-btn-danger-soft" onClick={logout}>
                Sign Out to Switch Account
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
          <span className="em-auth-eyebrow">Restricted Portal</span>
          <h1>Admin Login</h1>
          <p className="em-auth-subtitle">
            Sign in with your provisioned administrator account to manage user approvals,
            course submissions, accounts, and platform monitoring.
          </p>

          {error && <div className="em-alert-error">{error}</div>}

          <form onSubmit={handleSubmit} className="em-auth-form">
            <div className="em-field">
              <label htmlFor="admin-email">Administrator Email</label>
              <input
                id="admin-email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="admin@yourdomain.com"
                required
                autoComplete="email"
              />
            </div>

            <div className="em-field">
              <label htmlFor="admin-password">Password</label>
              <input
                id="admin-password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Enter administrator password"
                required
                autoComplete="current-password"
              />
            </div>

            <button type="submit" className="em-btn-primary" disabled={submitting}>
              {submitting ? 'Verifying administrator...' : 'Sign In to Admin Portal'}
            </button>
          </form>

          <p className="em-auth-footer-text">
            Looking for Student, Instructor, or Affiliate login?{' '}
            <Link to="/login">Standard Sign In</Link>
          </p>
        </section>
      </div>
    </div>
  );
}
