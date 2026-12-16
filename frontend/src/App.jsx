import { BrowserRouter, Link, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import CourseRecommendationsPage from './components/CourseRecommendationsPage';
import InstructorListPage from './pages/InstructorListPage';
import InstructorPortfolioPage from './pages/InstructorPortfolioPage';
import './App.css';

function HomePage() {
  return (
    <div className="p-12 text-center max-w-xl mx-auto mt-12 bg-white rounded-xl shadow-sm border border-gray-200">
      <h2 className="text-2xl font-bold text-gray-800 mb-2">Student Home Dashboard</h2>
      <p className="text-gray-600 mb-6">
        Explore personalized recommendations or browse instructor portfolios.
      </p>
      <div className="flex flex-wrap justify-center gap-3">
        <Link
          to="/recommendations"
          className="bg-blue-600 text-white font-medium px-6 py-3 rounded-xl shadow hover:bg-blue-700 transition"
        >
          Explore Course Recommendations
        </Link>
        <Link
          to="/instructors"
          className="bg-white border border-blue-600 text-blue-700 font-medium px-6 py-3 rounded-xl hover:bg-blue-50 transition"
        >
          Browse Instructors
        </Link>
      </div>
    </div>
  );
}

function AppRoutes() {
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const isInstructorRoute = pathname.startsWith('/instructors');

  return (
    <div className="min-h-screen bg-gray-50 flex flex-col">
      {!isInstructorRoute && (
        <header className="bg-blue-600 text-white p-4 shadow-md px-8 flex justify-between items-center">
          <Link to="/" className="font-bold text-xl text-white no-underline">
            EduMarket Portal
          </Link>
          <nav className="flex items-center gap-3">
            <Link
              to="/instructors"
              className="text-white px-3 py-1.5 rounded-lg text-sm font-medium hover:bg-blue-700 transition"
            >
              Instructor Directory
            </Link>
            <Link
              to="/recommendations"
              className="bg-blue-700 hover:bg-blue-800 text-white px-4 py-1.5 rounded-lg text-sm font-medium transition"
            >
              My Recommendations
            </Link>
          </nav>
        </header>
      )}

      <main className="flex-grow">
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route
            path="/recommendations"
            element={<CourseRecommendationsPage onBack={() => navigate('/')} />}
          />
          <Route path="/instructors" element={<InstructorListPage />} />
          <Route path="/instructors/:id" element={<InstructorPortfolioPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </div>
  );
}

function App() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  );
}

export default App;