import { useEffect, useState } from 'react';
import {
  BrowserRouter,
  Link,
  NavLink,
  Navigate,
  Route,
  Routes,
  useLocation,
  useNavigate,
} from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import CourseRecommendationsPage from './components/CourseRecommendationsPage';
import InstructorListPage from './pages/InstructorListPage';
import InstructorPortfolioPage from './pages/InstructorPortfolioPage';
import MessagesPage from './pages/MessagesPage';
import RbacWorkspacePage from './pages/RbacWorkspacePage';
import LeadScoringPage from './pages/LeadScoringPage';
import LeadKanbanPage from './pages/LeadKanbanPage';
import PricePreviewPage from './pages/PricePreviewPage';
import ReferralRewardsPage from './pages/ReferralRewardsPage';
import AffiliateTrackingPage from './pages/AffiliateTrackingPage';
import CompetitorBenchmarkPage from './pages/CompetitorBenchmarkPage';
import AnalyticsDashboardPage from './pages/AnalyticsDashboardPage';
import LandingPageListPage from './pages/LandingPageListPage';
import LandingPageBuilderPage from './pages/LandingPageBuilderPage';
import LandingPageViewPage from './pages/LandingPageViewPage';
import CheckoutPage from './pages/CheckoutPage';
import InvoicesPage from './pages/InvoicesPage';
import NotificationCenterPage from './pages/NotificationCenterPage';
import StudentPortalPage from './pages/StudentPortalPage';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import ProfilePage from './pages/ProfilePage';
import CoursesPage from './pages/CoursesPage';
import ChatbotPage from './pages/ChatbotPage';
import BuilderRoleGuard from './components/BuilderRoleGuard';
import './App.css';
import './styles/unifiedTheme.css';

function NavIcon({ name }) {
  const props = {
    width: 16,
    height: 16,
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.85,
    strokeLinecap: 'round',
    strokeLinejoin: 'round',
    'aria-hidden': true,
  };

  switch (name) {
    case 'home':
      return (
        <svg {...props}>
          <path d="M3 10.5 12 3l9 7.5" />
          <path d="M5 10v10h14V10" />
        </svg>
      );
    case 'bot':
      return (
        <svg {...props}>
          <rect x="4" y="8" width="16" height="12" rx="3" />
          <path d="M12 4v4M8 14h.01M16 14h.01" />
        </svg>
      );
    case 'cap':
      return (
        <svg {...props}>
          <path d="M22 10 12 5 2 10l10 5 10-5Z" />
          <path d="M6 12v5c0 1.5 3 3 6 3s6-1.5 6-3v-5" />
        </svg>
      );
    case 'spark':
      return (
        <svg {...props}>
          <path d="m12 3 1.9 5.8L20 11l-6.1 2.2L12 19l-1.9-5.8L4 11l6.1-2.2L12 3Z" />
        </svg>
      );
    case 'users':
      return (
        <svg {...props}>
          <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
          <circle cx="9" cy="7" r="4" />
          <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
          <path d="M16 3.13a4 4 0 0 1 0 7.75" />
        </svg>
      );
    case 'msg':
      return (
        <svg {...props}>
          <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" />
        </svg>
      );
    case 'gift':
      return (
        <svg {...props}>
          <rect x="3" y="8" width="18" height="4" rx="1" />
          <path d="M12 8v13M19 12v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-7" />
          <path d="M7.5 8a2.5 2.5 0 1 1 4.5-1.5A2.5 2.5 0 1 1 16.5 8" />
        </svg>
      );
    case 'cart':
      return (
        <svg {...props}>
          <circle cx="9" cy="20" r="1.5" />
          <circle cx="17" cy="20" r="1.5" />
          <path d="M3 4h2l2.4 11.2a2 2 0 0 0 2 1.6h7.8a2 2 0 0 0 2-1.5L21 8H6.5" />
        </svg>
      );
    case 'receipt':
      return (
        <svg {...props}>
          <path d="M5 3h14v18l-3-2-2 2-2-2-2 2-2-2-3 2V3Z" />
          <path d="M9 8h6M9 12h6M9 16h3" />
        </svg>
      );
    case 'tag':
      return (
        <svg {...props}>
          <path d="M20.59 13.41 11 3H4v7l9.59 9.59a2 2 0 0 0 2.82 0l4.18-4.18a2 2 0 0 0 0-2.82Z" />
          <circle cx="7.5" cy="7.5" r="1" />
        </svg>
      );
    case 'scale':
      return (
        <svg {...props}>
          <path d="M12 3v18M4 7h16" />
          <path d="m6 7-3 7h6l-3-7ZM18 7l-3 7h6l-3-7Z" />
        </svg>
      );
    case 'chart':
      return (
        <svg {...props}>
          <path d="M3 3v18h18" />
          <rect x="7" y="11" width="3" height="6" rx="1" />
          <rect x="12" y="7" width="3" height="10" rx="1" />
          <rect x="17" y="13" width="3" height="4" rx="1" />
        </svg>
      );
    case 'layout':
      return (
        <svg {...props}>
          <rect x="3" y="3" width="18" height="18" rx="2" />
          <path d="M3 9h18M9 21V9" />
        </svg>
      );
    case 'target':
      return (
        <svg {...props}>
          <circle cx="12" cy="12" r="9" />
          <circle cx="12" cy="12" r="5" />
          <circle cx="12" cy="12" r="1.5" />
        </svg>
      );
    case 'kanban':
      return (
        <svg {...props}>
          <rect x="3" y="4" width="5" height="16" rx="1" />
          <rect x="10" y="4" width="5" height="11" rx="1" />
          <rect x="17" y="4" width="4" height="14" rx="1" />
        </svg>
      );
    case 'link':
      return (
        <svg {...props}>
          <path d="M10 13a5 5 0 0 0 7.07 0l2.12-2.12a5 5 0 0 0-7.07-7.07L10.7 5.23" />
          <path d="M14 11a5 5 0 0 0-7.07 0L4.81 13.12a5 5 0 0 0 7.07 7.07l1.41-1.41" />
        </svg>
      );
    case 'bell':
      return (
        <svg {...props}>
          <path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
          <path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" />
        </svg>
      );
    case 'shield':
      return (
        <svg {...props}>
          <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z" />
          <path d="m9 12 2 2 4-4" />
        </svg>
      );
    case 'book':
      return (
        <svg {...props}>
          <path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20" />
          <path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z" />
        </svg>
      );
    case 'user':
      return (
        <svg {...props}>
          <circle cx="12" cy="8" r="4" />
          <path d="M4 20a8 8 0 0 1 16 0" />
        </svg>
      );
    case 'login':
      return (
        <svg {...props}>
          <path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4" />
          <path d="m10 17 5-5-5-5" />
          <path d="M15 12H3" />
        </svg>
      );
    case 'userPlus':
      return (
        <svg {...props}>
          <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
          <circle cx="9" cy="7" r="4" />
          <path d="M19 8v6M16 11h6" />
        </svg>
      );
    default:
      return null;
  }
}

const NAV_SECTIONS = [
  {
    label: 'Overview',
    items: [
      { to: '/', label: 'Home Dashboard', icon: 'home', end: true },
      { to: '/courses', label: 'Courses Catalog', icon: 'book' },
      { to: '/chatbot', label: 'EduBot AI Chatbot', icon: 'bot' },
    ],
  },
  {
    label: 'Learning & Students',
    items: [
      { to: '/student-portal', label: 'Student Portal', icon: 'cap' },
      { to: '/recommendations', label: 'Recommendations', icon: 'spark' },
      { to: '/instructors', label: 'Instructors', icon: 'users' },
      { to: '/messages', label: 'Messages', icon: 'msg' },
      { to: '/referrals', label: 'Referrals & Rewards', icon: 'gift' },
    ],
  },
  {
    label: 'Commerce & Pricing',
    items: [
      { to: '/checkout', label: 'Checkout', icon: 'cart' },
      { to: '/invoices', label: 'Invoices', icon: 'receipt' },
      { to: '/pricing', label: 'Promotions', icon: 'tag' },
      { to: '/benchmarks', label: 'Benchmarking', icon: 'scale' },
    ],
  },
  {
    label: 'Growth & Marketing',
    items: [
      { to: '/analytics', label: 'Growth Analytics', icon: 'chart' },
      { to: '/builder', label: 'Landing Builder', icon: 'layout' },
      { to: '/leads/scoring', label: 'Lead Scoring', icon: 'target' },
      { to: '/leads/kanban', label: 'Lead Kanban', icon: 'kanban' },
      { to: '/affiliates', label: 'Affiliates', icon: 'link' },
      { to: '/notifications', label: 'Notifications', icon: 'bell' },
    ],
  },
  {
    label: 'Account',
    items: [
      { to: '/workspace', label: 'RBAC Workspace', icon: 'shield' },
      { to: '/profile', label: 'My Profile', icon: 'user' },
      { to: '/login', label: 'Sign In', icon: 'login', guestOnly: true },
      { to: '/register', label: 'Register', icon: 'userPlus', guestOnly: true },
    ],
  },
];

const HOME_GROUPS = [
  {
    title: 'Learning & Students',
    cards: [
      {
        to: '/courses',
        badge: 'Catalog',
        title: 'Courses Catalog',
        description: 'Search, filter by level, sort courses, and jump to checkout, coupons, or benchmarks.',
      },
      {
        to: '/student-portal',
        badge: 'Student Portal',
        title: 'Dashboard & Wishlist',
        description: 'Student course enrollment dashboard, catalog browsing, and wishlist management.',
      },
      {
        to: '/recommendations',
        badge: 'Discovery',
        title: 'Course Recommendations',
        description: 'Explore AI-curated course suggestions tailored to each student.',
      },
      {
        to: '/instructors',
        badge: 'Feature 5',
        title: 'Instructor Directory',
        description: 'Browse instructor profiles, ratings, courses, profile editing, and recent reviews.',
      },
      {
        to: '/messages',
        badge: 'Communication',
        title: 'Direct Messaging',
        description: 'Send and manage threads between students and instructors.',
      },
      {
        to: '/referrals',
        badge: 'Feature 15',
        title: 'Referrals & Rewards',
        description: 'Generate invite codes, apply referrals, and redeem reward points.',
      },
    ],
  },
  {
    title: 'Commerce & Pricing',
    cards: [
      {
        to: '/checkout',
        badge: 'Feature 12',
        title: 'Checkout & Payments',
        description: 'Cart preview with promotions, reward points redemption, and payment gateway.',
      },
      {
        to: '/invoices',
        badge: 'Feature 12',
        title: 'Invoices & Receipts',
        description: 'View payment history and download individual or batch PDF invoices.',
      },
      {
        to: '/pricing',
        badge: 'Feature 10',
        title: 'Discount & Promotion Engine',
        description: 'Preview early-bird, coupon, time-limited, and bundle discounts.',
      },
      {
        to: '/benchmarks',
        badge: 'Feature 20',
        title: 'Price Benchmarking',
        description: 'Compare EduMarket pricing against competitor listings and averages.',
      },
    ],
  },
  {
    title: 'Growth & Marketing',
    cards: [
      {
        to: '/analytics',
        badge: 'Features 2, 3, 17–19',
        title: 'Growth & Funnel Analytics',
        description: 'Trending courses, conversion funnel drop-off, ad ROI, CSV exports, and social auto-poster.',
      },
      {
        to: '/builder',
        badge: 'Feature 8',
        title: 'Landing Page Builder',
        description: 'Create, customize, and publish drag-and-drop course landing pages (role-guarded).',
      },
      {
        to: '/leads/scoring',
        badge: 'Leads',
        title: 'Lead Scoring',
        description: 'Prioritize prospective students using engagement signals and weights.',
      },
      {
        to: '/leads/kanban',
        badge: 'Feature 9',
        title: 'Lead Kanban Pipeline',
        description: 'Track leads across stages with drag-and-drop and conversion metrics.',
      },
      {
        to: '/affiliates',
        badge: 'Feature 16',
        title: 'Affiliate Tracking',
        description: 'Monitor partner clicks, attribution, and Tier-1/Tier-2 commissions.',
      },
      {
        to: '/notifications',
        badge: 'Feature 14',
        title: 'Notification Broadcaster',
        description: 'Send targeted broadcasts, manage segments, and inspect student inboxes.',
      },
    ],
  },
  {
    title: 'Account & AI Assistant',
    cards: [
      {
        to: '/login',
        badge: 'Auth',
        title: 'Sign In',
        description: 'Sign in with your EduMarket account or use one-click seeded demo credentials.',
      },
      {
        to: '/register',
        badge: 'Auth',
        title: 'Register Account',
        description: 'Create a Student, Instructor, Affiliate, or Admin account with role-scoped access.',
      },
      {
        to: '/profile',
        badge: 'Account',
        title: 'My Profile',
        description: 'Review your account info, assigned RBAC role, permissions, and quick shortcuts.',
      },
      {
        to: '/workspace',
        badge: 'RBAC',
        title: 'Role Workspaces & Auth',
        description: 'Test isolated role-scoped workspaces and permission boundaries.',
      },
      {
        to: '/chatbot',
        badge: 'Feature 6',
        title: 'EduBot AI Chatbot',
        description: 'Chat with the in-app Spring AI + Gemini course advisor.',
      },
    ],
  },
];

function getPageMeta(pathname) {
  if (pathname === '/') return { section: 'Overview', title: 'Home Dashboard' };
  if (pathname === '/login') return { section: 'Account', title: 'Sign In' };
  if (pathname === '/register') return { section: 'Account', title: 'Register Account' };
  if (pathname === '/profile') return { section: 'Account', title: 'My Profile' };
  if (pathname === '/courses') return { section: 'Overview', title: 'Courses Catalog' };
  if (pathname === '/chatbot') return { section: 'Overview', title: 'EduBot AI Chatbot' };
  if (pathname.startsWith('/instructors/')) return { section: 'Learning & Students', title: 'Instructor Portfolio' };
  if (pathname === '/instructors') return { section: 'Learning & Students', title: 'Instructors' };
  if (pathname.startsWith('/builder/new')) return { section: 'Growth & Marketing', title: 'New Landing Page' };
  if (pathname.startsWith('/builder/')) return { section: 'Growth & Marketing', title: 'Landing Page Editor' };
  if (pathname === '/builder') return { section: 'Growth & Marketing', title: 'Landing Builder' };

  for (const section of NAV_SECTIONS) {
    for (const item of section.items) {
      if (!item.external && item.to !== '/' && pathname.startsWith(item.to)) {
        return { section: section.label, title: item.label };
      }
    }
  }
  return { section: 'EduMarket', title: 'Workspace' };
}

function HomePage() {
  const { isAuthenticated, user } = useAuth();

  return (
    <div className="em-home">
      <section className="em-home-hero">
        <div className="em-home-hero-inner">
          <div>
            <span className="em-home-eyebrow">EduMarket Unified Platform</span>
            <h1>One Workspace for Learning &amp; Growth</h1>
            <p>
              {isAuthenticated && user
                ? `Signed in as ${user.name} (${user.role}). Navigate every integrated EduMarket module from the sidebar or jump straight in below.`
                : 'Access every integrated EduMarket module from one unified Indigo-Slate interface — discovery, portfolios, messaging, RBAC, checkout, analytics, campaigns, and lead pipelines.'}
            </p>
          </div>
          <Link to="/analytics" className="em-home-cta">
            Open Analytics &rarr;
          </Link>
        </div>
      </section>

      {HOME_GROUPS.map((group) => (
        <section key={group.title} className="em-home-section">
          <div className="em-home-section-head">
            <h2>{group.title}</h2>
            <span className="em-home-section-count">{group.cards.length} modules</span>
          </div>
          <div className="em-home-grid">
            {group.cards.map((card) => (
              <Link key={card.to} to={card.to} className="em-home-card">
                <div className="em-home-card-top">
                  <span className="em-home-badge">{card.badge}</span>
                  <span className="em-home-arrow" aria-hidden="true">&rarr;</span>
                </div>
                <h3>{card.title}</h3>
                <p>{card.description}</p>
              </Link>
            ))}
          </div>
        </section>
      ))}
    </div>
  );
}

function AppRoutes() {
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const { isAuthenticated, user, logout } = useAuth();
  const [sidebarOpen, setSidebarOpen] = useState(false);

  const isStandalonePublicPage = pathname.startsWith('/builder/view/');
  const pageMeta = getPageMeta(pathname);
  const userInitial = (user?.name || 'G').charAt(0).toUpperCase();

  useEffect(() => {
    setSidebarOpen(false);
  }, [pathname]);

  if (isStandalonePublicPage) {
    return (
      <div className="em-standalone">
        <Routes>
          <Route path="/builder/view/:slug" element={<LandingPageViewPage />} />
        </Routes>
      </div>
    );
  }

  return (
    <div className="em-layout">
      <div
        className={`em-backdrop${sidebarOpen ? ' open' : ''}`}
        onClick={() => setSidebarOpen(false)}
        aria-hidden="true"
      />

      <aside className={`em-sidebar${sidebarOpen ? ' open' : ''}`} aria-label="Sidebar navigation">
        <div className="em-sidebar-brand">
          <Link to="/" className="em-brand-link">
            <span className="em-brand-mark">EM</span>
            <span className="em-brand-text">
              <span className="em-brand-name">
                Edu<strong>Market</strong>
              </span>
              <span className="em-brand-tag">Unified Platform</span>
            </span>
          </Link>
          <button
            type="button"
            className="em-sidebar-close"
            onClick={() => setSidebarOpen(false)}
            aria-label="Close navigation menu"
          >
            &times;
          </button>
        </div>

        <nav className="em-sidebar-scroll" aria-label="Main navigation">
          {NAV_SECTIONS.map((section) => (
            <div key={section.label} className="em-nav-group">
              <div className="em-nav-group-label">{section.label}</div>
              {section.items
                .filter((item) => !item.guestOnly || !isAuthenticated)
                .map((item) => (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    className={({ isActive }) =>
                      `em-nav-link${isActive ? ' active' : ''}`
                    }
                  >
                    <span className="em-nav-icon">
                      <NavIcon name={item.icon} />
                    </span>
                    <span>{item.label}</span>
                  </NavLink>
                ))}
            </div>
          ))}
        </nav>

        <div className="em-sidebar-footer">
          <Link to={isAuthenticated ? '/profile' : '/login'} className="em-sidebar-user">
            <span className="em-user-avatar">{userInitial}</span>
            <span className="em-user-meta">
              <span className="em-user-name">
                {isAuthenticated && user ? user.name : 'Guest Session'}
              </span>
              <span className="em-user-role">
                {isAuthenticated && user ? user.role : 'Sign in via Workspace'}
              </span>
            </span>
          </Link>
        </div>
      </aside>

      <div className="em-main-wrap">
        <header className="em-topbar">
          <div className="em-topbar-left">
            <button
              type="button"
              className="em-menu-btn"
              onClick={() => setSidebarOpen((open) => !open)}
              aria-label="Open navigation menu"
            >
              <svg
                width="18"
                height="18"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
              >
                <path d="M4 6h16M4 12h16M4 18h16" />
              </svg>
            </button>
            <div className="em-topbar-crumbs">
              <span className="em-topbar-section">{pageMeta.section}</span>
              <span className="em-topbar-sep" aria-hidden="true">/</span>
              <span className="em-topbar-title">{pageMeta.title}</span>
            </div>
          </div>

          <div className="em-topbar-right">
            {isAuthenticated && user ? (
              <>
                <NavLink
                  to="/profile"
                  className={({ isActive }) =>
                    `em-auth-pill${isActive ? ' active' : ''}`
                  }
                >
                  <span className="em-auth-dot online" aria-hidden="true" />
                  {`${user.name} · ${user.role}`}
                </NavLink>
                <button
                  type="button"
                  className="em-topbar-btn"
                  onClick={() => {
                    logout();
                    navigate('/login');
                  }}
                >
                  Sign Out
                </button>
              </>
            ) : (
              <>
                <Link to="/login" className="em-topbar-btn">
                  Sign In
                </Link>
                <Link to="/register" className="em-topbar-btn em-topbar-btn-primary">
                  Register
                </Link>
              </>
            )}
          </div>
        </header>

        <main className="em-content">
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
            <Route path="/profile" element={<ProfilePage />} />
            <Route path="/courses" element={<CoursesPage />} />
            <Route path="/chatbot" element={<ChatbotPage />} />
            <Route
              path="/recommendations"
              element={<CourseRecommendationsPage onBack={() => navigate('/')} />}
            />
            <Route path="/instructors" element={<InstructorListPage />} />
            <Route path="/instructors/:id" element={<InstructorPortfolioPage />} />
            <Route
              path="/messages"
              element={<MessagesPage currentUserId={user?.userId || 1} />}
            />
            <Route path="/workspace" element={<RbacWorkspacePage />} />
            <Route path="/leads/scoring" element={<LeadScoringPage />} />
            <Route path="/leads/kanban" element={<LeadKanbanPage />} />
            <Route path="/pricing" element={<PricePreviewPage />} />
            <Route path="/referrals" element={<ReferralRewardsPage />} />
            <Route path="/affiliates" element={<AffiliateTrackingPage />} />
            <Route path="/benchmarks" element={<CompetitorBenchmarkPage />} />
            <Route path="/analytics" element={<AnalyticsDashboardPage />} />
            <Route
              path="/builder"
              element={
                <BuilderRoleGuard>
                  <LandingPageListPage />
                </BuilderRoleGuard>
              }
            />
            <Route
              path="/builder/new"
              element={
                <BuilderRoleGuard>
                  <LandingPageBuilderPage />
                </BuilderRoleGuard>
              }
            />
            <Route
              path="/builder/:id"
              element={
                <BuilderRoleGuard>
                  <LandingPageBuilderPage />
                </BuilderRoleGuard>
              }
            />
            <Route path="/builder/view/:slug" element={<LandingPageViewPage />} />
            <Route path="/student-portal" element={<StudentPortalPage />} />
            <Route path="/checkout" element={<CheckoutPage />} />
            <Route path="/invoices" element={<InvoicesPage />} />
            <Route path="/notifications" element={<NotificationCenterPage />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </main>
      </div>
    </div>
  );
}

function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <AppRoutes />
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
