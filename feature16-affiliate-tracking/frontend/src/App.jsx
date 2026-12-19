import AffiliateTrackingPage from './components/AffiliateTrackingPage';
import './styles/shoilyFeatures.css';

export default function App() {
  return (
    <div style={{ minHeight: '100vh', background: '#f8fafc' }}>
      <header className="shoily-nav">
        <h1 className="shoily-brand">EduMarket - Feature 16: Affiliate & Influencer Tracking</h1>
      </header>
      <AffiliateTrackingPage />
    </div>
  );
}
