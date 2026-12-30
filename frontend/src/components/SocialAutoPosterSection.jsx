import React, { useEffect, useRef, useState } from 'react';
import { request } from '../services/apiClient';

const SOCIAL_PATH = '/api/v1/social-posts';

const PLATFORMS = [
  { id: 'LINKEDIN', label: 'LinkedIn', color: '#0a66c2', limit: 3000 },
  { id: 'FACEBOOK', label: 'Facebook', color: '#1877f2', limit: 2000 },
  { id: 'X_TWITTER', label: 'X (Twitter)', color: '#111827', limit: 280 },
  { id: 'INSTAGRAM', label: 'Instagram', color: '#db2777', limit: 2200 }
];

export default function SocialAutoPosterSection({ courses = [], campaigns = [] }) {
  const [posts, setPosts] = useState([]);
  const [selectedCampaignId, setSelectedCampaignId] = useState('');
  const [courseTitle, setCourseTitle] = useState('Applied Machine Learning');
  const [selectedPlatforms, setSelectedPlatforms] = useState(['LINKEDIN', 'X_TWITTER']);
  const [baseContent, setBaseContent] = useState('');
  const [hashtags, setHashtags] = useState('#EduMarket #OnlineLearning');
  const [scheduledTime, setScheduledTime] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const campaignInitRef = useRef(false);

  const loadPosts = async () => {
    try {
      const data = await request(SOCIAL_PATH);
      setPosts(data);
    } catch (err) {
      console.error('Failed to load social posts:', err);
    }
  };

  useEffect(() => {
    loadPosts();
  }, []);

  useEffect(() => {
    if (!campaignInitRef.current && campaigns.length > 0) {
      setSelectedCampaignId(String(campaigns[0].campaignId));
      campaignInitRef.current = true;
    }
  }, [campaigns]);

  useEffect(() => {
    if (courses.length > 0 && !courseTitle) {
      setCourseTitle(courses[0].title);
    }
  }, [courses, courseTitle]);

  const togglePlatform = (platformId) => {
    setSelectedPlatforms((prev) =>
      prev.includes(platformId)
        ? prev.filter((p) => p !== platformId)
        : [...prev, platformId]
    );
  };

  const handleGenerateTemplate = () => {
    setBaseContent(
      `Ready to level up your skills? Enroll in "${courseTitle}" on EduMarket today and gain hands-on project experience!`
    );
  };

  const handleSubmit = async (publishNow) => {
    setError('');
    if (selectedPlatforms.length === 0) {
      setError('Select at least one social media channel.');
      return;
    }
    if (!baseContent.trim()) {
      setError('Enter promotional post content before submitting.');
      return;
    }

    setSubmitting(true);
    try {
      const data = await request(SOCIAL_PATH, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          campaignId: selectedCampaignId ? Number(selectedCampaignId) : null,
          courseTitle,
          platforms: selectedPlatforms,
          baseContent,
          hashtags,
          scheduledTime: publishNow ? null : scheduledTime || null,
          publishNow
        })
      });
      setPosts(data);
      setBaseContent('');
      setScheduledTime('');
    } catch (err) {
      setError(err.message || 'Failed to schedule post.');
    } finally {
      setSubmitting(false);
    }
  };

  const handlePublishNow = async (postId) => {
    try {
      const data = await request(`${SOCIAL_PATH}/${postId}/publish`, { method: 'PUT' });
      setPosts(data);
    } catch (err) {
      console.error('Failed to publish post:', err);
    }
  };

  const handleDelete = async (postId) => {
    try {
      const data = await request(`${SOCIAL_PATH}/${postId}`, { method: 'DELETE' });
      setPosts(data);
    } catch (err) {
      console.error('Failed to delete post:', err);
    }
  };

  const getCampaignLabel = (campaignId) => {
    if (!campaignId) return 'Unlinked';
    const match = campaigns.find((c) => Number(c.campaignId) === Number(campaignId));
    return match ? match.campaignName : `Campaign #${campaignId}`;
  };

  const xSelected = selectedPlatforms.includes('X_TWITTER');
  const overTwitterLimit = xSelected && baseContent.length > 280;

  return (
    <section style={{ background: '#fff', border: '1px solid #e2e8f0', borderRadius: '12px', padding: '20px', marginTop: '24px', boxShadow: '0 1px 2px rgba(15, 23, 42, 0.04)' }}>
      <div style={{ marginBottom: '16px' }}>
        <h2 style={{ margin: 0 }}>Multi-Channel Social Media Auto-Poster</h2>
        <p style={{ margin: '4px 0 0', color: '#6b7280', fontSize: '14px' }}>
          Compose, schedule, and auto-dispatch course promotions simultaneously across connected social channels
        </p>
      </div>

      {/* Composer Box */}
      <div style={{ background: '#f9fafb', border: '1px solid #e5e7eb', borderRadius: '8px', padding: '16px', marginBottom: '24px' }}>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '12px', marginBottom: '12px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, marginBottom: '4px' }}>
              Linked Campaign
            </label>
            <select
              value={selectedCampaignId}
              onChange={(e) => setSelectedCampaignId(e.target.value)}
              style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #d1d5db', boxSizing: 'border-box' }}
            >
              <option value="">No Campaign Linked</option>
              {campaigns.map((c) => (
                <option key={c.campaignId} value={String(c.campaignId)}>
                  {c.campaignName} (#{c.campaignId})
                </option>
              ))}
            </select>
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, marginBottom: '4px' }}>
              Promoted Course
            </label>
            {courses.length > 0 ? (
              <select
                value={courseTitle}
                onChange={(e) => setCourseTitle(e.target.value)}
                style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #d1d5db', boxSizing: 'border-box' }}
              >
                {courses.map((c) => (
                  <option key={c.courseId} value={c.title}>{c.title}</option>
                ))}
              </select>
            ) : (
              <input
                type="text"
                value={courseTitle}
                onChange={(e) => setCourseTitle(e.target.value)}
                style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #d1d5db', boxSizing: 'border-box' }}
              />
            )}
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, marginBottom: '4px' }}>
              Schedule Date & Time (Optional)
            </label>
            <input
              type="datetime-local"
              value={scheduledTime}
              onChange={(e) => setScheduledTime(e.target.value)}
              style={{ width: '100%', padding: '7px', borderRadius: '6px', border: '1px solid #d1d5db', boxSizing: 'border-box' }}
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, marginBottom: '4px' }}>
              Hashtags
            </label>
            <input
              type="text"
              value={hashtags}
              onChange={(e) => setHashtags(e.target.value)}
              placeholder="#EduMarket #Tech"
              style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid #d1d5db', boxSizing: 'border-box' }}
            />
          </div>
        </div>

        {/* Target Channels */}
        <div style={{ marginBottom: '12px' }}>
          <span style={{ display: 'block', fontSize: '13px', fontWeight: 600, marginBottom: '6px' }}>
            Target Channels ({selectedPlatforms.length} selected):
          </span>
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            {PLATFORMS.map((p) => {
              const active = selectedPlatforms.includes(p.id);
              return (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => togglePlatform(p.id)}
                  style={{
                    padding: '6px 12px',
                    borderRadius: '999px',
                    border: active ? `2px solid ${p.color}` : '1px solid #d1d5db',
                    background: active ? p.color : '#fff',
                    color: active ? '#fff' : '#374151',
                    fontWeight: 600,
                    fontSize: '12px',
                    cursor: 'pointer'
                  }}
                >
                  {active ? '✓ ' : '+ '}{p.label}
                </button>
              );
            })}
          </div>
        </div>

        {/* Post Content */}
        <div style={{ marginBottom: '12px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '4px' }}>
            <label style={{ fontSize: '13px', fontWeight: 600 }}>Promotional Copy</label>
            <button
              type="button"
              onClick={handleGenerateTemplate}
              style={{ fontSize: '12px', color: '#15803d', background: 'none', border: 'none', cursor: 'pointer', fontWeight: 600 }}
            >
              Auto-Fill Promo Copy
            </button>
          </div>
          <textarea
            rows={3}
            value={baseContent}
            onChange={(e) => setBaseContent(e.target.value)}
            placeholder="Write your promotional post across selected channels..."
            style={{ width: '100%', padding: '10px', borderRadius: '6px', border: '1px solid #d1d5db', fontFamily: 'inherit', boxSizing: 'border-box' }}
          />
          <div style={{ fontSize: '12px', color: overTwitterLimit ? '#dc2626' : '#6b7280', marginTop: '4px' }}>
            {baseContent.length} characters {xSelected ? '(X/Twitter limit: 280)' : ''}
          </div>
        </div>

        {error && <p style={{ color: '#dc2626', fontSize: '13px', margin: '0 0 10px' }}>{error}</p>}

        <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
          <button
            type="button"
            disabled={submitting}
            onClick={() => handleSubmit(false)}
            style={{
              padding: '8px 16px',
              background: '#eab308',
              color: '#052e16',
              border: 'none',
              borderRadius: '6px',
              fontWeight: 700,
              cursor: 'pointer'
            }}
          >
            Schedule Multi-Channel Post
          </button>
          <button
            type="button"
            disabled={submitting}
            onClick={() => handleSubmit(true)}
            style={{
              padding: '8px 16px',
              background: '#059669',
              color: '#fff',
              border: 'none',
              borderRadius: '6px',
              fontWeight: 600,
              cursor: 'pointer'
            }}
          >
            Publish Now Across Channels
          </button>
        </div>
      </div>

      {/* Scheduled & Published Dispatch Queue */}
      <h3 style={{ margin: '0 0 12px', fontSize: '16px' }}>Scheduled & Published Dispatch Queue</h3>
      <div style={{ overflowX: 'auto' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '14px' }}>
          <thead>
            <tr style={{ borderBottom: '2px solid #e5e7eb', color: '#374151' }}>
              <th style={{ padding: '10px' }}>Channel</th>
              <th style={{ padding: '10px' }}>Course / Campaign</th>
              <th style={{ padding: '10px' }}>Post Copy</th>
              <th style={{ padding: '10px' }}>Scheduled / Published</th>
              <th style={{ padding: '10px' }}>Status</th>
              <th style={{ padding: '10px' }}>Actions</th>
            </tr>
          </thead>
          <tbody>
            {posts.map((post) => {
              const plat = PLATFORMS.find((p) => p.id === post.platform) || { label: post.platform, color: '#374151' };
              const isPublished = post.status === 'PUBLISHED';
              return (
                <tr key={post.postId} style={{ borderBottom: '1px solid #f3f4f6' }}>
                  <td style={{ padding: '10px' }}>
                    <span style={{ background: plat.color, color: '#fff', padding: '3px 9px', borderRadius: '999px', fontSize: '11px', fontWeight: 600 }}>
                      {plat.label}
                    </span>
                  </td>
                  <td style={{ padding: '10px', fontWeight: 600 }}>
                    <div>{post.courseTitle}</div>
                    <div style={{ fontSize: '11px', fontWeight: 500, color: '#6b7280', marginTop: '2px' }}>
                      Campaign: {getCampaignLabel(post.campaignId)}
                    </div>
                  </td>
                  <td style={{ padding: '10px', maxWidth: '340px' }}>
                    <div>{post.content}</div>
                    {post.hashtags && <div style={{ fontSize: '12px', color: '#15803d', marginTop: '2px' }}>{post.hashtags}</div>}
                  </td>
                  <td style={{ padding: '10px', fontSize: '12px', color: '#4b5563' }}>
                    {(isPublished && post.publishedTime ? post.publishedTime : post.scheduledTime || '').replace('T', ' ').slice(0, 16)}
                  </td>
                  <td style={{ padding: '10px' }}>
                    <span style={{
                      background: isPublished ? '#d1fae5' : '#fef3c7',
                      color: isPublished ? '#065f46' : '#92400e',
                      padding: '3px 8px',
                      borderRadius: '999px',
                      fontSize: '12px',
                      fontWeight: 600
                    }}>
                      {post.status}
                    </span>
                  </td>
                  <td style={{ padding: '10px', whiteSpace: 'nowrap' }}>
                    {!isPublished && (
                      <button
                        onClick={() => handlePublishNow(post.postId)}
                        style={{
                          padding: '5px 10px',
                          marginRight: '6px',
                          background: '#059669',
                          color: '#fff',
                          border: 'none',
                          borderRadius: '5px',
                          fontSize: '12px',
                          cursor: 'pointer'
                        }}
                      >
                        Publish Now
                      </button>
                    )}
                    <button
                      onClick={() => handleDelete(post.postId)}
                      style={{
                        padding: '5px 10px',
                        background: '#fee2e2',
                        color: '#991b1b',
                        border: 'none',
                        borderRadius: '5px',
                        fontSize: '12px',
                        cursor: 'pointer'
                      }}
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </section>
  );
}