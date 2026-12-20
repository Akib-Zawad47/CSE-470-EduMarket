import ReferralRewardsPage from './components/ReferralRewardsPage';
import './styles/shoilyFeatures.css';

export default function App() {
  return (
    <div style={{ minHeight: '100vh', background: '#f8fafc' }}>
      <header className="shoily-nav">
        <h1 className="shoily-brand">EduMarket - Feature 15: Referral & Reward Program</h1>
      </header>
      <ReferralRewardsPage />
    </div>
  );
}
