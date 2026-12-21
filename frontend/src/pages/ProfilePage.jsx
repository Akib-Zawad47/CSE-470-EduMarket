import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import '../styles/corePages.css';

const QUICK_LINKS_BY_ROLE = {
  ADMIN: [
    { to: '/workspace', title: 'RBAC Workspace', desc: 'Inspect role boundaries & permissions' },
    { to: '/analytics', title: 'Growth Analytics', desc: 'Trends, funnel, ads & CSV/PDF reports' },
    { to: '/notifications', title: 'Broadcast Center', desc: 'Send targeted alerts & segments' },
    { to: '/leads/kanban', title: 'Lead Pipeline', desc: 'Manage acquisition stages' },
    { to: '/builder', title: 'Landing Builder', desc: 'Create promo landing pages' },
    { to: '/invoices', title: 'Invoices', desc: 'Review revenue & PDF receipts' },
  ],
  INSTRUCTOR: [
    { to: '/builder', title: 'Landing Builder', desc: 'Assemble course promo pages' },
    { to: '/instructors', title: 'Instructor Directory', desc: 'View & edit public portfolios' },
    { to: '/messages', title: 'Direct Messages', desc: 'Reply to student inquiries' },
    { to: '/analytics', title: 'Course Analytics', desc: 'Track course funnel & trends' },
    { to: '/benchmarks', title: 'Price Benchmarks', desc: 'Compare market prices' },
    { to: '/courses', title: 'Course Catalog', desc: 'Browse all published courses' },
  ],
  STUDENT: [
    { to: '/student-portal', title: 'Student Portal', desc: 'Dashboard & saved wishlist' },
    { to: '/courses', title: 'Browse Courses', desc: 'Explore catalog & pricing' },
    { to: '/recommendations', title: 'Recommendations', desc: 'AI-matched course suggestions' },
    { to: '/chatbot', title: 'EduBot Advisor', desc: 'Ask questions about courses' },
    { to: '/checkout', title: 'Checkout', desc: 'Apply coupons & redeem points' },
    { to: '/referrals', title: 'Referrals & Rewards', desc: 'Invite friends & earn points' },
  ],
  AFFILIATE: [
    { to: '/affiliates', title: 'Affiliate Tracking', desc: 'Monitor clicks & commissions' },
    { to: '/messages', title: 'Direct Messages', desc: 'Contact instructors & support' },
    { to: '/courses', title: 'Course Catalog', desc: 'Find courses to promote' },
    { to: '/chatbot', title: 'EduBot Advisor', desc: 'Ask questions about courses' },
  ],
};

export default function ProfilePage() {
  const { user, isAuthenticated, logout } = useAuth();
  const navigate = useNavigate();

  function handleSignOut() {
    logout();
    navigate('/login');
  }

  if (!isAuthenticated || !user) {
    return (
      <div className="em-auth-page">
        <div className="em-auth-shell-single">
          <div className="em-auth-card">
            <span className="em-auth-eyebrow">Profile</span>
            <h1>Sign in to view your profile</h1>
            <p className="em-auth-subtitle">
              Your EduMarket profile displays your account details and quick shortcuts.
            </p>
            <div className="em-auth-actions">
              <Link to="/login" className="em-btn-primary">
                Sign In
              </Link>
              <Link to="/register" className="em-btn-secondary">
                Register Account
              </Link>
            </div>
          </div>
        </div>
      </div>
    );
  }

  const initial = (user.name || 'U').charAt(0).toUpperCase();
  const quickLinks = QUICK_LINKS_BY_ROLE[user.role] || QUICK_LINKS_BY_ROLE.STUDENT;

  return (
    <div className="em-page">
      <section className="em-profile-hero">
        <div className="em-profile-identity">
          <div className="em-profile-avatar">{initial}</div>
          <div>
            <h1>{user.name}</h1>
            <p>
              {user.email} &middot; <strong>{user.role}</strong>
            </p>
          </div>
        </div>
        <div className="em-auth-actions" style={{ marginTop: 0 }}>
          {user.role === 'ADMIN' && (
            <Link to="/workspace" className="em-btn-secondary">
              Open RBAC Workspace
            </Link>
          )}
          <button type="button" className="em-btn-danger-soft" onClick={handleSignOut}>
            Sign Out
          </button>
        </div>
      </section>

      <div className="em-profile-grid" style={{ gridTemplateColumns: '1fr' }}>
        <section className="em-section-card">
          <h2>Account Details</h2>
          <dl className="em-detail-list">
            <div className="em-detail-item">
              <dt className="em-detail-label">User ID</dt>
              <dd className="em-detail-value">#{user.userId}</dd>
            </div>
            <div className="em-detail-item">
              <dt className="em-detail-label">Full Name</dt>
              <dd className="em-detail-value">{user.name}</dd>
            </div>
            <div className="em-detail-item">
              <dt className="em-detail-label">Email</dt>
              <dd className="em-detail-value">{user.email}</dd>
            </div>
          </dl>
        </section>
      </div>

      <section className="em-section-card" style={{ marginTop: 20 }}>
        <h2>Quick Links for {user.role}</h2>
        <div className="em-quick-links">
          {quickLinks.map((item) => (
            <Link key={item.to} to={item.to} className="em-quick-link-card">
              <strong>{item.title}</strong>
              <span>{item.desc}</span>
            </Link>
          ))}
        </div>
      </section>
    </div>
  );
}