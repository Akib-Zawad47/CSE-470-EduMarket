import { useState } from 'react';
import AffiliateTrackingPage from './components/AffiliateTrackingPage';
import CompetitorBenchmarkPage from './components/CompetitorBenchmarkPage';
import CourseRecommendationsPage from './components/CourseRecommendationsPage';
import LeadKanbanPage from './components/LeadKanbanPage';
import './App.css';
import './styles/shoilyFeatures.css';

function App() {
  const [currentView, setCurrentView] = useState('home');

  return (
    <div style={{ minHeight: '100vh', display: 'flex', flexDirection: 'column', background: '#f8fafc' }}>
      <header className="shoily-nav">
        <h1 className="shoily-brand" onClick={() => setCurrentView('home')}>
          EduMarket Portal
        </h1>
        <div className="shoily-nav-buttons">
          <button
            onClick={() => setCurrentView('home')}
            className={`shoily-nav-btn ${currentView === 'home' ? 'active' : ''}`}
          >
            Home
          </button>
          <button
            onClick={() => setCurrentView('recommendations')}
            className={`shoily-nav-btn ${currentView === 'recommendations' ? 'active' : ''}`}
          >
            My Recommendations
          </button>
          <button
            onClick={() => setCurrentView('kanban')}
            className={`shoily-nav-btn ${currentView === 'kanban' ? 'active' : ''}`}
          >
            Lead Kanban (F9)
          </button>
          <button
            onClick={() => setCurrentView('affiliates')}
            className={`shoily-nav-btn ${currentView === 'affiliates' ? 'active' : ''}`}
          >
            Affiliates (F16)
          </button>
          <button
            onClick={() => setCurrentView('benchmarks')}
            className={`shoily-nav-btn ${currentView === 'benchmarks' ? 'active' : ''}`}
          >
            Price Benchmark (F20)
          </button>
        </div>
      </header>

      <main style={{ flexGrow: 1 }}>
        {currentView === 'home' && (
          <div className="shoily-page">
            <div className="shoily-container">
              <div className="shoily-card" style={{ textAlign: 'center', padding: '40px 24px' }}>
                <h2 className="shoily-title">EduMarket Growth & E-Commerce Portal</h2>
                <p className="shoily-subtitle" style={{ marginBottom: 24 }}>
                  Explore AI course recommendations, manage prospective student leads on the Kanban board,
                  track multi-tier affiliate commissions, and benchmark competitor pricing.
                </p>
                <div className="shoily-form-row" style={{ justifyContent: 'center' }}>
                  <button className="shoily-btn" onClick={() => setCurrentView('kanban')}>
                    Open Lead Kanban (F9)
                  </button>
                  <button className="shoily-btn" onClick={() => setCurrentView('affiliates')}>
                    Open Affiliate Tracking (F16)
                  </button>
                  <button className="shoily-btn" onClick={() => setCurrentView('benchmarks')}>
                    Open Price Benchmark (F20)
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}

        {currentView === 'recommendations' && (
          <CourseRecommendationsPage onBack={() => setCurrentView('home')} />
        )}
        {currentView === 'kanban' && <LeadKanbanPage />}
        {currentView === 'affiliates' && <AffiliateTrackingPage />}
        {currentView === 'benchmarks' && <CompetitorBenchmarkPage />}
      </main>
    </div>
  );
}

export default App;
