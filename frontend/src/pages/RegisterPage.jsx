import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { getDefaultRouteForRole } from '../services/authService';
import '../styles/corePages.css';

const PUBLIC_ROLES = ['STUDENT', 'INSTRUCTOR', 'AFFILIATE'];

export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [role, setRole] = useState('STUDENT');
  const [major, setMajor] = useState('Computer Science');
  const [bio, setBio] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState('');
  const [pendingNotice, setPendingNotice] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setPendingNotice(null);

    if (password.length < 8) {
      setError('Password must be at least 8 characters long.');
      return;
    }
    if (password !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    setSubmitting(true);
    try {
      const authData = await register({
        name: name.trim(),
        email: email.trim(),
        password,
        phone: phone.trim(),
        role,
        major: role === 'STUDENT' ? major.trim() : undefined,
        bio: role === 'INSTRUCTOR' ? bio.trim() : undefined,
      });
      if (authData?.token) {
        navigate(getDefaultRouteForRole(authData.role), { replace: true });
      } else {
        setPendingNotice({
          email: authData?.email || email.trim(),
          role: authData?.role || role,
          approvalStatus: authData?.approvalStatus || 'PENDING',
          message:
            authData?.message ||
            'Your registration has been submitted and is pending administrator approval.',
        });
      }
    } catch (err) {
      setError(err.message || 'Registration failed. Please try again.');
    } finally {
      setSubmitting(false);
    }
  }

  if (pendingNotice) {
    return (
      <div className="em-auth-page">
        <div className="em-auth-shell-single">
          <section className="em-auth-card">
            <span className="em-auth-eyebrow">Application Submitted</span>
            <h1>Pending Administrator Approval</h1>
            <p className="em-auth-subtitle">{pendingNotice.message}</p>
            <div
              style={{
                background: '#fffbeb',
                border: '1px solid #fde68a',
                color: '#92400e',
                borderRadius: '10px',
                padding: '14px 16px',
                fontSize: '14px',
                marginBottom: '18px',
              }}
            >
              <div>
                <strong>Account:</strong> {pendingNotice.email}
              </div>
              <div>
                <strong>Requested Role:</strong> {pendingNotice.role}
              </div>
              <div>
                <strong>Status:</strong> {pendingNotice.approvalStatus}
              </div>
            </div>
            <p style={{ fontSize: '13px', color: '#475569', marginBottom: '18px' }}>
              Protected features remain locked until an administrator reviews and approves your application. Once approved, sign in with your email and password.
            </p>
            <div className="em-auth-actions">
              <Link to="/login" className="em-btn-primary">
                Go to Sign In
              </Link>
              <Link to="/" className="em-btn-secondary">
                Return Home
              </Link>
            </div>
          </section>
        </div>
      </div>
    );
  }

  return (
    <div className="em-auth-page">
      <div className="em-auth-shell-single">
        <section className="em-auth-card">
          <span className="em-auth-eyebrow">Create Account</span>
          <h1>Join EduMarket</h1>
          <p className="em-auth-subtitle">
            Register as a Student, Instructor, or Affiliate. New applications are reviewed by an administrator before activation.
          </p>

          {error && <div className="em-alert-error">{error}</div>}

          <form onSubmit={handleSubmit} className="em-auth-form">
            <div className="em-field">
              <label htmlFor="reg-name">Full Name</label>
              <input
                id="reg-name"
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Ayesha Rahman"
                required
              />
            </div>

            <div className="em-field">
              <label htmlFor="reg-email">Email Address</label>
              <input
                id="reg-email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@edumarket.test"
                required
                autoComplete="email"
              />
            </div>

            <div className="em-auth-row">
              <div className="em-field">
                <label htmlFor="reg-role">Role</label>
                <select id="reg-role" value={role} onChange={(e) => setRole(e.target.value)}>
                  {PUBLIC_ROLES.map((r) => (
                    <option key={r} value={r}>
                      {r}
                    </option>
                  ))}
                </select>
              </div>

              <div className="em-field">
                <label htmlFor="reg-phone">Phone (optional)</label>
                <input
                  id="reg-phone"
                  type="text"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="017XXXXXXXX"
                />
              </div>
            </div>

            {role === 'STUDENT' && (
              <div className="em-field">
                <label htmlFor="reg-major">Major / Field of Study</label>
                <input
                  id="reg-major"
                  type="text"
                  value={major}
                  onChange={(e) => setMajor(e.target.value)}
                  placeholder="Computer Science"
                />
              </div>
            )}

            {role === 'INSTRUCTOR' && (
              <div className="em-field">
                <label htmlFor="reg-bio">Short Instructor Bio</label>
                <textarea
                  id="reg-bio"
                  rows={2}
                  value={bio}
                  onChange={(e) => setBio(e.target.value)}
                  placeholder="Briefly describe your teaching experience and expertise..."
                />
              </div>
            )}

            <div className="em-auth-row">
              <div className="em-field">
                <label htmlFor="reg-password">Password</label>
                <input
                  id="reg-password"
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Min. 8 characters"
                  required
                  autoComplete="new-password"
                />
              </div>

              <div className="em-field">
                <label htmlFor="reg-confirm">Confirm Password</label>
                <input
                  id="reg-confirm"
                  type="password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder="Re-enter password"
                  required
                  autoComplete="new-password"
                />
              </div>
            </div>

            <button type="submit" className="em-btn-primary" disabled={submitting}>
              {submitting ? 'Submitting application...' : 'Submit Registration'}
            </button>
          </form>

          <p className="em-auth-footer-text">
            Already have an account? <Link to="/login">Sign in</Link>
          </p>
        </section>
      </div>
    </div>
  );
}
