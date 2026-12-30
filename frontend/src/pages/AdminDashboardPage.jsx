import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import {
  approveCourse,
  approveCourseRevision,
  approveUser,
  deactivateUser,
  fetchAdminAuditLogs,
  fetchAdminCourseRevisions,
  fetchAdminCourses,
  fetchAdminDashboard,
  fetchAdminEnrollments,
  fetchAdminPayments,
  fetchAdminUserDetail,
  fetchAdminUsers,
  refundAdminPayment,
  rejectCourse,
  rejectCourseRevision,
  rejectUser,
  removeUserSafely,
  restoreUser,
  suspendUser,
} from '../services/adminService';
import { downloadInvoicePdf } from '../services/checkoutService';
import '../styles/adminPortal.css';

function fmtDate(val) {
  if (!val) return '—';
  return String(val).replace('T', ' ').slice(0, 16);
}

function statusPillClass(status) {
  const s = String(status || '').toUpperCase();
  if (['APPROVED', 'ACTIVE', 'PAID', 'COMPLETED'].includes(s)) return 'pill-approved';
  if (s === 'PENDING') return 'pill-pending';
  if (['REJECTED', 'SUSPENDED', 'FAILED'].includes(s)) return 'pill-rejected';
  return 'pill-deactivated';
}

export default function AdminDashboardPage() {
  const { user: currentAdmin } = useAuth();
  const [activeTab, setActiveTab] = useState('overview');
  const [queueFilter, setQueueFilter] = useState('STUDENT');

  const [dashboard, setDashboard] = useState(null);
  const [users, setUsers] = useState([]);
  const [courses, setCourses] = useState([]);
  const [enrollments, setEnrollments] = useState([]);
  const [payments, setPayments] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);

  // User filters
  const [userRole, setUserRole] = useState('ALL');
  const [userApproval, setUserApproval] = useState('ALL');
  const [userAccountStatus, setUserAccountStatus] = useState('ALL');
  const [userSearch, setUserSearch] = useState('');
  const [includeDeleted, setIncludeDeleted] = useState(false);

  // Course / enrollment / payment / audit filters
  const [courseApproval, setCourseApproval] = useState('ALL');
  const [courseSearch, setCourseSearch] = useState('');
  const [enrollmentStatus, setEnrollmentStatus] = useState('ALL');
  const [paymentStatus, setPaymentStatus] = useState('ALL');
  const [auditTarget, setAuditTarget] = useState('ALL');

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  // Modals
  const [selectedUser, setSelectedUser] = useState(null);
  const [pendingAction, setPendingAction] = useState(null);
  const [actionReason, setActionReason] = useState('');

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [dash, userList, courseList, enrollList, payList, logList] = await Promise.all([
        fetchAdminDashboard(),
        fetchAdminUsers({
          role: userRole,
          approvalStatus: userApproval,
          accountStatus: userAccountStatus,
          search: userSearch.trim(),
          includeDeleted,
        }),
        fetchAdminCourses({
          approvalStatus: courseApproval,
          search: courseSearch.trim(),
        }),
        fetchAdminEnrollments(enrollmentStatus),
        fetchAdminPayments(paymentStatus),
        fetchAdminAuditLogs({ targetType: auditTarget, limit: 100 }),
      ]);
      setDashboard(dash);
      setUsers(userList || []);
      setCourses(courseList || []);
      setEnrollments(enrollList || []);
      setPayments(payList || []);
      setAuditLogs(logList || []);
    } catch (err) {
      setError(err?.message || 'Failed to load administrator data.');
    } finally {
      setLoading(false);
    }
  }, [
    userRole,
    userApproval,
    userAccountStatus,
    userSearch,
    includeDeleted,
    courseApproval,
    courseSearch,
    enrollmentStatus,
    paymentStatus,
    auditTarget,
  ]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const [pendingUsersAll, setPendingUsersAll] = useState([]);
  const [pendingCoursesAll, setPendingCoursesAll] = useState([]);
  const [pendingRevisionsAll, setPendingRevisionsAll] = useState([]);

  const loadQueues = useCallback(async () => {
    try {
      const [pUsers, pCourses, pRevs] = await Promise.all([
        fetchAdminUsers({ approvalStatus: 'PENDING' }),
        fetchAdminCourses({ approvalStatus: 'PENDING' }),
        fetchAdminCourseRevisions('PENDING_REVIEW'),
      ]);
      setPendingUsersAll(pUsers || []);
      setPendingCoursesAll(pCourses || []);
      setPendingRevisionsAll(pRevs || []);
    } catch {
      // Errors surfaced by primary loadAll
    }
  }, []);

  useEffect(() => {
    loadQueues();
  }, [loadQueues]);

  const refreshEverything = async () => {
    await Promise.all([loadAll(), loadQueues()]);
  };

  const openActionModal = (type, target, title, description, requireReason = false) => {
    setPendingAction({ type, target, title, description, requireReason });
    setActionReason('');
    setError('');
    setNotice('');
  };

  const executePendingAction = async (e) => {
    e.preventDefault();
    if (!pendingAction) return;
    if (pendingAction.requireReason && !actionReason.trim()) {
      setError('Please provide a reason for this administrative action.');
      return;
    }

    setBusy(true);
    setError('');
    setNotice('');
    try {
      const { type, target } = pendingAction;
      if (type === 'APPROVE_USER') {
        await approveUser(target.userId, actionReason);
        setNotice(`Approved ${target.name} (${target.role}).`);
      } else if (type === 'REJECT_USER') {
        await rejectUser(target.userId, actionReason);
        setNotice(`Rejected ${target.name} (${target.role}).`);
      } else if (type === 'SUSPEND_USER') {
        await suspendUser(target.userId, actionReason);
        setNotice(`Suspended ${target.name} and revoked active sessions.`);
      } else if (type === 'DEACTIVATE_USER') {
        await deactivateUser(target.userId, actionReason);
        setNotice(`Deactivated ${target.name} and revoked active sessions.`);
      } else if (type === 'RESTORE_USER') {
        await restoreUser(target.userId, actionReason);
        setNotice(`Restored ${target.name} to ACTIVE status.`);
      } else if (type === 'REMOVE_USER') {
        await removeUserSafely(target.userId, actionReason);
        setNotice(`Safely soft-removed ${target.name} while preserving financial/academic history.`);
      } else if (type === 'APPROVE_COURSE') {
        await approveCourse(target.courseId, actionReason);
        setNotice(`Approved course "${target.title}".`);
      } else if (type === 'REJECT_COURSE') {
        await rejectCourse(target.courseId, actionReason);
        setNotice(`Rejected course "${target.title}".`);
      } else if (type === 'APPROVE_REVISION') {
        await approveCourseRevision(target.revisionId, actionReason);
        setNotice(`Approved staged revision #${target.revisionId} and promoted changes to live course #${target.courseId}.`);
      } else if (type === 'REJECT_REVISION') {
        await rejectCourseRevision(target.revisionId, actionReason);
        setNotice(`Rejected staged revision #${target.revisionId}. Live course #${target.courseId} remains unchanged.`);
      } else if (type === 'REFUND_PAYMENT') {
        const res = await refundAdminPayment(target.paymentId, actionReason);
        setNotice(
          `Refunded payment #${target.paymentId} (৳${Number(res.refundedAmount || 0).toFixed(2)}). Restored ${res.restoredRewardPoints || 0} pts and reversed ${res.reversedCommissionsCount || 0} affiliate commission(s).`
        );
      }

      setPendingAction(null);
      setActionReason('');
      setSelectedUser(null);
      await refreshEverything();
    } catch (err) {
      setError(err?.message || 'Administrative action failed.');
    } finally {
      setBusy(false);
    }
  };

  const handleInspectUser = async (userId) => {
    setError('');
    try {
      const detail = await fetchAdminUserDetail(userId);
      setSelectedUser(detail);
    } catch (err) {
      setError(err?.message || 'Unable to load user details.');
    }
  };

  const handleDownloadInvoice = async (invoiceId, invoiceNumber) => {
    setError('');
    try {
      await downloadInvoicePdf(invoiceId, invoiceNumber);
    } catch (err) {
      setError(err?.message || 'Unable to download invoice PDF.');
    }
  };

  const pendingStudents = pendingUsersAll.filter((u) => u.role === 'STUDENT');
  const pendingInstructors = pendingUsersAll.filter((u) => u.role === 'INSTRUCTOR');
  const pendingAffiliates = pendingUsersAll.filter((u) => u.role === 'AFFILIATE');
  const totalPendingQueues =
    pendingUsersAll.length + pendingCoursesAll.length + pendingRevisionsAll.length;

  return (
    <div className="admin-portal">
      <div className="admin-header">
        <div>
          <h1>Admin Portal &amp; Platform Governance</h1>
          <p>
            Signed in as <strong>{currentAdmin?.name}</strong> ({currentAdmin?.email}) · Manage user approvals, course reviews, accounts, monitoring, and audit logs.
          </p>
        </div>
        <button
          type="button"
          className="admin-btn admin-btn-primary"
          onClick={refreshEverything}
          disabled={loading}
        >
          {loading ? 'Refreshing...' : 'Refresh Live Data'}
        </button>
      </div>

      {error && <div className="admin-alert admin-alert-error">{error}</div>}
      {notice && <div className="admin-alert admin-alert-success">{notice}</div>}

      <div className="admin-tabs" role="tablist">
        <button
          type="button"
          className={`admin-tab ${activeTab === 'overview' ? 'active' : ''}`}
          onClick={() => setActiveTab('overview')}
        >
          Overview
        </button>
        <button
          type="button"
          className={`admin-tab ${activeTab === 'approvals' ? 'active' : ''}`}
          onClick={() => setActiveTab('approvals')}
        >
          Approval Queues
          {totalPendingQueues > 0 && (
            <span className="admin-tab-badge">{totalPendingQueues}</span>
          )}
        </button>
        <button
          type="button"
          className={`admin-tab ${activeTab === 'users' ? 'active' : ''}`}
          onClick={() => setActiveTab('users')}
        >
          User Management ({dashboard?.totalUsers ?? users.length})
        </button>
        <button
          type="button"
          className={`admin-tab ${activeTab === 'courses' ? 'active' : ''}`}
          onClick={() => setActiveTab('courses')}
        >
          Courses ({dashboard?.totalCourses ?? courses.length})
        </button>
        <button
          type="button"
          className={`admin-tab ${activeTab === 'payments' ? 'active' : ''}`}
          onClick={() => setActiveTab('payments')}
        >
          Payments ({dashboard?.totalPayments ?? payments.length})
        </button>
        <button
          type="button"
          className={`admin-tab ${activeTab === 'enrollments' ? 'active' : ''}`}
          onClick={() => setActiveTab('enrollments')}
        >
          Enrollments ({dashboard?.totalEnrollments ?? enrollments.length})
        </button>
        <button
          type="button"
          className={`admin-tab ${activeTab === 'audit' ? 'active' : ''}`}
          onClick={() => setActiveTab('audit')}
        >
          Audit Logs ({auditLogs.length})
        </button>
      </div>

      {/* ================= TAB 1: OVERVIEW ================= */}
      {activeTab === 'overview' && dashboard && (
        <>
          <div className="admin-kpi-grid">
            <div className="admin-kpi-card">
              <div className="admin-kpi-label">Registered Users</div>
              <div className="admin-kpi-value">{dashboard.totalUsers}</div>
              <div className="admin-kpi-sub">
                {dashboard.totalStudents} Students · {dashboard.totalInstructors} Teachers · {dashboard.totalAffiliates} Affiliates · {dashboard.totalAdmins} Admin
              </div>
            </div>
            <div className="admin-kpi-card">
              <div className="admin-kpi-label">Pending Applications</div>
              <div className="admin-kpi-value">{dashboard.pendingApplications}</div>
              <div className="admin-kpi-sub">
                {dashboard.pendingStudents} Students · {dashboard.pendingInstructors} Teachers · {dashboard.pendingAffiliates} Affiliates
              </div>
            </div>
            <div className="admin-kpi-card">
              <div className="admin-kpi-label">Courses</div>
              <div className="admin-kpi-value">{dashboard.totalCourses}</div>
              <div className="admin-kpi-sub">
                {dashboard.approvedCourses} Published · {dashboard.pendingCourses} Pending · {dashboard.pendingRevisions ?? 0} Revisions · {dashboard.rejectedCourses} Rejected
              </div>
            </div>
            <div className="admin-kpi-card">
              <div className="admin-kpi-label">Enrollments</div>
              <div className="admin-kpi-value">{dashboard.totalEnrollments}</div>
              <div className="admin-kpi-sub">
                {dashboard.activeEnrollments} Active · {dashboard.completedEnrollments} Completed · {dashboard.pendingEnrollments} Pending
              </div>
            </div>
            <div className="admin-kpi-card">
              <div className="admin-kpi-label">Paid Revenue</div>
              <div className="admin-kpi-value">৳{Number(dashboard.totalPaidRevenue || 0).toFixed(2)}</div>
              <div className="admin-kpi-sub">
                {dashboard.paidPayments} Paid · {dashboard.failedPayments} Failed · {dashboard.refundedPayments} Refunded
              </div>
            </div>
            <div className="admin-kpi-card">
              <div className="admin-kpi-label">Account Health</div>
              <div className="admin-kpi-value">{dashboard.activeUsers}</div>
              <div className="admin-kpi-sub">
                {dashboard.approvedUsers} Approved · {dashboard.rejectedUsers} Rejected · {dashboard.suspendedUsers} Suspended · {dashboard.deactivatedUsers} Deactivated
              </div>
            </div>
          </div>

          <section className="admin-panel">
            <div className="admin-panel-head">
              <h2>Recent Administrative Activity</h2>
              <button type="button" className="admin-btn" onClick={() => setActiveTab('audit')}>
                View Full Audit Log &rarr;
              </button>
            </div>
            {dashboard.recentActivity?.length ? (
              <div className="admin-table-wrap">
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th>Time</th>
                      <th>Administrator</th>
                      <th>Action</th>
                      <th>Target</th>
                      <th>Transition</th>
                      <th>Reason</th>
                    </tr>
                  </thead>
                  <tbody>
                    {dashboard.recentActivity.map((log) => (
                      <tr key={log.auditId}>
                        <td>{fmtDate(log.createdAt)}</td>
                        <td>{log.adminName}</td>
                        <td><strong>{log.action}</strong></td>
                        <td>{log.targetType} #{log.targetId ?? '—'}</td>
                        <td>{log.previousState || '—'} &rarr; {log.newState || '—'}</td>
                        <td>{log.reason || '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <p style={{ color: '#64748b', margin: 0 }}>No administrative audit activity recorded yet.</p>
            )}
          </section>
        </>
      )}

      {/* ================= TAB 2: APPROVAL QUEUES ================= */}
      {activeTab === 'approvals' && (
        <>
          <div className="admin-queue-grid">
            <button
              type="button"
              className={`admin-queue-card ${queueFilter === 'STUDENT' ? 'active' : ''}`}
              onClick={() => setQueueFilter('STUDENT')}
            >
              <div className="admin-kpi-label">Pending Students</div>
              <div className="admin-kpi-value">{pendingStudents.length}</div>
            </button>
            <button
              type="button"
              className={`admin-queue-card ${queueFilter === 'INSTRUCTOR' ? 'active' : ''}`}
              onClick={() => setQueueFilter('INSTRUCTOR')}
            >
              <div className="admin-kpi-label">Pending Teachers</div>
              <div className="admin-kpi-value">{pendingInstructors.length}</div>
            </button>
            <button
              type="button"
              className={`admin-queue-card ${queueFilter === 'AFFILIATE' ? 'active' : ''}`}
              onClick={() => setQueueFilter('AFFILIATE')}
            >
              <div className="admin-kpi-label">Pending Affiliates</div>
              <div className="admin-kpi-value">{pendingAffiliates.length}</div>
            </button>
            <button
              type="button"
              className={`admin-queue-card ${queueFilter === 'COURSE' ? 'active' : ''}`}
              onClick={() => setQueueFilter('COURSE')}
            >
              <div className="admin-kpi-label">Pending Courses</div>
              <div className="admin-kpi-value">{pendingCoursesAll.length}</div>
            </button>
            <button
              type="button"
              className={`admin-queue-card ${queueFilter === 'REVISION' ? 'active' : ''}`}
              onClick={() => setQueueFilter('REVISION')}
            >
              <div className="admin-kpi-label">Staged Revisions</div>
              <div className="admin-kpi-value">{pendingRevisionsAll.length}</div>
            </button>
          </div>

          {queueFilter === 'REVISION' ? (
            <section className="admin-panel">
              <div className="admin-panel-head">
                <h2>Pending Staged Course Revisions ({pendingRevisionsAll.length})</h2>
              </div>
              {pendingRevisionsAll.length === 0 ? (
                <p style={{ color: '#64748b', margin: 0 }}>No pending staged course revisions.</p>
              ) : (
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>Revision / Course</th>
                        <th>Current Live Version</th>
                        <th>Proposed Changes</th>
                        <th>Summary &amp; Submitted</th>
                        <th>Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {pendingRevisionsAll.map((rev) => (
                        <tr key={rev.revisionId}>
                          <td>
                            <strong>Rev #{rev.revisionId}</strong>
                            <div style={{ fontSize: '12px', color: '#475569' }}>Course #{rev.courseId}</div>
                            <div style={{ fontSize: '12px', color: '#64748b' }}>By {rev.instructorName}</div>
                          </td>
                          <td>
                            <div><strong>{rev.currentTitle}</strong></div>
                            <div style={{ fontSize: '12px', color: '#475569' }}>
                              {rev.currentLevel || 'All Levels'} · ৳{Number(rev.currentPrice || 0).toFixed(2)}
                            </div>
                            <div style={{ fontSize: '12px', color: '#64748b', marginTop: '4px' }}>
                              {rev.currentDescription || '—'}
                            </div>
                          </td>
                          <td>
                            <div style={{ color: rev.proposedTitle !== rev.currentTitle ? '#15803d' : 'inherit' }}>
                              <strong>{rev.proposedTitle}</strong>
                            </div>
                            <div style={{ fontSize: '12px', color: '#15803d' }}>
                              {rev.proposedLevel || 'All Levels'} · ৳{Number(rev.proposedPrice || 0).toFixed(2)}
                            </div>
                            <div style={{ fontSize: '12px', color: '#334155', marginTop: '4px' }}>
                              {rev.proposedDescription || '—'}
                            </div>
                          </td>
                          <td>
                            <div style={{ fontSize: '12px' }}>{rev.changeSummary || 'No summary provided'}</div>
                            <div style={{ fontSize: '11px', color: '#64748b', marginTop: '4px' }}>
                              {fmtDate(rev.submittedAt)}
                            </div>
                          </td>
                          <td>
                            <div className="admin-actions">
                              <button
                                type="button"
                                className="admin-btn admin-btn-approve"
                                onClick={() =>
                                  openActionModal(
                                    'APPROVE_REVISION',
                                    rev,
                                    `Approve Revision #${rev.revisionId}`,
                                    `Promote proposed changes onto live Course #${rev.courseId} ("${rev.proposedTitle}").`
                                  )
                                }
                              >
                                Approve &amp; Promote
                              </button>
                              <button
                                type="button"
                                className="admin-btn admin-btn-danger"
                                onClick={() =>
                                  openActionModal(
                                    'REJECT_REVISION',
                                    rev,
                                    `Reject Revision #${rev.revisionId}`,
                                    `Reject staged changes for Course #${rev.courseId}. The live published course will remain intact.`,
                                    true
                                  )
                                }
                              >
                                Reject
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
          ) : queueFilter === 'COURSE' ? (
            <section className="admin-panel">
              <div className="admin-panel-head">
                <h2>Pending Course Submissions ({pendingCoursesAll.length})</h2>
              </div>
              {pendingCoursesAll.length === 0 ? (
                <p style={{ color: '#64748b', margin: 0 }}>No pending course submissions.</p>
              ) : (
                <div className="admin-table-wrap">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>ID</th>
                        <th>Course Title</th>
                        <th>Instructor</th>
                        <th>Level</th>
                        <th>Price</th>
                        <th>Submitted</th>
                        <th>Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {pendingCoursesAll.map((c) => (
                        <tr key={c.courseId}>
                          <td>#{c.courseId}</td>
                          <td>
                            <strong>{c.title}</strong>
                            <div style={{ fontSize: '12px', color: '#64748b' }}>{c.description}</div>
                          </td>
                          <td>{c.instructorName}</td>
                          <td>{c.level || 'All Levels'}</td>
                          <td>৳{Number(c.price || 0).toFixed(2)}</td>
                          <td>{fmtDate(c.createdAt)}</td>
                          <td>
                            <div className="admin-actions">
                              <button
                                type="button"
                                className="admin-btn admin-btn-approve"
                                onClick={() =>
                                  openActionModal('APPROVE_COURSE', c, `Approve Course #${c.courseId}`, `Publish "${c.title}" to the marketplace.`)
                                }
                              >
                                Approve
                              </button>
                              <button
                                type="button"
                                className="admin-btn admin-btn-danger"
                                onClick={() =>
                                  openActionModal('REJECT_COURSE', c, `Reject Course #${c.courseId}`, `Provide feedback explaining why "${c.title}" was rejected.`, true)
                                }
                              >
                                Reject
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
          ) : (
            <section className="admin-panel">
              <div className="admin-panel-head">
                <h2>
                  Pending {queueFilter === 'INSTRUCTOR' ? 'Teacher' : queueFilter === 'AFFILIATE' ? 'Affiliate' : 'Student'} Applications
                </h2>
              </div>
              {(() => {
                const list =
                  queueFilter === 'INSTRUCTOR'
                    ? pendingInstructors
                    : queueFilter === 'AFFILIATE'
                      ? pendingAffiliates
                      : pendingStudents;
                if (list.length === 0) {
                  return <p style={{ color: '#64748b', margin: 0 }}>No pending applications in this queue.</p>;
                }
                return (
                  <div className="admin-table-wrap">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>ID</th>
                          <th>Applicant</th>
                          <th>Details</th>
                          <th>Registered</th>
                          <th>Actions</th>
                        </tr>
                      </thead>
                      <tbody>
                        {list.map((u) => (
                          <tr key={u.userId}>
                            <td>#{u.userId}</td>
                            <td>
                              <strong>{u.name}</strong>
                              <div style={{ fontSize: '12px', color: '#64748b' }}>{u.email}</div>
                            </td>
                            <td>
                              {u.role === 'STUDENT' && `${u.major || 'General'} · ${u.level || 'Student'}`}
                              {u.role === 'INSTRUCTOR' && (u.bio || 'Instructor applicant')}
                              {u.role === 'AFFILIATE' && `Referral code: ${u.referralCode || 'Pending'}`}
                            </td>
                            <td>{fmtDate(u.createdAt)}</td>
                            <td>
                              <div className="admin-actions">
                                <button
                                  type="button"
                                  className="admin-btn admin-btn-approve"
                                  onClick={() =>
                                    openActionModal('APPROVE_USER', u, `Approve ${u.name}`, `Grant ${u.role} access to ${u.email}.`)
                                  }
                                >
                                  Approve
                                </button>
                                <button
                                  type="button"
                                  className="admin-btn admin-btn-danger"
                                  onClick={() =>
                                    openActionModal('REJECT_USER', u, `Reject ${u.name}`, `Reject ${u.role} application for ${u.email}.`, true)
                                  }
                                >
                                  Reject
                                </button>
                              </div>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                );
              })()}
            </section>
          )}
        </>
      )}

      {/* ================= TAB 3: USER MANAGEMENT ================= */}
      {activeTab === 'users' && (
        <section className="admin-panel">
          <div className="admin-panel-head">
            <h2>User Management ({users.length})</h2>
          </div>

          <div className="admin-filters">
            <input
              type="text"
              className="admin-input"
              placeholder="Search by name, email, or user ID..."
              value={userSearch}
              onChange={(e) => setUserSearch(e.target.value)}
            />
            <select className="admin-select" value={userRole} onChange={(e) => setUserRole(e.target.value)}>
              <option value="ALL">All Roles</option>
              <option value="STUDENT">Students</option>
              <option value="INSTRUCTOR">Teachers (Instructors)</option>
              <option value="AFFILIATE">Affiliates</option>
              <option value="ADMIN">Administrators</option>
            </select>
            <select className="admin-select" value={userApproval} onChange={(e) => setUserApproval(e.target.value)}>
              <option value="ALL">All Approval States</option>
              <option value="PENDING">Pending</option>
              <option value="APPROVED">Approved</option>
              <option value="REJECTED">Rejected</option>
            </select>
            <select className="admin-select" value={userAccountStatus} onChange={(e) => setUserAccountStatus(e.target.value)}>
              <option value="ALL">All Account States</option>
              <option value="ACTIVE">Active</option>
              <option value="SUSPENDED">Suspended</option>
              <option value="DEACTIVATED">Deactivated</option>
            </select>
            <label style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px' }}>
              <input
                type="checkbox"
                checked={includeDeleted}
                onChange={(e) => setIncludeDeleted(e.target.checked)}
              />
              Show soft-removed
            </label>
          </div>

          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>User</th>
                  <th>Role</th>
                  <th>Approval</th>
                  <th>Account Status</th>
                  <th>Activity</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {users.length === 0 ? (
                  <tr>
                    <td colSpan="6" style={{ color: '#64748b' }}>No users match the selected filters.</td>
                  </tr>
                ) : (
                  users.map((u) => {
                    const isAdminAccount = u.role === 'ADMIN';
                    return (
                      <tr key={u.userId}>
                        <td>
                          <strong>#{u.userId} {u.name}</strong>
                          <div style={{ fontSize: '12px', color: '#64748b' }}>{u.email}</div>
                          {u.deletedAt && (
                            <div style={{ fontSize: '11px', color: '#991b1b' }}>
                              Soft-removed {fmtDate(u.deletedAt)}
                            </div>
                          )}
                        </td>
                        <td><span className="admin-pill pill-role">{u.role}</span></td>
                        <td>
                          <span className={`admin-pill ${statusPillClass(u.approvalStatus)}`}>
                            {u.approvalStatus}
                          </span>
                        </td>
                        <td>
                          <span className={`admin-pill ${statusPillClass(u.accountStatus)}`}>
                            {u.accountStatus}
                          </span>
                        </td>
                        <td style={{ fontSize: '12px', color: '#475569' }}>
                          {u.role === 'STUDENT' && `${u.enrollmentCount} enrollment(s) · ${u.rewardPoints ?? 0} pts`}
                          {u.role === 'INSTRUCTOR' && `${u.courseCount} course(s)`}
                          {u.role === 'AFFILIATE' && `Code: ${u.referralCode || '—'}`}
                          {u.role === 'ADMIN' && 'System Governance'}
                        </td>
                        <td>
                          <div className="admin-actions">
                            <button
                              type="button"
                              className="admin-btn"
                              onClick={() => handleInspectUser(u.userId)}
                            >
                              Details
                            </button>
                            {!isAdminAccount && u.approvalStatus !== 'APPROVED' && !u.deletedAt && (
                              <button
                                type="button"
                                className="admin-btn admin-btn-approve"
                                onClick={() =>
                                  openActionModal('APPROVE_USER', u, `Approve ${u.name}`, `Approve ${u.email} as ${u.role}.`)
                                }
                              >
                                Approve
                              </button>
                            )}
                            {!isAdminAccount && u.approvalStatus === 'PENDING' && !u.deletedAt && (
                              <button
                                type="button"
                                className="admin-btn admin-btn-danger"
                                onClick={() =>
                                  openActionModal('REJECT_USER', u, `Reject ${u.name}`, `Reject application for ${u.email}.`, true)
                                }
                              >
                                Reject
                              </button>
                            )}
                            {!isAdminAccount && u.accountStatus === 'ACTIVE' && !u.deletedAt && (
                              <>
                                <button
                                  type="button"
                                  className="admin-btn admin-btn-warn"
                                  onClick={() =>
                                    openActionModal('SUSPEND_USER', u, `Suspend ${u.name}`, `Suspend ${u.email} and invalidate all active tokens.`, true)
                                  }
                                >
                                  Suspend
                                </button>
                                <button
                                  type="button"
                                  className="admin-btn"
                                  onClick={() =>
                                    openActionModal('DEACTIVATE_USER', u, `Deactivate ${u.name}`, `Deactivate ${u.email} and revoke tokens.`, true)
                                  }
                                >
                                  Deactivate
                                </button>
                              </>
                            )}
                            {!isAdminAccount && (u.accountStatus !== 'ACTIVE' || u.deletedAt) && (
                              <button
                                type="button"
                                className="admin-btn admin-btn-primary"
                                onClick={() =>
                                  openActionModal('RESTORE_USER', u, `Restore ${u.name}`, `Restore ${u.email} back to ACTIVE status.`)
                                }
                              >
                                Restore
                              </button>
                            )}
                            {!isAdminAccount && !u.deletedAt && (
                              <button
                                type="button"
                                className="admin-btn admin-btn-danger"
                                onClick={() =>
                                  openActionModal('REMOVE_USER', u, `Safely Remove ${u.name}`, `Soft-remove ${u.email}. Financial and academic records remain preserved while login and tokens are revoked.`, true)
                                }
                              >
                                Remove
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* ================= TAB 4: COURSE MANAGEMENT ================= */}
      {activeTab === 'courses' && (
        <section className="admin-panel">
          <div className="admin-panel-head">
            <h2>Course Management ({courses.length})</h2>
          </div>
          <div className="admin-filters">
            <input
              type="text"
              className="admin-input"
              placeholder="Search course title, level, or ID..."
              value={courseSearch}
              onChange={(e) => setCourseSearch(e.target.value)}
            />
            <select className="admin-select" value={courseApproval} onChange={(e) => setCourseApproval(e.target.value)}>
              <option value="ALL">All Statuses</option>
              <option value="PENDING">Pending Approval</option>
              <option value="APPROVED">Approved / Published</option>
              <option value="REJECTED">Rejected</option>
            </select>
          </div>
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>Course</th>
                  <th>Instructor</th>
                  <th>Level</th>
                  <th>Price</th>
                  <th>Enrollments</th>
                  <th>Approval Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {courses.length === 0 ? (
                  <tr>
                    <td colSpan="7" style={{ color: '#64748b' }}>No courses found.</td>
                  </tr>
                ) : (
                  courses.map((c) => (
                    <tr key={c.courseId}>
                      <td>
                        <strong>#{c.courseId} {c.title}</strong>
                        {c.rejectionReason && (
                          <div style={{ fontSize: '12px', color: '#991b1b' }}>
                            Rejection reason: {c.rejectionReason}
                          </div>
                        )}
                      </td>
                      <td>
                        <div>{c.instructorName}</div>
                        <div style={{ fontSize: '11px', color: '#64748b' }}>{c.instructorEmail}</div>
                      </td>
                      <td>{c.level || 'All Levels'}</td>
                      <td><strong>৳{Number(c.price || 0).toFixed(2)}</strong></td>
                      <td>{c.enrollmentCount}</td>
                      <td>
                        <span className={`admin-pill ${statusPillClass(c.approvalStatus)}`}>
                          {c.approvalStatus}
                        </span>
                      </td>
                      <td>
                        <div className="admin-actions">
                          {c.approvalStatus !== 'APPROVED' && (
                            <button
                              type="button"
                              className="admin-btn admin-btn-approve"
                              onClick={() =>
                                openActionModal('APPROVE_COURSE', c, `Approve Course #${c.courseId}`, `Approve and publish "${c.title}".`)
                              }
                            >
                              Approve
                            </button>
                          )}
                          {c.approvalStatus !== 'REJECTED' && (
                            <button
                              type="button"
                              className="admin-btn admin-btn-danger"
                              onClick={() =>
                                openActionModal('REJECT_COURSE', c, `Reject Course #${c.courseId}`, `Reject "${c.title}" and record review feedback.`, true)
                              }
                            >
                              Reject
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* ================= TAB 5: PAYMENTS MONITORING ================= */}
      {activeTab === 'payments' && (
        <section className="admin-panel">
          <div className="admin-panel-head">
            <h2>Payment &amp; Transaction Monitoring ({payments.length})</h2>
            <select className="admin-select" value={paymentStatus} onChange={(e) => setPaymentStatus(e.target.value)}>
              <option value="ALL">All Statuses</option>
              <option value="PAID">Paid</option>
              <option value="PENDING">Pending</option>
              <option value="FAILED">Failed</option>
              <option value="REFUNDED">Refunded</option>
            </select>
          </div>
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>Payment ID</th>
                  <th>Student</th>
                  <th>Course</th>
                  <th>Method</th>
                  <th>Amount</th>
                  <th>Status</th>
                  <th>Invoice</th>
                  <th>Date</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {payments.length === 0 ? (
                  <tr>
                    <td colSpan="9" style={{ color: '#64748b' }}>No payment records found.</td>
                  </tr>
                ) : (
                  payments.map((p) => (
                    <tr key={p.paymentId}>
                      <td>#{p.paymentId}</td>
                      <td>{p.studentName}</td>
                      <td>{p.courseTitle}</td>
                      <td>{p.paymentMethod}</td>
                      <td><strong>৳{Number(p.amount || 0).toFixed(2)}</strong></td>
                      <td>
                        <span className={`admin-pill ${statusPillClass(p.paymentStatus)}`}>
                          {p.paymentStatus}
                        </span>
                      </td>
                      <td>
                        {p.invoiceId ? (
                          <button
                            type="button"
                            className="admin-btn"
                            onClick={() => handleDownloadInvoice(p.invoiceId, p.invoiceNumber)}
                          >
                            {p.invoiceNumber} PDF
                          </button>
                        ) : (
                          '—'
                        )}
                      </td>
                      <td>{fmtDate(p.transactionDate)}</td>
                      <td>
                        {p.paymentStatus === 'PAID' ? (
                          <button
                            type="button"
                            className="admin-btn admin-btn-danger"
                            onClick={() =>
                              openActionModal(
                                'REFUND_PAYMENT',
                                p,
                                `Refund Payment #${p.paymentId}`,
                                `Refund ৳${Number(p.amount || 0).toFixed(2)} to ${p.studentName}, cancel enrollment, restore redeemed points, and reverse affiliate commissions.`,
                                true
                              )
                            }
                          >
                            Refund
                          </button>
                        ) : (
                          '—'
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* ================= TAB 6: ENROLLMENTS MONITORING ================= */}
      {activeTab === 'enrollments' && (
        <section className="admin-panel">
          <div className="admin-panel-head">
            <h2>Enrollment Monitoring ({enrollments.length})</h2>
            <select className="admin-select" value={enrollmentStatus} onChange={(e) => setEnrollmentStatus(e.target.value)}>
              <option value="ALL">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="COMPLETED">Completed</option>
              <option value="PENDING">Pending</option>
              <option value="CANCELLED">Cancelled</option>
            </select>
          </div>
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>Enrollment ID</th>
                  <th>Student</th>
                  <th>Course</th>
                  <th>Price</th>
                  <th>Status</th>
                  <th>Enrolled Date</th>
                </tr>
              </thead>
              <tbody>
                {enrollments.length === 0 ? (
                  <tr>
                    <td colSpan="6" style={{ color: '#64748b' }}>No enrollments found.</td>
                  </tr>
                ) : (
                  enrollments.map((e) => (
                    <tr key={e.enrollmentId}>
                      <td>#{e.enrollmentId}</td>
                      <td>
                        <div><strong>{e.studentName}</strong></div>
                        <div style={{ fontSize: '11px', color: '#64748b' }}>{e.studentEmail}</div>
                      </td>
                      <td>{e.courseTitle}</td>
                      <td>৳{Number(e.coursePrice || 0).toFixed(2)}</td>
                      <td>
                        <span className={`admin-pill ${statusPillClass(e.status)}`}>
                          {e.status}
                        </span>
                      </td>
                      <td>{e.enrolledDate || '—'}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* ================= TAB 7: AUDIT LOGS ================= */}
      {activeTab === 'audit' && (
        <section className="admin-panel">
          <div className="admin-panel-head">
            <h2>System Activity &amp; Administrative Audit Logs ({auditLogs.length})</h2>
            <select className="admin-select" value={auditTarget} onChange={(e) => setAuditTarget(e.target.value)}>
              <option value="ALL">All Targets</option>
              <option value="USER">Users</option>
              <option value="COURSE">Courses</option>
              <option value="SYSTEM">System</option>
            </select>
          </div>
          <div className="admin-table-wrap">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Timestamp</th>
                  <th>Actor</th>
                  <th>Action</th>
                  <th>Target</th>
                  <th>State Change</th>
                  <th>Reason</th>
                </tr>
              </thead>
              <tbody>
                {auditLogs.length === 0 ? (
                  <tr>
                    <td colSpan="7" style={{ color: '#64748b' }}>No audit log entries recorded yet.</td>
                  </tr>
                ) : (
                  auditLogs.map((log) => (
                    <tr key={log.auditId}>
                      <td>#{log.auditId}</td>
                      <td>{fmtDate(log.createdAt)}</td>
                      <td>
                        <div><strong>{log.adminName}</strong></div>
                        <div style={{ fontSize: '11px', color: '#64748b' }}>{log.adminEmail}</div>
                      </td>
                      <td><strong>{log.action}</strong></td>
                      <td>{log.targetType} #{log.targetId ?? '—'}</td>
                      <td>{log.previousState || '—'} &rarr; {log.newState || '—'}</td>
                      <td>{log.reason || '—'}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {/* ================= USER DETAIL MODAL ================= */}
      {selectedUser && (
        <div className="admin-modal-backdrop" onClick={() => setSelectedUser(null)}>
          <div className="admin-modal" onClick={(e) => e.stopPropagation()}>
            <h3>User Details — #{selectedUser.userId} {selectedUser.name}</h3>
            <p style={{ margin: 0, fontSize: '13px', color: '#64748b' }}>{selectedUser.email}</p>
            <div className="admin-detail-grid">
              <div><strong>Role</strong>{selectedUser.role}</div>
              <div><strong>Phone</strong>{selectedUser.phone || '—'}</div>
              <div><strong>Approval Status</strong>{selectedUser.approvalStatus}</div>
              <div><strong>Account Status</strong>{selectedUser.accountStatus}</div>
              <div><strong>Approved By</strong>{selectedUser.approvedByName || '—'}</div>
              <div><strong>Approved At</strong>{fmtDate(selectedUser.approvedAt)}</div>
              <div><strong>Created At</strong>{fmtDate(selectedUser.createdAt)}</div>
              <div><strong>Soft-Deleted At</strong>{fmtDate(selectedUser.deletedAt)}</div>
              {selectedUser.rejectionReason && (
                <div style={{ gridColumn: '1 / -1' }}>
                  <strong>Rejection Reason</strong>
                  {selectedUser.rejectionReason}
                </div>
              )}
              {selectedUser.statusReason && (
                <div style={{ gridColumn: '1 / -1' }}>
                  <strong>Latest Status Reason</strong>
                  {selectedUser.statusReason}
                </div>
              )}
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
              <button type="button" className="admin-btn admin-btn-primary" onClick={() => setSelectedUser(null)}>
                Close
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ================= CONFIRM ACTION MODAL ================= */}
      {pendingAction && (
        <div className="admin-modal-backdrop" onClick={() => !busy && setPendingAction(null)}>
          <div className="admin-modal" onClick={(e) => e.stopPropagation()}>
            <h3>{pendingAction.title}</h3>
            <p style={{ margin: '0 0 8px', fontSize: '13px', color: '#475569' }}>
              {pendingAction.description}
            </p>
            <form onSubmit={executePendingAction}>
              <label htmlFor="admin-action-reason" style={{ fontSize: '12px', fontWeight: 600 }}>
                Reason / Audit Note {pendingAction.requireReason ? '(required)' : '(optional)'}
              </label>
              <textarea
                id="admin-action-reason"
                value={actionReason}
                onChange={(e) => setActionReason(e.target.value)}
                placeholder="Enter reason for audit log..."
                required={pendingAction.requireReason}
              />
              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '8px' }}>
                <button
                  type="button"
                  className="admin-btn"
                  disabled={busy}
                  onClick={() => setPendingAction(null)}
                >
                  Cancel
                </button>
                <button type="submit" className="admin-btn admin-btn-primary" disabled={busy}>
                  {busy ? 'Applying...' : 'Confirm Action'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
