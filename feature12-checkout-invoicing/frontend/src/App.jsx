import React from 'react';
import { BrowserRouter, Routes, Route, NavLink } from 'react-router-dom';
import AnalyticsDashboard from './components/AnalyticsDashboard';
import CheckoutPage from './components/CheckoutPage';
import InvoicesPage from './components/InvoicesPage';
import './styles/checkout.css';

function App() {
  return (
    <BrowserRouter>
      <div className="edumarket-shell">
        <header className="edumarket-nav">
          <div className="edumarket-brand">
            <div className="edumarket-brand-badge">EM</div>
            <div>
              <p className="edumarket-brand-title">EduMarket</p>
              <p className="edumarket-brand-sub">Course Marketing, Checkout &amp; Invoicing Platform</p>
            </div>
          </div>

          <nav className="edumarket-nav-links">
            <NavLink
              to="/"
              end
              className={({ isActive }) => `edumarket-nav-link ${isActive ? 'active' : ''}`}
            >
              Checkout &amp; Cart
            </NavLink>
            <NavLink
              to="/invoices"
              className={({ isActive }) => `edumarket-nav-link ${isActive ? 'active' : ''}`}
            >
              Invoices &amp; Payments
            </NavLink>
            <NavLink
              to="/analytics"
              className={({ isActive }) => `edumarket-nav-link ${isActive ? 'active' : ''}`}
            >
              Analytics &amp; Reports
            </NavLink>
          </nav>
        </header>

        <main>
          <Routes>
            <Route path="/" element={<CheckoutPage />} />
            <Route path="/checkout" element={<CheckoutPage />} />
            <Route path="/invoices" element={<InvoicesPage />} />
            <Route path="/analytics" element={<AnalyticsDashboard />} />
          </Routes>
        </main>
      </div>
    </BrowserRouter>
  );
}

export default App;
