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
import BuilderRoleGuard from './components/BuilderRoleGuard';
import { API_BASE_URL } from './services/apiClient';
import './App.css';

const NAV_ITEMS = [
  { to: '/', label: 'Home', end: true },
  { to: '/recommendations', label: 'Recommendations' },
  { to: '/instructors', label: 'Instructors' },
  { to: '/messages', label: 'Messages' },
  { to: '/pricing', label: 'Pricing' },
  { to: '/referrals', label: 'Referrals' },
  { to: '/affiliates', label: 'Affiliates' },
  { to: '/benchmarks', label: 'Benchmarks' },
  { to: '/leads/scoring', label: 'Lead Scoring' },
  { to: '/leads/kanban', label: 'Lead Kanban' },
  { to: '/analytics', label: 'Analytics' },
  { to: '/builder', label: 'Landing Builder' },
  { to: '/student-portal', label: 'Student Portal' },
  { to: '/checkout', label: 'Checkout' },
  { to: '/invoices', label: 'Invoices' },
  { to: '/notifications', label: 'Notifications' },
];

const FEATURE_CARDS = [
  {
    to: '/recommendations',
    badge: 'Discovery',
    title: 'Course Recommendations',
    description: 'Explore AI-curated course suggestions tailored to each student.',
  },
  {
    to: '/instructors',
    badge: 'Portfolios',
    title: 'Instructor Directory',
    description: 'Browse instructor profiles, ratings, courses, and recent reviews.',
  },
  {
    to: '/messages',
    badge: 'Communication',
    title: 'Direct Messaging',
    description: 'Send and manage threads between students and instructors.',
  },
  {
    to: '/workspace',
    badge: 'RBAC',
    title: 'Role Workspaces & Auth',
    description: 'Sign in, register, and test isolated role-scoped workspaces.',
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
    to: '/pricing',
    badge: 'Feature 10',
    title: 'Discount & Promotion Engine',
    description: 'Preview early-bird, coupon, time-limited, and bundle discounts.',
  },
  {
    to: '/referrals',
    badge: 'Feature 15',
    title: 'Referrals & Rewards',
    description: 'Generate invite codes, apply referrals, and redeem reward points.',
  },
  {
    to: '/affiliates',
    badge: 'Feature 16',
    title: 'Affiliate Tracking',
    description: 'Monitor partner clicks, attribution, and Tier-1/Tier-2 commissions.',
  },
  {
    to: '/benchmarks',
    badge: 'Feature 20',
    title: 'Price Benchmarking',
    description: 'Compare EduMarket pricing against competitor listings and averages.',
  },
  {
    to: '/analytics',
    badge: 'Features 2, 17–19',
    title: 'Growth & Funnel Analytics',
    description: 'Trending courses, conversion funnel drop-off, ad ROI, and CSV audit exports.',
  },
  {
    to: '/builder',
    badge: 'Feature 8',
    title: 'Landing Page Builder',
    description: 'Create, customize, and publish drag-and-drop course landing pages (role-guarded).',
  },
  {
    to: '/student-portal',
    badge: 'Student Portal',
    title: 'Dashboard & Wishlist',
    description: 'Student course enrollment dashboard, catalog browsing, and wishlist management.',
  },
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
    to: '/notifications',
    badge: 'Feature 14',
    title: 'Notification Broadcaster',
    description: 'Send targeted broadcasts, manage segments, and inspect student inboxes.',
  },
];

function HomePage() {
  const { isAuthenticated, user } = useAuth();
  const chatbotUrl = `${API_BASE_URL}/chatbot.html`;

  return (
    <div className="em-home">
      <section className="em-home-hero">
        <h1>EduMarket Unified Portal</h1>
        <p>
          {isAuthenticated && user
            ? `Signed in as ${user.name} (${user.role}). Jump into any integrated EduMarket module below.`
            : 'Access every integrated EduMarket feature from one place — discovery, messaging, RBAC workspaces, lead pipelines, pricing, referrals, affiliates, and benchmarking.'}
        </p>
      </section>

      <div className="em-home-grid">
        {FEATURE_CARDS.map((card) => (
          <Link key={card.to} to={card.to} className="em-home-card">
            <span className="em-home-badge">{card.badge}</span>
            <h3>{card.title}</h3>
            <p>{card.description}</p>
          </Link>
        ))}

        <a
          href={chatbotUrl}
          target="_blank"
          rel="noreferrer"
          className="em-home-card"
        >
          <span className="em-home-badge">AI Assistant</span>
          <h3>EduBot Chatbot</h3>
          <p>Open the Spring Boot hosted AI advisor chatbot in a new tab.</p>
        </a>
      </div>
    </div>
  );
}

function AppRoutes() {
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const { isAuthenticated, user } = useAuth();
  const isInstructorRoute = pathname.startsWith('/instructors');
  const isBuilderRoute = pathname.startsWith('/builder');

  return (
    <div className="em-shell">
      {!isInstructorRoute && !isBuilderRoute && (
        <header className="em-header">
          <Link to="/" className="em-brand">
            EduMarket Portal
          </Link>

          <nav className="em-nav" aria-label="Main navigation">
            {NAV_ITEMS.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                className={({ isActive }) =>
                  `em-nav-link${isActive ? ' active' : ''}`
                }
              >
                {item.label}
              </NavLink>
            ))}
          </nav>

          <NavLink
            to="/workspace"
            className={({ isActive }) =>
              `em-auth-pill${isActive ? ' active' : ''}`
            }
          >
            {isAuthenticated && user
              ? `${user.name} (${user.role})`
              : 'Sign In / Workspace'}
          </NavLink>
        </header>
      )}

      <main className="em-main">
        <Routes>
          <Route path="/" element={<HomePage />} />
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
