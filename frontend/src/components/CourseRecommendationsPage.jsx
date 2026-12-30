import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { request } from '../services/apiClient';
import '../styles/recommendations.css';

export default function CourseRecommendationsPage({ onBack }) {
  const { user } = useAuth();
  const studentId = user?.userId;

  const [recommendations, setRecommendations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!studentId) return;
    let active = true;
    setLoading(true);
    request(`/api/recommendations/student/${encodeURIComponent(studentId)}`)
      .then((data) => {
        if (!active) return;
        setRecommendations(data || []);
        setError(null);
      })
      .catch((err) => {
        if (!active) return;
        setError(err.message || 'No recommendations found for your account');
        setRecommendations([]);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [studentId]);

  return (
    <div className="rec-page">
      <div className="rec-header">
        <div>
          <h1 className="rec-title">Recommended Courses</h1>
          <p className="rec-subtitle">
            Curated AI recommendations for <strong>{user?.name}</strong> based on academic interests and engagement history.
          </p>
        </div>

        <div className="rec-controls">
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
          Loading personalized recommendations...
        </div>
      )}

      {error && (
        <div className="rec-state-error">
          <p className="rec-state-error-title">Unable to Load Recommendations</p>
          <p className="rec-state-error-text">{error}</p>
        </div>
      )}

      {!loading && !error && (
        recommendations.length === 0 ? (
          <div className="rec-state-card">
            No recommendations available for your account yet.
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
                    {rec.course?.price ? `৳${Number(rec.course.price).toFixed(2)}` : 'Free'}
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
