import CompetitorBenchmarkPage from './components/CompetitorBenchmarkPage';
import './styles/shoilyFeatures.css';

export default function App() {
  return (
    <div style={{ minHeight: '100vh', background: '#f8fafc' }}>
      <header className="shoily-nav">
        <h1 className="shoily-brand">EduMarket - Feature 20: Competitor Price Benchmarking</h1>
      </header>
      <CompetitorBenchmarkPage />
    </div>
  );
}
