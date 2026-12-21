import React, { useEffect, useState } from 'react';
import { API_BASE_URL } from '../services/apiClient';
import '../styles/recommendations.css';

export default function CourseRecommendations({ studentId = 1 }) {
  const [recommendations, setRecommendations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    setLoading(true);
    fetch(`${API_BASE_URL}/api/recommendations/student/${studentId}`)
      .then((res) => {
        if (!res.ok) throw new Error('Failed to fetch recommendations');
        return res.json();
      })
      .then((data) => {
        setRecommendations(data);
        setError(null);
        setLoading(false);
      })
      .catch((err) => {
        setError(err.message);
        setLoading(false);
      });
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
                  {rec.course?.price ? `$${rec.course.price}` : 'Recommended'}
                </span>
                <button type="button" className="rec-btn-primary">
                  Enroll Now
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
