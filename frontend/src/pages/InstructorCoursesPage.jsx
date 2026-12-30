import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import {
  archiveCourse,
  createCourse,
  fetchMyCourses,
  restoreCourse,
  submitCourse,
  updateCourse,
} from '../services/courseService';
import '../styles/adminPortal.css';

const LEVELS = ['Beginner', 'Intermediate', 'Advanced'];

function badgeClass(status) {
  const s = String(status || '').toUpperCase();
  if (s === 'APPROVED') return 'pill-approved';
  if (s === 'PENDING' || s === 'PENDING_REVIEW') return 'pill-pending';
  if (s === 'REJECTED') return 'pill-rejected';
  return 'pill-deactivated';
}

function fmtDate(val) {
  if (!val) return '—';
  return String(val).replace('T', ' ').slice(0, 16);
}

export default function InstructorCoursesPage() {
  const { user } = useAuth();
  const [courses, setCourses] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  // Create form state
  const [showCreate, setShowCreate] = useState(false);
  const [newTitle, setNewTitle] = useState('');
  const [newDescription, setNewDescription] = useState('');
  const [newLevel, setNewLevel] = useState('Beginner');
  const [newPrice, setNewPrice] = useState('4000');
  const [submitImmediately, setSubmitImmediately] = useState(true);

  // Edit modal state
  const [editingCourse, setEditingCourse] = useState(null);
  const [editTitle, setEditTitle] = useState('');
  const [editDescription, setEditDescription] = useState('');
  const [editLevel, setEditLevel] = useState('Beginner');
  const [editPrice, setEditPrice] = useState('');
  const [changeSummary, setChangeSummary] = useState('');
  const [editResubmit, setEditResubmit] = useState(true);

  const loadCourses = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchMyCourses();
      setCourses(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err?.message || 'Failed to load your courses.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadCourses();
  }, [loadCourses]);

  const handleCreateSubmit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const created = await createCourse({
        title: newTitle.trim(),
        description: newDescription.trim(),
        level: newLevel,
        price: Number(newPrice),
        submitForReview: submitImmediately,
      });
      setNotice(
        created.approvalStatus === 'PENDING'
          ? `Course "${created.title}" submitted for administrator approval.`
          : `Course "${created.title}" saved as DRAFT.`
      );
      setNewTitle('');
      setNewDescription('');
      setNewLevel('Beginner');
      setNewPrice('4000');
      setShowCreate(false);
      await loadCourses();
    } catch (err) {
      setError(err?.message || 'Failed to create course.');
    } finally {
      setBusy(false);
    }
  };

  const openEditModal = (course) => {
    setEditingCourse(course);
    const seed = course.pendingRevision || course;
    setEditTitle(course.pendingRevision ? seed.proposedTitle : course.title || '');
    setEditDescription(course.pendingRevision ? seed.proposedDescription || '' : course.description || '');
    setEditLevel(course.pendingRevision ? seed.proposedLevel || 'Beginner' : course.level || 'Beginner');
    setEditPrice(String(course.pendingRevision ? seed.proposedPrice : course.price ?? 0));
    setChangeSummary(course.pendingRevision?.changeSummary || '');
    setEditResubmit(course.approvalStatus === 'REJECTED' || course.approvalStatus === 'DRAFT');
    setError('');
    setNotice('');
  };

  const handleEditSubmit = async (e) => {
    e.preventDefault();
    if (!editingCourse) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const updated = await updateCourse(editingCourse.courseId, {
        title: editTitle.trim(),
        description: editDescription.trim(),
        level: editLevel,
        price: Number(editPrice),
        submitForReview: editResubmit,
        changeSummary: changeSummary.trim() || undefined,
      });
      if (editingCourse.approvalStatus === 'APPROVED') {
        setNotice(
          `Staged revision submitted for "${editingCourse.title}". Your currently published course remains live until an administrator approves the revision.`
        );
      } else {
        setNotice(`Updated "${updated.title}" (${updated.approvalStatus}).`);
      }
      setEditingCourse(null);
      await loadCourses();
    } catch (err) {
      setError(err?.message || 'Failed to save course changes.');
    } finally {
      setBusy(false);
    }
  };

  const handleSubmitForReview = async (course) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await submitCourse(course.courseId, 'Submitted by instructor for review.');
      setNotice(`"${course.title}" submitted for administrator approval.`);
      await loadCourses();
    } catch (err) {
      setError(err?.message || 'Unable to submit course.');
    } finally {
      setBusy(false);
    }
  };

  const handleToggleArchive = async (course) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      if (course.isActive) {
        await archiveCourse(course.courseId, 'Archived by instructor.');
        setNotice(`"${course.title}" archived. Existing student enrollments remain preserved.`);
      } else {
        await restoreCourse(course.courseId, 'Restored by instructor.');
        setNotice(`"${course.title}" restored to active status.`);
      }
      await loadCourses();
    } catch (err) {
      setError(err?.message || 'Unable to update course status.');
    } finally {
      setBusy(false);
    }
  };

  const publishedCount = courses.filter((c) => c.approvalStatus === 'APPROVED' && c.isActive).length;
  const pendingCount = courses.filter((c) => c.approvalStatus === 'PENDING').length;
  const stagedRevCount = courses.filter((c) => c.pendingRevisionStatus === 'PENDING_REVIEW').length;

  return (
    <div className="admin-portal">
      <div className="admin-header">
        <div>
          <h1>Instructor Course Studio</h1>
          <p>
            Manage courses authored by <strong>{user?.name}</strong>. New courses require administrator approval; edits to live courses are staged for review without disrupting active learners.
          </p>
        </div>
        <div className="admin-actions">
          <button
            type="button"
            className="admin-btn"
            onClick={loadCourses}
            disabled={loading}
          >
            Refresh
          </button>
          <button
            type="button"
            className="admin-btn admin-btn-primary"
            onClick={() => setShowCreate((v) => !v)}
          >
            {showCreate ? 'Close Form' : '+ New Course'}
          </button>
        </div>
      </div>

      {error && <div className="admin-alert admin-alert-error">{error}</div>}
      {notice && <div className="admin-alert admin-alert-success">{notice}</div>}

      <div className="admin-kpi-grid">
        <div className="admin-kpi-card">
          <div className="admin-kpi-label">My Courses</div>
          <div className="admin-kpi-value">{courses.length}</div>
          <div className="admin-kpi-sub">Total authored courses</div>
        </div>
        <div className="admin-kpi-card">
          <div className="admin-kpi-label">Published &amp; Live</div>
          <div className="admin-kpi-value">{publishedCount}</div>
          <div className="admin-kpi-sub">Visible in public marketplace</div>
        </div>
        <div className="admin-kpi-card">
          <div className="admin-kpi-label">Pending Initial Approval</div>
          <div className="admin-kpi-value">{pendingCount}</div>
          <div className="admin-kpi-sub">Awaiting admin review</div>
        </div>
        <div className="admin-kpi-card">
          <div className="admin-kpi-label">Pending Staged Revisions</div>
          <div className="admin-kpi-value">{stagedRevCount}</div>
          <div className="admin-kpi-sub">Live course stays published</div>
        </div>
      </div>

      {showCreate && (
        <section className="admin-panel">
          <div className="admin-panel-head">
            <h2>Create New Course</h2>
          </div>
          <form onSubmit={handleCreateSubmit} style={{ display: 'grid', gap: '12px' }}>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '12px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>
                  Course Title
                </label>
                <input
                  className="admin-input"
                  style={{ width: '100%', boxSizing: 'border-box' }}
                  value={newTitle}
                  onChange={(e) => setNewTitle(e.target.value)}
                  placeholder="e.g. Cloud Architecture with Spring Boot"
                  required
                  minLength={3}
                  maxLength={200}
                />
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>
                  Level
                </label>
                <select
                  className="admin-select"
                  style={{ width: '100%' }}
                  value={newLevel}
                  onChange={(e) => setNewLevel(e.target.value)}
                >
                  {LEVELS.map((l) => (
                    <option key={l} value={l}>{l}</option>
                  ))}
                </select>
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>
                  Price (BDT)
                </label>
                <input
                  className="admin-input"
                  style={{ width: '100%', boxSizing: 'border-box', minWidth: 0 }}
                  type="number"
                  min="0"
                  step="0.01"
                  value={newPrice}
                  onChange={(e) => setNewPrice(e.target.value)}
                  required
                />
              </div>
            </div>

            <div>
              <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>
                Course Description
              </label>
              <textarea
                style={{ width: '100%', minHeight: '80px', padding: '10px', borderRadius: '8px', border: '1px solid #cbd5e1', fontFamily: 'inherit', boxSizing: 'border-box' }}
                value={newDescription}
                onChange={(e) => setNewDescription(e.target.value)}
                placeholder="Describe curriculum, learning outcomes, and prerequisites..."
                required
              />
            </div>

            <label style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', fontSize: '13px' }}>
              <input
                type="checkbox"
                checked={submitImmediately}
                onChange={(e) => setSubmitImmediately(e.target.checked)}
              />
              Submit immediately for administrator approval (uncheck to save as DRAFT)
            </label>

            <div className="admin-actions">
              <button type="submit" className="admin-btn admin-btn-primary" disabled={busy}>
                {busy ? 'Saving...' : submitImmediately ? 'Submit Course for Approval' : 'Save Draft'}
              </button>
              <button type="button" className="admin-btn" onClick={() => setShowCreate(false)}>
                Cancel
              </button>
            </div>
          </form>
        </section>
      )}

      <section className="admin-panel">
        <div className="admin-panel-head">
          <h2>My Courses ({courses.length})</h2>
        </div>

        {loading ? (
          <p style={{ color: '#64748b' }}>Loading your courses...</p>
        ) : courses.length === 0 ? (
          <p style={{ color: '#64748b', margin: 0 }}>
            You haven&apos;t created any courses yet. Click &ldquo;+ New Course&rdquo; to submit your first course.
          </p>
        ) : (
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>Course</th>
                  <th>Level &amp; Price</th>
                  <th>Approval Status</th>
                  <th>Staged Revision</th>
                  <th>Enrollments</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {courses.map((c) => (
                  <tr key={c.courseId}>
                    <td>
                      <strong>#{c.courseId} {c.title}</strong>
                      <div style={{ fontSize: '12px', color: '#64748b', marginTop: '2px' }}>
                        {c.description || 'No description'}
                      </div>
                      {!c.isActive && (
                        <div style={{ marginTop: '4px' }}>
                          <span className="admin-pill pill-deactivated">ARCHIVED (hidden from new buyers)</span>
                        </div>
                      )}
                      {c.approvalStatus === 'REJECTED' && c.rejectionReason && (
                        <div style={{ fontSize: '12px', color: '#991b1b', marginTop: '4px' }}>
                          <strong>Admin Feedback:</strong> {c.rejectionReason}
                        </div>
                      )}
                    </td>
                    <td>
                      <div>{c.level || 'All Levels'}</div>
                      <strong>৳{Number(c.price || 0).toFixed(2)}</strong>
                    </td>
                    <td>
                      <span className={`admin-pill ${badgeClass(c.approvalStatus)}`}>
                        {c.approvalStatus}
                      </span>
                      <div style={{ fontSize: '11px', color: '#64748b', marginTop: '4px' }}>
                        Updated {fmtDate(c.updatedAt)}
                      </div>
                    </td>
                    <td>
                      {c.pendingRevisionStatus ? (
                        <div>
                          <span className={`admin-pill ${badgeClass(c.pendingRevisionStatus)}`}>
                            {c.pendingRevisionStatus}
                          </span>
                          {c.pendingRevision && (
                            <div style={{ fontSize: '11px', color: '#475569', marginTop: '4px' }}>
                              Proposed: <strong>{c.pendingRevision.proposedTitle}</strong> (৳{Number(c.pendingRevision.proposedPrice).toFixed(2)})
                            </div>
                          )}
                          {c.pendingRevisionStatus === 'REJECTED' && c.latestRevision?.reviewNotes && (
                            <div style={{ fontSize: '11px', color: '#991b1b', marginTop: '4px' }}>
                              Notes: {c.latestRevision.reviewNotes}
                            </div>
                          )}
                        </div>
                      ) : (
                        <span style={{ color: '#94a3b8' }}>None</span>
                      )}
                    </td>
                    <td>{c.enrollmentCount}</td>
                    <td>
                      <div className="admin-actions">
                        <button
                          type="button"
                          className="admin-btn admin-btn-primary"
                          onClick={() => openEditModal(c)}
                          disabled={busy}
                        >
                          {c.approvalStatus === 'APPROVED' ? 'Propose Edit' : 'Edit'}
                        </button>
                        {(c.approvalStatus === 'DRAFT' || c.approvalStatus === 'REJECTED') && (
                          <button
                            type="button"
                            className="admin-btn admin-btn-approve"
                            onClick={() => handleSubmitForReview(c)}
                            disabled={busy}
                          >
                            {c.approvalStatus === 'REJECTED' ? 'Resubmit' : 'Submit'}
                          </button>
                        )}
                        <button
                          type="button"
                          className="admin-btn"
                          onClick={() => handleToggleArchive(c)}
                          disabled={busy}
                        >
                          {c.isActive ? 'Archive' : 'Restore'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {editingCourse && (
        <div className="admin-modal-backdrop" onClick={() => !busy && setEditingCourse(null)}>
          <div className="admin-modal" onClick={(e) => e.stopPropagation()}>
            <h3>
              {editingCourse.approvalStatus === 'APPROVED'
                ? `Propose Revision — #${editingCourse.courseId}`
                : `Edit Course — #${editingCourse.courseId}`}
            </h3>
            {editingCourse.approvalStatus === 'APPROVED' && (
              <div className="admin-alert" style={{ background: '#fefce8', border: '1px solid #fde047', color: '#713f12', marginBottom: '12px' }}>
                This course is currently <strong>APPROVED</strong> and live. Saving changes creates a <strong>staged revision</strong> for administrator review while keeping the existing live course published.
              </div>
            )}
            <form onSubmit={handleEditSubmit} style={{ display: 'grid', gap: '10px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Title</label>
                <input
                  className="admin-input"
                  style={{ width: '100%', boxSizing: 'border-box' }}
                  value={editTitle}
                  onChange={(e) => setEditTitle(e.target.value)}
                  required
                  minLength={3}
                  maxLength={200}
                />
              </div>
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px' }}>
                <div>
                  <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Level</label>
                  <select
                    className="admin-select"
                    style={{ width: '100%' }}
                    value={editLevel}
                    onChange={(e) => setEditLevel(e.target.value)}
                  >
                    {LEVELS.map((l) => (
                      <option key={l} value={l}>{l}</option>
                    ))}
                  </select>
                </div>
                <div>
                  <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Price (BDT)</label>
                  <input
                    className="admin-input"
                    style={{ width: '100%', boxSizing: 'border-box', minWidth: 0 }}
                    type="number"
                    min="0"
                    step="0.01"
                    value={editPrice}
                    onChange={(e) => setEditPrice(e.target.value)}
                    required
                  />
                </div>
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>Description</label>
                <textarea
                  value={editDescription}
                  onChange={(e) => setEditDescription(e.target.value)}
                  required
                  style={{ margin: 0 }}
                />
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, marginBottom: '4px' }}>
                  Summary of Changes (for reviewer)
                </label>
                <input
                  className="admin-input"
                  style={{ width: '100%', boxSizing: 'border-box' }}
                  value={changeSummary}
                  onChange={(e) => setChangeSummary(e.target.value)}
                  placeholder="e.g. Updated syllabus and adjusted pricing"
                />
              </div>
              {(editingCourse.approvalStatus === 'DRAFT' || editingCourse.approvalStatus === 'REJECTED') && (
                <label style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', fontSize: '13px' }}>
                  <input
                    type="checkbox"
                    checked={editResubmit}
                    onChange={(e) => setEditResubmit(e.target.checked)}
                  />
                  Submit for administrator review right away
                </label>
              )}
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px', marginTop: '8px' }}>
                <button type="button" className="admin-btn" disabled={busy} onClick={() => setEditingCourse(null)}>
                  Cancel
                </button>
                <button type="submit" className="admin-btn admin-btn-primary" disabled={busy}>
                  {busy
                    ? 'Saving...'
                    : editingCourse.approvalStatus === 'APPROVED'
                      ? 'Submit Staged Revision'
                      : 'Save Changes'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
