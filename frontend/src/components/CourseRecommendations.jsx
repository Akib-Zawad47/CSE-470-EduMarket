import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { request } from '../services/apiClient';
import '../styles/recommendations.css';

export default function CourseRecommendations({ studentId: propStudentId }) {
  const { user } = useAuth();
  const studentId = propStudentId || user?.userId;

  const [recommendations, setRecommendations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!studentId) {
      setLoading(false);
      return;
    }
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
        setError(err.message || 'Failed to fetch recommendations');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [studentId]);

  if (loading) {
    return (
      <div className="rec-embedded">
        <div className="rec-state-card">Loading personalized recommendations...</div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="rec-embedded">
        <div className="rec-state-error">
          <p className="rec-state-error-title">Error loading recommendations</p>
          <p className="rec-state-error-text">{error}</p>
        </div>
      </div>
    );
  }

  return (
    <div className="rec-embedded">
      <div className="rec-header">
        <div>
          <h2 className="rec-title">Recommended Courses For You</h2>
          <p className="rec-subtitle">AI-matched suggestions tailored to your learning profile.</p>
        </div>
      </div>

      {recommendations.length === 0 ? (
        <div className="rec-state-card">
          No recommendations available yet. Try selecting some interests!
        </div>
      ) : (
        <div className="rec-grid-compact">
          {recommendations.map((rec) => (
            <div key={rec.recommendationId} className="rec-card">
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
                  {rec.course?.title || `Course ID: ${rec.courseId}`}
                </h3>
              </div>
              <div className="rec-card-footer">
                <span className="rec-price">
                  {rec.course?.price ? `৳${Number(rec.course.price).toFixed(2)}` : 'Recommended'}
                </span>
                <Link to="/checkout" className="rec-btn-primary">
                  Enroll Now
                </Link>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
