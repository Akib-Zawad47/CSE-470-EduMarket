import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { request } from '../services/apiClient';
import '../styles/corePages.css';

const LEVELS = ['All', 'Beginner', 'Intermediate', 'Advanced'];

export default function CoursesPage() {
  const { isAuthenticated, user } = useAuth();
  const role = isAuthenticated ? user?.role : null;
  const isStudent = role === 'STUDENT';
  const canViewDiscounts = role === 'STUDENT' || role === 'ADMIN';
  const canViewBenchmarks = role === 'ADMIN' || role === 'INSTRUCTOR';
  const hasCardActions = isStudent || canViewDiscounts || canViewBenchmarks;

  const [courses, setCourses] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [search, setSearch] = useState('');
  const [level, setLevel] = useState('All');
  const [sortBy, setSortBy] = useState('default');

  useEffect(() => {
    let active = true;

    async function loadCourses() {
      try {
        const data = await request('/api/courses');
        if (active) {
          setCourses(Array.isArray(data) ? data : []);
          setError('');
        }
      } catch (err) {
        if (active) {
          setError(err.message || 'Unable to load courses from backend.');
        }
      } finally {
        if (active) setLoading(false);
      }
    }

    loadCourses();
    return () => {
      active = false;
    };
  }, []);

  const visibleCourses = useMemo(() => {
    const q = search.trim().toLowerCase();
    let list = courses.filter((c) => {
      const matchesLevel =
        level === 'All' || String(c.level || '').toLowerCase() === level.toLowerCase();
      if (!matchesLevel) return false;
      if (!q) return true;
      return (
        String(c.title || '').toLowerCase().includes(q) ||
        String(c.description || '').toLowerCase().includes(q) ||
        String(c.instructorName || '').toLowerCase().includes(q)
      );
    });

    if (sortBy === 'price-asc') {
      list = [...list].sort((a, b) => Number(a.price || 0) - Number(b.price || 0));
    } else if (sortBy === 'price-desc') {
      list = [...list].sort((a, b) => Number(b.price || 0) - Number(a.price || 0));
    } else if (sortBy === 'rating-desc') {
      list = [...list].sort((a, b) => Number(b.avgRating || 0) - Number(a.avgRating || 0));
    }

    return list;
  }, [courses, search, level, sortBy]);

  return (
    <div className="em-page">
      <header className="em-page-header">
        <div>
          <h1>Course Catalog</h1>
          <p>Browse all EduMarket courses and compare ratings and pricing.</p>
        </div>
        {isStudent && (
          <div className="em-auth-actions" style={{ marginTop: 0 }}>
            <Link to="/recommendations" className="em-btn-secondary">
              AI Recommendations
            </Link>
            <Link to="/checkout" className="em-btn-primary">
              Go to Checkout
            </Link>
          </div>
        )}
      </header>

      <div className="em-catalog-toolbar">
        <input
          type="search"
          className="em-catalog-search"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Search courses by title, topic, or instructor..."
          aria-label="Search courses"
        />

        <div className="em-catalog-pills" role="group" aria-label="Filter by level">
          {LEVELS.map((lvl) => (
            <button
              key={lvl}
              type="button"
              className={`em-filter-pill${level === lvl ? ' active' : ''}`}
              onClick={() => setLevel(lvl)}
            >
              {lvl}
            </button>
          ))}
        </div>

        <select
          className="em-catalog-select"
          value={sortBy}
          onChange={(e) => setSortBy(e.target.value)}
          aria-label="Sort courses"
        >
          <option value="default">Sort: Featured</option>
          <option value="price-asc">Price: Low to High</option>
          <option value="price-desc">Price: High to Low</option>
          <option value="rating-desc">Top Rated</option>
        </select>
      </div>

      {error && <div className="em-alert-error">{error}</div>}

      {loading ? (
        <div className="em-section-card" style={{ textAlign: 'center', color: 'var(--em-text-muted)' }}>
          Loading courses...
        </div>
      ) : visibleCourses.length === 0 ? (
        <div className="em-section-card" style={{ textAlign: 'center', color: 'var(--em-text-muted)' }}>
          No courses match your current search or filter.
        </div>
      ) : (
        <div className="em-catalog-grid">
          {visibleCourses.map((course) => (
            <article key={course.courseId} className="em-catalog-card">
              <div>
                <div className="em-catalog-top">
                  <span className="em-perm-pill">{course.level || 'All Levels'}</span>
                  <span className="em-rating-pill">
                    &#9733; {Number(course.avgRating || 4.8).toFixed(1)}
                  </span>
                </div>
                <h3>{course.title}</h3>
                <p className="em-catalog-desc">
                  {course.description || 'Explore this course inside EduMarket.'}
                </p>
                {course.instructorName && (
                  <div className="em-catalog-meta">Instructor: {course.instructorName}</div>
                )}
              </div>

              <div className="em-catalog-footer">
                <div className="em-catalog-price">
                  ${Number(course.price || 0).toFixed(2)}
                </div>
                {hasCardActions && (
                  <div className="em-catalog-actions">
                    {isStudent && (
                      <Link to="/checkout" className="em-btn-primary">
                        Checkout
                      </Link>
                    )}
                    {canViewDiscounts && (
                      <Link to="/pricing" className="em-btn-secondary">
                        Discounts
                      </Link>
                    )}
                    {canViewBenchmarks && (
                      <Link to="/benchmarks" className="em-btn-secondary">
                        Benchmark
                      </Link>
                    )}
                  </div>
                )}
              </div>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}