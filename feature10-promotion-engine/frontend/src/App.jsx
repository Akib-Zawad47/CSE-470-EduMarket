import PricePreviewPage from './components/PricePreviewPage';
import './styles/shoilyFeatures.css';

export default function App() {
  return (
    <div style={{ minHeight: '100vh', background: '#f8fafc' }}>
      <header className="shoily-nav">
        <h1 className="shoily-brand">EduMarket - Feature 10: Discount & Promotion Engine</h1>
      </header>
      <PricePreviewPage />
    </div>
  );
}
