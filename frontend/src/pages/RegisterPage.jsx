import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import '../styles/corePages.css';

const ROLES = ['STUDENT', 'INSTRUCTOR', 'ADMIN', 'AFFILIATE'];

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
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');

    if (password.length < 6) {
      setError('Password must be at least 6 characters long.');
      return;
    }
    if (password !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    setSubmitting(true);
    try {
      await register({
        name: name.trim(),
        email: email.trim(),
        password,
        phone: phone.trim(),
        role,
        major: role === 'STUDENT' ? major.trim() : undefined,
        bio: role === 'INSTRUCTOR' ? bio.trim() : undefined,
      });
      navigate('/workspace', { replace: true });
    } catch (err) {
      setError(err.message || 'Registration failed. Please try again.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="em-auth-page">
      <div className="em-auth-shell-single">
        <section className="em-auth-card">
          <span className="em-auth-eyebrow">Create Account</span>
          <h1>Join EduMarket</h1>
          <p className="em-auth-subtitle">
            Register as a Student, Instructor, Affiliate, or Admin to unlock your dedicated workspace.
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
                  {ROLES.map((r) => (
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
                  placeholder="Min. 6 characters"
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
              {submitting ? 'Creating account...' : 'Create Account'}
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
