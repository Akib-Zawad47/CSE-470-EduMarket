import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { API_BASE_URL } from '../services/apiClient';
import '../styles/recommendations.css';

export default function CourseRecommendationsPage({ onBack }) {
  const [studentId, setStudentId] = useState(1);
  const [inputStudentId, setInputStudentId] = useState(1);
  const [recommendations, setRecommendations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    setLoading(true);
    fetch(`${API_BASE_URL}/api/recommendations/student/${studentId}`)
      .then((res) => {
        if (!res.ok) throw new Error('No recommendations found for this student ID');
        return res.json();
      })
      .then((data) => {
        setRecommendations(data);
        setLoading(false);
        setError(null);
      })
      .catch((err) => {
        setError(err.message);
        setRecommendations([]);
        setLoading(false);
      });
  }, [studentId]);

  const handleSearch = (e) => {
    e.preventDefault();
    const id = parseInt(inputStudentId, 10);
    if (!isNaN(id)) {
      setStudentId(id);
    }
  };

  return (
    <div className="rec-page">
      <div className="rec-header">
        <div>
          <h1 className="rec-title">Recommended Courses</h1>
          <p className="rec-subtitle">
            Curated AI recommendations based on academic interests and engagement history.
          </p>
        </div>

        <div className="rec-controls">
          <form onSubmit={handleSearch} className="rec-search-form">
            <label htmlFor="rec-student-id" className="rec-search-label">
              Student ID:
            </label>
            <input
              id="rec-student-id"
              type="number"
              min="1"
              value={inputStudentId}
              onChange={(e) => setInputStudentId(e.target.value)}
              className="rec-search-input"
            />
            <button type="submit" className="rec-btn-primary">
              Load
            </button>
          </form>

          {onBack && (
            <button
              type="button"
              onClick={onBack}
              className="rec-btn-secondary"
            >
              &larr; Back
            </button>
          )}
        </div>
      </div>

      {loading && (
        <div className="rec-state-card">
          Loading recommendations for Student ID {studentId}...
        </div>
      )}

      {error && (
        <div className="rec-state-error">
          <p className="rec-state-error-title">No Data Found</p>
          <p className="rec-state-error-text">
            Make sure recommendation records exist in the database for Student ID {studentId}.
          </p>
        </div>
      )}

      {!loading && !error && (
        recommendations.length === 0 ? (
          <div className="rec-state-card">
            No recommendations available for Student ID {studentId}.
          </div>
        ) : (
          <div className="rec-grid">
            {recommendations.map((rec) => (
              <article key={rec.recommendationId} className="rec-card">
                <div>
                  <div className="rec-card-badges">
                    <span className="rec-match-pill">
                      Match: {(rec.score * 100).toFixed(0)}%
                    </span>
                    <span className="rec-level-badge">
                      {rec.course?.level || 'All Levels'}
                    </span>
                  </div>

                  <h3 className="rec-card-title">
                    {rec.course?.title || `Course #${rec.courseId}`}
                  </h3>
                  <p className="rec-card-desc">
                    {rec.course?.description || 'Explore this AI-recommended course on EduMarket.'}
                  </p>
                </div>

                <div className="rec-card-footer">
                  <span className="rec-price">
                    {rec.course?.price ? `$${rec.course.price}` : 'Free'}
                  </span>
                  <Link to="/checkout" className="rec-btn-primary">
                    Enroll Now
                  </Link>
                </div>
              </article>
            ))}
          </div>
        )
      )}
    </div>
  );
}
