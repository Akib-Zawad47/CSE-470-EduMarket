import React, { useState, useEffect, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import { request } from "../services/apiClient";
import {
  fetchAllCourses,
  fetchStudentEnrollments,
  fetchWishlist,
  addCourseToWishlist,
  removeCourseFromWishlist,
  isBuilderAllowedRole,
} from "../services/wishlistService";
import "../styles/studentDashboard.css";

export default function StudentPortalPage() {
  const navigate = useNavigate();
  const { user, logout } = useAuth();
  const [studentProfile, setStudentProfile] = useState(null);

  // Dashboard states
  const [activeNav, setActiveNav] = useState("dashboard");
  const [allCourses, setAllCourses] = useState([]);
  const [enrolledCourses, setEnrolledCourses] = useState([]);
  const [wishlist, setWishlist] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [wishlistLoading, setWishlistLoading] = useState(false);

  // Live EduBot AI Chatbot popup states (backed by POST /api/chatbot/ask)
  const [chatOpen, setChatOpen] = useState(false);
  const [chatInput, setChatInput] = useState("");
  const [chatSending, setChatSending] = useState(false);
  const [chatSessionId, setChatSessionId] = useState(null);
  const [chatMessages, setChatMessages] = useState([
    {
      sender: "bot",
      text: "Hi! I'm EduBot, your EduMarket AI Course Advisor. Ask me about approved courses, pricing, or enrollments!",
    },
  ]);

  const student = user
    ? {
        studentId: user.userId,
        name: studentProfile?.name || user.name,
        email: studentProfile?.email || user.email,
        major: studentProfile?.major || "General Studies",
        level: studentProfile?.level || "Student",
        rewardPoints: studentProfile?.rewardPoints ?? 0,
        role: user.role,
      }
    : null;

  const unreadNotificationsCount = notifications.filter((n) => !n.read).length;

  const loadCoursesAndWishlist = useCallback(async (studentId) => {
    setWishlistLoading(true);
    try {
      const [coursesData, wishlistData, inboxData] = await Promise.all([
        fetchAllCourses(),
        fetchWishlist(studentId),
        request(`/api/v1/notifications/inbox/${encodeURIComponent(studentId)}`).catch(() => []),
      ]);
      setAllCourses(coursesData || []);
      setWishlist(wishlistData || []);
      setNotifications(Array.isArray(inboxData) ? inboxData : []);
      const { profile, enrolled } = await fetchStudentEnrollments(coursesData || []);
      if (profile) setStudentProfile(profile);
      setEnrolledCourses(enrolled || []);
    } finally {
      setWishlistLoading(false);
    }
  }, []);

  useEffect(() => {
    if (user?.userId) {
      loadCoursesAndWishlist(user.userId);
    }
  }, [user?.userId, loadCoursesAndWishlist]);

  function handleLogout() {
    logout();
    navigate("/login");
  }

  function isWishlisted(courseId) {
    return wishlist.some((c) => Number(c.courseId) === Number(courseId));
  }

  async function toggleWishlist(course) {
    if (!student) return;
    const exists = isWishlisted(course.courseId);
    if (exists) {
      setWishlist((prev) => prev.filter((c) => Number(c.courseId) !== Number(course.courseId)));
      await removeCourseFromWishlist(student.studentId, course.courseId);
    } else {
      setWishlist((prev) => [course, ...prev]);
      await addCourseToWishlist(student.studentId, course);
    }
  }

  async function handleMarkNotificationRead(notification) {
    if (!student || notification.read) return;
    try {
      await request(
        `/api/v1/notifications/inbox/${encodeURIComponent(student.studentId)}/${encodeURIComponent(notification.notificationId)}/read`,
        { method: "PUT" }
      );
      setNotifications((prev) =>
        prev.map((n) =>
          n.notificationId === notification.notificationId ? { ...n, read: true } : n
        )
      );
    } catch (err) {
      console.error("Failed to mark notification read:", err);
    }
  }

  async function handleMarkAllRead() {
    if (!student || unreadNotificationsCount === 0) return;
    try {
      await request(
        `/api/v1/notifications/inbox/${encodeURIComponent(student.studentId)}/read-all`,
        { method: "PUT" }
      );
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })));
    } catch (err) {
      console.error("Failed to mark all notifications read:", err);
    }
  }

  async function handleSendChat(e) {
    e.preventDefault();
    const trimmed = chatInput.trim();
    if (!trimmed || chatSending) return;

    setChatMessages((prev) => [...prev, { sender: "user", text: trimmed }]);
    setChatInput("");
    setChatSending(true);

    try {
      const data = await request("/api/chatbot/ask", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          userId: student?.studentId,
          sessionId: chatSessionId,
          message: trimmed,
        }),
      });
      if (data?.sessionId) {
        setChatSessionId(data.sessionId);
      }
      setChatMessages((prev) => [
        ...prev,
        { sender: "bot", text: data?.response || "No response received." },
      ]);
    } catch {
      setChatMessages((prev) => [
        ...prev,
        {
          sender: "bot",
          text: "Unable to reach EduBot right now. Please try again shortly.",
        },
      ]);
    } finally {
      setChatSending(false);
    }
  }

  if (!student) {
    return (
      <div className="auth-page">
        <div className="auth-card">
          <div className="auth-brand">
            <span className="auth-brand-icon">🎓</span>
            <span className="auth-brand-title">EduMarket</span>
          </div>
          <p className="auth-subtitle">
            Sign in with your EduMarket Student account to access your dashboard and wishlist.
          </p>
          <button
            type="button"
            className="auth-submit-btn"
            onClick={() => navigate("/login")}
          >
            Go to Sign In
          </button>
        </div>
      </div>
    );
  }

  const currentEnrolledCourses = enrolledCourses;

  return (
    <div className="student-layout">
      <aside className="edumarket-sidebar">
        <div className="sidebar-logo">
          <div className="sidebar-logo-icon">🎓</div>
          <span className="sidebar-logo-text">EduMarket</span>
        </div>

        <nav className="sidebar-nav">
          <button
            type="button"
            className={`sidebar-item ${activeNav === "dashboard" ? "active" : ""}`}
            onClick={() => setActiveNav("dashboard")}
          >
            <span className="sidebar-icon">🏠</span>
            <span>Dashboard</span>
          </button>

          <button
            type="button"
            className={`sidebar-item ${activeNav === "explore" ? "active" : ""}`}
            onClick={() => setActiveNav("explore")}
          >
            <span className="sidebar-icon">🎓</span>
            <span>Explore Courses</span>
          </button>

          <button
            type="button"
            className={`sidebar-item ${activeNav === "my-courses" ? "active" : ""}`}
            onClick={() => setActiveNav("my-courses")}
          >
            <span className="sidebar-icon">💼</span>
            <span>My Courses</span>
          </button>

          <button
            type="button"
            className={`sidebar-item ${activeNav === "wishlist" ? "active" : ""}`}
            onClick={() => setActiveNav("wishlist")}
          >
            <span className="sidebar-icon">🤍</span>
            <span>Wishlist</span>
            {wishlist.length > 0 && (
              <span className="sidebar-wishlist-count">{wishlist.length}</span>
            )}
          </button>

          <button
            type="button"
            className={`sidebar-item ${activeNav === "notifications" ? "active" : ""}`}
            onClick={() => setActiveNav("notifications")}
          >
            <span className="sidebar-icon">🔔</span>
            <span>Notifications</span>
            {unreadNotificationsCount > 0 && (
              <span className="sidebar-badge">{unreadNotificationsCount}</span>
            )}
          </button>

          <button
            type="button"
            className="sidebar-item"
            onClick={() => navigate("/messages")}
          >
            <span className="sidebar-icon">💬</span>
            <span>Messages</span>
          </button>

          <button
            type="button"
            className="sidebar-item"
            onClick={() => navigate("/checkout")}
          >
            <span className="sidebar-icon">💳</span>
            <span>Checkout</span>
          </button>

          <button
            type="button"
            className="sidebar-item"
            onClick={() => navigate("/invoices")}
          >
            <span className="sidebar-icon">📄</span>
            <span>Invoices &amp; Payments</span>
          </button>

          <button
            type="button"
            className="sidebar-item"
            onClick={() => navigate("/referrals")}
          >
            <span className="sidebar-icon">🎁</span>
            <span>Referral &amp; Rewards</span>
          </button>

          <button
            type="button"
            className={`sidebar-item ${activeNav === "profile" ? "active" : ""}`}
            onClick={() => setActiveNav("profile")}
          >
            <span className="sidebar-icon">👤</span>
            <span>Profile</span>
          </button>
        </nav>

        <div className="sidebar-refer-card">
          <div className="refer-crown">👑</div>
          <p className="refer-title">Refer a Friend</p>
          <p className="refer-subtitle">Earn 50 Reward Points!</p>
          <button
            type="button"
            className="refer-btn"
            onClick={() => navigate("/referrals")}
          >
            Invite Now
          </button>
        </div>

        <button type="button" className="sidebar-logout" onClick={handleLogout}>
          <span className="sidebar-icon">↪️</span>
          <span>Logout</span>
        </button>
      </aside>

      <div className="student-main">
        <header className="student-topbar">
          <div className="topbar-welcome">
            <h1>Welcome back, {student.name}!</h1>
            <p>
              Email ID: <strong>{student.email}</strong> • {student.major} ({student.level})
            </p>
          </div>
          <div className="topbar-user">
            {isBuilderAllowedRole(student.role) && (
              <button
                type="button"
                onClick={() => navigate("/builder")}
                style={{
                  padding: "7px 13px",
                  borderRadius: "8px",
                  border: "1px solid #cbd5e1",
                  background: "#fff",
                  cursor: "pointer",
                  fontSize: "13px",
                  fontWeight: 600,
                }}
              >
                Landing Page Builder
              </button>
            )}
            <span className="topbar-points">⭐ {student.rewardPoints} pts</span>
            <div className="topbar-avatar">
              {(student.name || "S").charAt(0).toUpperCase()}
            </div>
          </div>
        </header>

        <main className="student-content">
          {activeNav === "dashboard" && (
            <>
              <div className="stats-row">
                <div className="stat-box">
                  <div className="stat-box-label">Current Enrolled Courses</div>
                  <div className="stat-box-value">{currentEnrolledCourses.length}</div>
                </div>
                <div className="stat-box">
                  <div className="stat-box-label">Wishlist Courses</div>
                  <div className="stat-box-value">{wishlist.length}</div>
                </div>
                <div className="stat-box">
                  <div className="stat-box-label">Unread Notifications</div>
                  <div className="stat-box-value">{unreadNotificationsCount}</div>
                </div>
                <div className="stat-box">
                  <div className="stat-box-label">Reward Points</div>
                  <div className="stat-box-value">{student.rewardPoints}</div>
                </div>
              </div>

              <div className="section-heading">
                <h2>📚 Current Courses You Are Taking</h2>
              </div>
              {currentEnrolledCourses.length === 0 ? (
                <div className="stat-box" style={{ marginBottom: "36px", padding: "24px", textAlign: "center" }}>
                  <p style={{ margin: 0, color: "#64748b" }}>
                    You are not enrolled in any courses yet. Browse available courses below or complete checkout to enroll!
                  </p>
                </div>
              ) : (
                <div className="courses-grid" style={{ marginBottom: "36px" }}>
                  {currentEnrolledCourses.map((course) => (
                    <div key={course.courseId} className="student-course-card">
                      <div>
                        <div className="course-tag-row">
                          <span className="course-level-badge">{course.level || "All Levels"}</span>
                          <span className="course-level-badge" style={{ background: "#dcfce7", color: "#166534" }}>
                            ACTIVE
                          </span>
                        </div>
                        <h3 className="student-course-title">{course.title}</h3>
                        <p className="student-course-desc">{course.description}</p>
                        <div className="student-course-meta">
                          <span>👨‍🏫 {course.instructorName}</span>
                          <span>৳{Number(course.price || 0).toFixed(2)}</span>
                        </div>
                      </div>
                      <div className="course-card-footer">
                        <button
                          type="button"
                          className="wishlist-action-btn"
                          onClick={() => navigate("/invoices")}
                        >
                          View Invoice &amp; Receipt
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}

              <div className="section-heading">
                <h2>✨ Available Courses</h2>
              </div>
              <div className="courses-grid">
                {allCourses.map((course) => {
                  const saved = isWishlisted(course.courseId);
                  return (
                    <div key={course.courseId} className="student-course-card">
                      <div>
                        <div className="course-tag-row">
                          <span className="course-level-badge">{course.level || "All Levels"}</span>
                          <button
                            type="button"
                            className={`wishlist-heart-btn ${saved ? "saved" : ""}`}
                            onClick={() => toggleWishlist(course)}
                          >
                            {saved ? "❤️" : "🤍"}
                          </button>
                        </div>
                        <h3 className="student-course-title">{course.title}</h3>
                        <p className="student-course-desc">{course.description}</p>
                        <div className="student-course-meta">
                          <span>👨‍🏫 {course.instructorName}</span>
                          <span>
                            ⭐ {Number(course.avgRating || 0) > 0 ? Number(course.avgRating).toFixed(1) : "New"}
                          </span>
                        </div>
                      </div>
                      <div className="course-card-footer">
                        <span className="course-price-text">৳{Number(course.price || 0).toFixed(2)}</span>
                        <div style={{ display: "flex", gap: "6px" }}>
                          <button
                            type="button"
                            className="wishlist-action-btn"
                            onClick={() => navigate(`/checkout?courseId=${course.courseId}`)}
                          >
                            Enroll
                          </button>
                          <button
                            type="button"
                            className={`wishlist-action-btn ${saved ? "remove" : ""}`}
                            onClick={() => toggleWishlist(course)}
                          >
                            {saved ? "Saved" : "+ Wishlist"}
                          </button>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </>
          )}

          {activeNav === "wishlist" && (
            <>
              <div className="section-heading">
                <h2>❤️ My Wishlist ({wishlist.length})</h2>
                <button
                  type="button"
                  className="wishlist-action-btn"
                  onClick={() => setActiveNav("explore")}
                >
                  + Browse More Courses
                </button>
              </div>
              {wishlistLoading ? (
                <p>Loading your wishlist from database...</p>
              ) : wishlist.length === 0 ? (
                <div className="stat-box" style={{ textAlign: "center", padding: "40px" }}>
                  <h3>Your wishlist is empty</h3>
                  <p style={{ color: "#64748b" }}>
                    Explore courses and click the heart icon to save courses you like!
                  </p>
                  <button
                    type="button"
                    className="wishlist-action-btn"
                    onClick={() => setActiveNav("explore")}
                  >
                    Explore Courses
                  </button>
                </div>
              ) : (
                <div className="courses-grid">
                  {wishlist.map((course) => (
                    <div key={course.courseId} className="student-course-card">
                      <div>
                        <div className="course-tag-row">
                          <span className="course-level-badge">{course.level || "All Levels"}</span>
                          <button
                            type="button"
                            className="wishlist-heart-btn saved"
                            onClick={() => toggleWishlist(course)}
                          >
                            ❤️
                          </button>
                        </div>
                        <h3 className="student-course-title">{course.title}</h3>
                        <p className="student-course-desc">{course.description}</p>
                        <div className="student-course-meta">
                          <span>👨‍🏫 {course.instructorName}</span>
                          <span>
                            ⭐ {Number(course.avgRating || 0) > 0 ? Number(course.avgRating).toFixed(1) : "New"}
                          </span>
                        </div>
                      </div>
                      <div className="course-card-footer">
                        <span className="course-price-text">৳{Number(course.price || 0).toFixed(2)}</span>
                        <div style={{ display: "flex", gap: "6px" }}>
                          <button
                            type="button"
                            className="wishlist-action-btn"
                            onClick={() => navigate(`/checkout?courseId=${course.courseId}`)}
                          >
                            Checkout
                          </button>
                          <button
                            type="button"
                            className="wishlist-action-btn remove"
                            onClick={() => toggleWishlist(course)}
                          >
                            Remove
                          </button>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </>
          )}

          {activeNav === "explore" && (
            <>
              <div className="section-heading">
                <h2>🎓 Explore All Approved Courses</h2>
              </div>
              <div className="courses-grid">
                {allCourses.map((course) => {
                  const saved = isWishlisted(course.courseId);
                  return (
                    <div key={course.courseId} className="student-course-card">
                      <div>
                        <div className="course-tag-row">
                          <span className="course-level-badge">{course.level || "All Levels"}</span>
                          <button
                            type="button"
                            className={`wishlist-heart-btn ${saved ? "saved" : ""}`}
                            onClick={() => toggleWishlist(course)}
                          >
                            {saved ? "❤️" : "🤍"}
                          </button>
                        </div>
                        <h3 className="student-course-title">{course.title}</h3>
                        <p className="student-course-desc">{course.description}</p>
                        <div className="student-course-meta">
                          <span>👨‍🏫 {course.instructorName}</span>
                          <span>
                            ⭐ {Number(course.avgRating || 0) > 0 ? Number(course.avgRating).toFixed(1) : "New"}
                          </span>
                        </div>
                      </div>
                      <div className="course-card-footer">
                        <span className="course-price-text">৳{Number(course.price || 0).toFixed(2)}</span>
                        <div style={{ display: "flex", gap: "6px" }}>
                          <button
                            type="button"
                            className="wishlist-action-btn"
                            onClick={() => navigate(`/checkout?courseId=${course.courseId}`)}
                          >
                            Enroll
                          </button>
                          <button
                            type="button"
                            className={`wishlist-action-btn ${saved ? "remove" : ""}`}
                            onClick={() => toggleWishlist(course)}
                          >
                            {saved ? "Saved" : "+ Wishlist"}
                          </button>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </>
          )}

          {activeNav === "my-courses" && (
            <>
              <div className="section-heading">
                <h2>💼 My Enrolled Courses ({currentEnrolledCourses.length})</h2>
              </div>
              {currentEnrolledCourses.length === 0 ? (
                <div className="stat-box" style={{ textAlign: "center", padding: "40px" }}>
                  <h3>No enrolled courses yet</h3>
                  <p style={{ color: "#64748b" }}>
                    You have not enrolled in any courses yet. Explore courses to find one you like!
                  </p>
                  <button
                    type="button"
                    className="wishlist-action-btn"
                    onClick={() => setActiveNav("explore")}
                  >
                    Explore Courses
                  </button>
                </div>
              ) : (
                <div className="courses-grid">
                  {currentEnrolledCourses.map((course) => (
                    <div key={course.courseId} className="student-course-card">
                      <div>
                        <div className="course-tag-row">
                          <span className="course-level-badge">{course.level || "All Levels"}</span>
                          <span className="course-level-badge" style={{ background: "#dcfce7", color: "#166534" }}>
                            ENROLLED
                          </span>
                        </div>
                        <h3 className="student-course-title">{course.title}</h3>
                        <p className="student-course-desc">{course.description}</p>
                        <div className="student-course-meta">
                          <span>👨‍🏫 {course.instructorName}</span>
                          <span>৳{Number(course.price || 0).toFixed(2)}</span>
                        </div>
                      </div>
                      <div className="course-card-footer">
                        <button
                          type="button"
                          className="wishlist-action-btn"
                          onClick={() => navigate("/invoices")}
                        >
                          View Invoice
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </>
          )}

          {activeNav === "notifications" && (
            <div className="stat-box" style={{ padding: "24px" }}>
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: "14px", flexWrap: "wrap", gap: "10px" }}>
                <h2 style={{ margin: 0 }}>🔔 My Notifications ({unreadNotificationsCount} unread)</h2>
                <button
                  type="button"
                  className="wishlist-action-btn"
                  disabled={unreadNotificationsCount === 0}
                  onClick={handleMarkAllRead}
                >
                  Mark All Read
                </button>
              </div>
              {notifications.length === 0 ? (
                <p style={{ color: "#64748b", margin: 0 }}>
                  You have no notifications yet. Course launches, discounts, and live-session announcements will appear here.
                </p>
              ) : (
                <ul style={{ listStyle: "none", margin: 0, padding: 0 }}>
                  {notifications.map((n) => (
                    <li
                      key={n.notificationId}
                      onClick={() => handleMarkNotificationRead(n)}
                      style={{
                        padding: "12px 14px",
                        borderRadius: "8px",
                        marginBottom: "8px",
                        cursor: n.read ? "default" : "pointer",
                        background: n.read ? "#f9fafb" : "#ecfdf3",
                        border: `1px solid ${n.read ? "#e5e7eb" : "#bbf7d0"}`,
                      }}
                    >
                      <div style={{ display: "flex", justifyContent: "space-between", gap: "8px" }}>
                        <strong style={{ fontWeight: n.read ? 500 : 700 }}>
                          {!n.read && "● "}
                          {n.title}
                        </strong>
                        <span style={{ color: "#6b7280", fontSize: "12px" }}>
                          {n.createdAt ? String(n.createdAt).replace("T", " ").slice(0, 16) : "—"}
                        </span>
                      </div>
                      <div style={{ color: "#4b5563", marginTop: "4px", fontSize: "14px", whiteSpace: "pre-wrap" }}>
                        {n.message}
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          )}

          {activeNav === "profile" && (
            <div className="stat-box" style={{ padding: "28px" }}>
              <h2 style={{ marginTop: 0 }}>Student Profile</h2>
              <p><strong>Name:</strong> {student.name}</p>
              <p><strong>Email ID:</strong> {student.email}</p>
              <p><strong>Major:</strong> {student.major}</p>
              <p><strong>Level:</strong> {student.level}</p>
              <p><strong>Reward Points:</strong> {student.rewardPoints} pts</p>
            </div>
          )}
        </main>
      </div>

      {/* Live EduBot AI Chatbot Popup */}
      <button
        type="button"
        className="chatbot-fab"
        onClick={() => setChatOpen((prev) => !prev)}
      >
        <span>💬</span>
        <span>AI Chatbot</span>
      </button>

      {chatOpen && (
        <div className="chatbot-popup">
          <div className="chatbot-header">
            <div className="chatbot-header-title">
              <span>🤖</span>
              <span>EduBot AI Advisor</span>
            </div>
            <button
              type="button"
              className="chatbot-close"
              onClick={() => setChatOpen(false)}
            >
              ✕
            </button>
          </div>

          <div className="chatbot-messages">
            {chatMessages.map((msg, idx) => (
              <div key={idx} className={`chat-bubble ${msg.sender}`}>
                {msg.text}
              </div>
            ))}
            {chatSending && (
              <div className="chat-bubble bot" style={{ opacity: 0.7 }}>
                EduBot is thinking...
              </div>
            )}
          </div>

          <form className="chatbot-input-area" onSubmit={handleSendChat}>
            <input
              type="text"
              placeholder="Ask EduBot about courses or discounts..."
              value={chatInput}
              disabled={chatSending}
              onChange={(e) => setChatInput(e.target.value)}
            />
            <button type="submit" disabled={chatSending || !chatInput.trim()}>
              Send
            </button>
          </form>
        </div>
      )}
    </div>
  );
}
