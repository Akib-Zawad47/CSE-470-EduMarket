import React, { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { request } from '../services/apiClient';
import '../styles/checkout.css';

const API = '/api/v1/notifications';

function httpJson(path, options = {}) {
  return request(path, options);
}

const TYPE_LABELS = {
  NEW_COURSE: 'New course',
  LIVE_SESSION: 'Live session',
  DISCOUNT: 'Discount',
  ANNOUNCEMENT: 'Announcement'
};

const STATUS_STYLE = {
  SCHEDULED: { background: '#fef3c7', color: '#92400e' },
  SENDING: { background: '#fef9c3', color: '#713f12' },
  SENT: { background: '#d1fae5', color: '#065f46' },
  FAILED: { background: '#fee2e2', color: '#991b1b' },
  CANCELLED: { background: '#e5e7eb', color: '#374151' }
};

const card = { background: '#fff', border: '1px solid #e2e8f0', borderRadius: '12px', padding: '20px', marginBottom: '24px', boxShadow: '0 1px 2px rgba(15, 23, 42, 0.04)' };
const input = { padding: '8px 10px', border: '1px solid #cbd5e1', borderRadius: '8px', fontSize: '14px', width: '100%', boxSizing: 'border-box' };
const label = { display: 'block', fontWeight: 600, fontSize: '13px', color: '#334155', marginBottom: '4px' };
const btn = (bg, color = '#fff') => ({ background: bg, color, border: 'none', borderRadius: '8px', padding: '9px 16px', fontWeight: 600, cursor: 'pointer', fontSize: '14px' });
const smallBtn = { background: '#fff', border: '1px solid #cbd5e1', borderRadius: '6px', padding: '4px 10px', cursor: 'pointer', fontSize: '12px', marginRight: '6px' };

// The server sends times without a zone (they are in the server's configured zone). Show them as-is.
const fmt = (s) => (s ? s.replace('T', ' ').slice(0, 16) : '—');
const errMsg = (err) => err?.response?.data?.error || err?.message || 'Something went wrong';

function Chip({ status }) {
  return (
    <span style={{ ...(STATUS_STYLE[status] || STATUS_STYLE.CANCELLED), padding: '3px 10px', borderRadius: '999px', fontWeight: 600, fontSize: '12px' }}>
      {status}
    </span>
  );
}

function Notice({ notice }) {
  if (!notice) return null;
  const ok = notice.kind === 'ok';
  return (
    <div style={{ marginTop: '12px', padding: '10px 12px', borderRadius: '6px', fontSize: '14px',
      background: ok ? '#ecfdf5' : '#fef2f2', color: ok ? '#065f46' : '#991b1b', border: `1px solid ${ok ? '#a7f3d0' : '#fecaca'}` }}>
      {notice.text}
    </div>
  );
}

/* ----------------------------------------------------------------------------------------
 * Admin / marketing side: compose, schedule, preview audience, track delivery
 * ------------------------------------------------------------------------------------- */
function BroadcastManager() {
  const [options, setOptions] = useState({ courses: [], promotions: [], segments: [], emailEnabled: false });
  const [broadcasts, setBroadcasts] = useState([]);
  const [form, setForm] = useState({
    type: 'NEW_COURSE', title: '', message: '', courseId: '', promotionId: '',
    audience: 'ALL', interestField: '', segmentId: '', sessionTime: '',
    when: 'NOW', scheduledAt: '', sendEmail: true
  });
  const [preview, setPreview] = useState(null);
  const [notice, setNotice] = useState(null);
  const [busy, setBusy] = useState(false);
  const [seg, setSeg] = useState({ name: '', interests: '' });
  const [segNotice, setSegNotice] = useState(null);

  const set = (patch) => { setForm((f) => ({ ...f, ...patch })); setPreview(null); };

  const loadOptions = useCallback(async () => {
    try { setOptions(await httpJson(`${API}/options`)); }
    catch (err) { setNotice({ kind: 'err', text: `Could not load options: ${errMsg(err)}` }); }
  }, []);

  const loadBroadcasts = useCallback(async () => {
    try { setBroadcasts(await httpJson(`${API}/broadcasts`)); }
    catch (err) { console.error('Failed to load broadcasts:', err); }
  }, []);

  useEffect(() => {
    loadOptions();
    loadBroadcasts();
    const timer = setInterval(loadBroadcasts, 10000); // keep delivery status fresh
    return () => clearInterval(timer);
  }, [loadOptions, loadBroadcasts]);

  const buildPayload = () => {
    const p = {
      type: form.type,
      title: form.title,
      message: form.message,
      sendEmail: form.sendEmail,
      sendNow: form.when === 'NOW',
      scheduledAt: form.when === 'LATER' && form.scheduledAt ? form.scheduledAt : null
    };
    if (form.courseId) p.courseId = Number(form.courseId);
    if (form.type === 'DISCOUNT' && form.promotionId) p.promotionId = Number(form.promotionId);
    if (form.type === 'LIVE_SESSION') p.sessionTime = form.sessionTime || null;
    if (form.audience === 'INTEREST') p.interestField = form.interestField;
    if (form.audience === 'SEGMENT' && form.segmentId) p.segmentId = Number(form.segmentId);
    return p;
  };

  const audienceProblem = () => {
    if (form.audience === 'INTEREST' && !form.interestField.trim()) return 'Type an interest field, e.g. "Python".';
    if (form.audience === 'SEGMENT' && !form.segmentId) return 'Choose a saved segment.';
    if (form.audience === 'COURSE' && !form.courseId) return 'Choose the related course.';
    if (form.when === 'LATER' && !form.scheduledAt) return 'Pick the date and time to send.';
    return null;
  };

  const previewAudience = async () => {
    const problem = audienceProblem();
    if (problem) return setNotice({ kind: 'err', text: problem });
    setBusy(true); setNotice(null);
    try { setPreview(await httpJson(`${API}/audience-preview`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(buildPayload()) })); }
    catch (err) { setNotice({ kind: 'err', text: errMsg(err) }); }
    finally { setBusy(false); }
  };

  const submit = async (e) => {
    e.preventDefault();
    const problem = audienceProblem();
    if (problem) return setNotice({ kind: 'err', text: problem });
    setBusy(true); setNotice(null);
    try {
      const created = await httpJson(`${API}/broadcasts`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(buildPayload()) });
      setNotice({ kind: 'ok', text: form.when === 'NOW'
        ? `Broadcast #${created.broadcastId} is being delivered. Its status updates below.`
        : `Broadcast #${created.broadcastId} scheduled for ${fmt(created.scheduledAt)}.` });
      setForm((f) => ({ ...f, title: '', message: '' }));
      setPreview(null);
      loadBroadcasts();
    } catch (err) { setNotice({ kind: 'err', text: errMsg(err) }); }
    finally { setBusy(false); }
  };

  const act = async (id, action) => {
    try { await httpJson(`${API}/broadcasts/${id}/${action}`, { method: 'POST' }); loadBroadcasts(); }
    catch (err) { setNotice({ kind: 'err', text: errMsg(err) }); loadBroadcasts(); }
  };

  const createSegment = async (e) => {
    e.preventDefault();
    setSegNotice(null);
    try {
      const interests = seg.interests.split(',').map((s) => s.trim()).filter(Boolean);
      const createdSeg = await httpJson(`${API}/segments`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ name: seg.name, interests }) });
      setSegNotice({ kind: 'ok', text: `Segment "${createdSeg.name}" created with ${createdSeg.memberCount} student(s).` });
      setSeg({ name: '', interests: '' });
      loadOptions();
    } catch (err) { setSegNotice({ kind: 'err', text: errMsg(err) }); }
  };

  const promotionsForCourse = options.promotions.filter((p) => !form.courseId || String(p.courseId) === String(form.courseId));

  return (
    <>
      <section style={card}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}>
          <h2 style={{ margin: 0 }}>New Broadcast</h2>
          <span style={{ fontSize: '13px', fontWeight: 600, padding: '4px 10px', borderRadius: '999px',
            background: options.emailEnabled ? '#d1fae5' : '#fef3c7', color: options.emailEnabled ? '#065f46' : '#92400e' }}>
            Email delivery: {options.emailEnabled ? 'ON' : 'OFF (in-app only)'}
          </span>
        </div>
        <p style={{ color: '#6b7280', marginTop: '6px' }}>
          Alert students about new courses, live sessions and discounts. New courses and promotions are also announced automatically by a background job.
        </p>

        <form onSubmit={submit}>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '14px' }}>
            <div>
              <label style={label}>Type</label>
              <select style={input} value={form.type} onChange={(e) => set({ type: e.target.value })}>
                {Object.entries(TYPE_LABELS).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </select>
            </div>
            <div>
              <label style={label}>Related course (optional)</label>
              <select style={input} value={form.courseId} onChange={(e) => set({ courseId: e.target.value, promotionId: '' })}>
                <option value="">— none —</option>
                {options.courses.map((c) => <option key={c.courseId} value={c.courseId}>{c.title}</option>)}
              </select>
            </div>
            {form.type === 'DISCOUNT' && (
              <div>
                <label style={label}>Promotion (optional)</label>
                <select style={input} value={form.promotionId}
                  onChange={(e) => {
                    const p = options.promotions.find((x) => String(x.promotionId) === e.target.value);
                    set({ promotionId: e.target.value, courseId: p ? String(p.courseId) : form.courseId });
                  }}>
                  <option value="">— none —</option>
                  {promotionsForCourse.map((p) => <option key={p.promotionId} value={p.promotionId}>{p.couponCode} ({p.status})</option>)}
                </select>
              </div>
            )}
            {form.type === 'LIVE_SESSION' && (
              <div>
                <label style={label}>Session date &amp; time</label>
                <input style={input} type="datetime-local" value={form.sessionTime} onChange={(e) => set({ sessionTime: e.target.value })} required />
              </div>
            )}
          </div>

          <div style={{ marginTop: '14px' }}>
            <label style={label}>Title</label>
            <input style={input} maxLength={200} value={form.title} onChange={(e) => set({ title: e.target.value })} required placeholder="e.g. Python Bootcamp starts Saturday" />
          </div>
          <div style={{ marginTop: '14px' }}>
            <label style={label}>Message</label>
            <textarea style={{ ...input, minHeight: '90px', fontFamily: 'inherit' }} value={form.message} onChange={(e) => set({ message: e.target.value })} required />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: '14px', marginTop: '14px' }}>
            <div>
              <label style={label}>Who receives it?</label>
              <select style={input} value={form.audience} onChange={(e) => set({ audience: e.target.value })}>
                <option value="ALL">All students</option>
                <option value="INTEREST">Students interested in a field…</option>
                <option value="SEGMENT">A saved segment…</option>
                <option value="COURSE">Students related to the chosen course</option>
              </select>
            </div>
            {form.audience === 'INTEREST' && (
              <div>
                <label style={label}>Interest field</label>
                <input style={input} value={form.interestField} maxLength={100} onChange={(e) => set({ interestField: e.target.value })} placeholder="e.g. Python, Design, Marketing" />
              </div>
            )}
            {form.audience === 'SEGMENT' && (
              <div>
                <label style={label}>Segment</label>
                <select style={input} value={form.segmentId} onChange={(e) => set({ segmentId: e.target.value })}>
                  <option value="">— choose —</option>
                  {options.segments.map((s) => <option key={s.segmentId} value={s.segmentId}>{s.name} ({s.memberCount})</option>)}
                </select>
              </div>
            )}
            <div>
              <label style={label}>When?</label>
              <select style={input} value={form.when} onChange={(e) => set({ when: e.target.value })}>
                <option value="NOW">Send now</option>
                <option value="LATER">Schedule for later</option>
              </select>
            </div>
            {form.when === 'LATER' && (
              <div>
                <label style={label}>Send at</label>
                <input style={input} type="datetime-local" value={form.scheduledAt} onChange={(e) => set({ scheduledAt: e.target.value })} />
              </div>
            )}
          </div>

          <label style={{ display: 'flex', alignItems: 'center', gap: '8px', marginTop: '14px', fontSize: '14px' }}>
            <input type="checkbox" checked={form.sendEmail} onChange={(e) => set({ sendEmail: e.target.checked })} />
            Also send an e-mail {!options.emailEnabled && <span style={{ color: '#92400e' }}>(e-mail is OFF on the server, so only in-app notifications will be created)</span>}
          </label>

          <div style={{ display: 'flex', gap: '10px', marginTop: '16px', flexWrap: 'wrap' }}>
            <button type="button" style={btn('#e5e7eb', '#111827')} disabled={busy} onClick={previewAudience}>Preview audience</button>
            <button type="submit" style={btn('#15803d')} disabled={busy}>{form.when === 'NOW' ? 'Send broadcast' : 'Schedule broadcast'}</button>
          </div>

          {preview && (
            <div style={{ marginTop: '12px', padding: '10px 12px', background: '#ecfdf3', border: '1px solid #bbf7d0', borderRadius: '6px', fontSize: '14px' }}>
              <strong>{preview.count}</strong> student(s) would receive this.
              {preview.sample.length > 0 && (
                <div style={{ color: '#4b5563', marginTop: '4px' }}>
                  e.g. {preview.sample.map((s) => s.name).join(', ')}{preview.count > preview.sample.length ? ', …' : ''}
                </div>
              )}
            </div>
          )}
          <Notice notice={notice} />
        </form>
      </section>

      <section style={card}>
        <h2 style={{ marginTop: 0 }}>Student Segments</h2>
        <p style={{ color: '#6b7280', marginTop: 0 }}>
          A segment is a saved group of students interested in one or more fields. Students are matched by their major and the courses they enrolled in or viewed.
        </p>
        <form onSubmit={createSegment} style={{ display: 'flex', gap: '10px', flexWrap: 'wrap', alignItems: 'flex-end' }}>
          <div style={{ flex: '1 1 200px' }}>
            <label style={label}>Segment name</label>
            <input style={input} value={seg.name} onChange={(e) => setSeg({ ...seg, name: e.target.value })} required maxLength={120} />
          </div>
          <div style={{ flex: '2 1 280px' }}>
            <label style={label}>Interests (comma separated)</label>
            <input style={input} value={seg.interests} onChange={(e) => setSeg({ ...seg, interests: e.target.value })} placeholder="python, data science" required />
          </div>
          <button type="submit" style={btn('#059669')}>Create segment</button>
        </form>
        <Notice notice={segNotice} />
        {options.segments.length > 0 && (
          <p style={{ fontSize: '14px', marginBottom: 0 }}>
            Existing: {options.segments.map((s) => `${s.name} (${s.memberCount})`).join(' · ')}
          </p>
        )}
      </section>

      <section style={card}>
        <h2 style={{ marginTop: 0 }}>Broadcast History</h2>
        {broadcasts.length === 0 ? (
          <p style={{ color: '#6b7280' }}>No broadcasts yet.</p>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '14px' }}>
              <thead>
                <tr style={{ borderBottom: '2px solid #e5e7eb', color: '#374151' }}>
                  {['#', 'Type', 'Title', 'Status', 'Students', 'E-mails', 'When', ''].map((h) => <th key={h} style={{ padding: '8px' }}>{h}</th>)}
                </tr>
              </thead>
              <tbody>
                {broadcasts.map((b) => (
                  <tr key={b.broadcastId} style={{ borderBottom: '1px solid #f3f4f6' }}>
                    <td style={{ padding: '8px' }}>{b.broadcastId}</td>
                    <td style={{ padding: '8px' }}>{TYPE_LABELS[b.type] || b.type}</td>
                    <td style={{ padding: '8px', maxWidth: '260px' }}>
                      {b.title}
                      {b.sourceType && <span style={{ marginLeft: '6px', background: '#ede9fe', color: '#5b21b6', borderRadius: '4px', padding: '1px 6px', fontSize: '11px', fontWeight: 600 }}>AUTO</span>}
                    </td>
                    <td style={{ padding: '8px' }}><Chip status={b.status} /></td>
                    <td style={{ padding: '8px' }}>{b.status === 'SENT' ? b.recipientsCount : '—'}</td>
                    <td style={{ padding: '8px' }}>
                      {b.status !== 'SENT' ? '—' : b.emailsSent + b.emailsFailed === 0 ? 'none' : `${b.emailsSent} sent${b.emailsFailed ? `, ${b.emailsFailed} failed` : ''}`}
                    </td>
                    <td style={{ padding: '8px', whiteSpace: 'nowrap' }}>{fmt(b.sentAt || b.scheduledAt)}</td>
                    <td style={{ padding: '8px', whiteSpace: 'nowrap' }}>
                      {b.status === 'SCHEDULED' && (
                        <>
                          <button style={smallBtn} onClick={() => act(b.broadcastId, 'send-now')}>Send now</button>
                          <button style={{ ...smallBtn, color: '#b91c1c' }} onClick={() => act(b.broadcastId, 'cancel')}>Cancel</button>
                        </>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  );
}

/* ----------------------------------------------------------------------------------------
 * Student side: in-app inbox
 * ------------------------------------------------------------------------------------- */
function StudentInbox() {
  const [students, setStudents] = useState([]);
  const [userId, setUserId] = useState('');
  const [items, setItems] = useState([]);
  const [error, setError] = useState(null);

  const loadStudents = useCallback(async () => {
    try {
      const data = await httpJson(`${API}/students`);
      setStudents(data);
      setUserId((cur) => cur || (data.length ? String(data[0].userId) : ''));
    } catch (err) { setError(errMsg(err)); }
  }, []);

  const loadInbox = useCallback(async () => {
    if (!userId) return;
    try { setItems(await httpJson(`${API}/inbox/${userId}`)); setError(null); }
    catch (err) { setError(errMsg(err)); }
  }, [userId]);

  useEffect(() => { loadStudents(); }, [loadStudents]);
  useEffect(() => {
    loadInbox();
    const timer = setInterval(() => { loadInbox(); loadStudents(); }, 15000);
    return () => clearInterval(timer);
  }, [loadInbox, loadStudents]);

  const markRead = async (n) => {
    if (n.read) return;
    try { await httpJson(`${API}/inbox/${userId}/${n.notificationId}/read`, { method: 'PUT' }); loadInbox(); loadStudents(); }
    catch (err) { setError(errMsg(err)); }
  };
  const markAll = async () => {
    try { await httpJson(`${API}/inbox/${userId}/read-all`, { method: 'PUT' }); loadInbox(); loadStudents(); }
    catch (err) { setError(errMsg(err)); }
  };

  const unread = items.filter((n) => !n.read).length;

  return (
    <section style={card}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', marginBottom: '14px' }}>
        <h2 style={{ margin: 0 }}>Student Inbox {unread > 0 && <span style={{ background: '#ef4444', color: '#fff', borderRadius: '999px', padding: '2px 9px', fontSize: '13px', marginLeft: '6px' }}>{unread}</span>}</h2>
        <div>
          <label htmlFor="inbox-student" style={{ marginRight: '8px', fontWeight: 500 }}>Viewing as:</label>
          <select id="inbox-student" value={userId} onChange={(e) => setUserId(e.target.value)} style={{ padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: '6px' }}>
            {students.map((s) => (
              <option key={s.userId} value={s.userId}>{s.name}{Number(s.unreadCount) > 0 ? ` (${s.unreadCount} unread)` : ''}</option>
            ))}
          </select>
          <button style={{ ...smallBtn, marginLeft: '10px', padding: '8px 12px' }} onClick={markAll} disabled={unread === 0}>Mark all read</button>
        </div>
      </div>
      {error && <Notice notice={{ kind: 'err', text: error }} />}
      {students.length === 0 ? (
        <p style={{ color: '#6b7280' }}>No students found in the database yet.</p>
      ) : items.length === 0 ? (
        <p style={{ color: '#6b7280' }}>No notifications yet.</p>
      ) : (
        <ul style={{ listStyle: 'none', margin: 0, padding: 0 }}>
          {items.map((n) => (
            <li key={n.notificationId} onClick={() => markRead(n)}
              style={{ padding: '12px 14px', borderRadius: '8px', marginBottom: '8px', cursor: n.read ? 'default' : 'pointer',
                background: n.read ? '#f9fafb' : '#ecfdf3', border: `1px solid ${n.read ? '#e5e7eb' : '#bbf7d0'}` }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '8px' }}>
                <strong style={{ fontWeight: n.read ? 500 : 700 }}>{!n.read && '● '}{n.title}</strong>
                <span style={{ color: '#6b7280', fontSize: '12px', whiteSpace: 'nowrap' }}>{fmt(n.createdAt)}</span>
              </div>
              <div style={{ color: '#4b5563', marginTop: '4px', fontSize: '14px', whiteSpace: 'pre-wrap' }}>{n.message}</div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

/* ----------------------------------------------------------------------------------------
 * Student / Personal In-App Inbox (scoped strictly to the signed-in user)
 * ------------------------------------------------------------------------------------- */
function PersonalInbox({ user }) {
  const userId = user?.userId;
  const [items, setItems] = useState([]);
  const [error, setError] = useState(null);

  const loadInbox = useCallback(async () => {
    if (!userId) return;
    try {
      setItems(await httpJson(`${API}/inbox/${encodeURIComponent(userId)}`));
      setError(null);
    } catch (err) {
      setError(errMsg(err));
    }
  }, [userId]);

  useEffect(() => {
    loadInbox();
    const timer = setInterval(loadInbox, 15000);
    return () => clearInterval(timer);
  }, [loadInbox]);

  const markRead = async (n) => {
    if (n.read || !userId) return;
    try {
      await httpJson(`${API}/inbox/${encodeURIComponent(userId)}/${encodeURIComponent(n.notificationId)}/read`, { method: 'PUT' });
      loadInbox();
    } catch (err) {
      setError(errMsg(err));
    }
  };

  const markAll = async () => {
    if (!userId) return;
    try {
      await httpJson(`${API}/inbox/${encodeURIComponent(userId)}/read-all`, { method: 'PUT' });
      loadInbox();
    } catch (err) {
      setError(errMsg(err));
    }
  };

  const unread = items.filter((n) => !n.read).length;

  return (
    <section style={card}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px', marginBottom: '14px' }}>
        <h2 style={{ margin: 0 }}>
          My Notifications{' '}
          {unread > 0 && (
            <span style={{ background: '#ef4444', color: '#fff', borderRadius: '999px', padding: '2px 9px', fontSize: '13px', marginLeft: '6px' }}>
              {unread}
            </span>
          )}
        </h2>
        <button style={{ ...smallBtn, padding: '8px 12px' }} onClick={markAll} disabled={unread === 0}>
          Mark all read
        </button>
      </div>
      {error && <Notice notice={{ kind: 'err', text: error }} />}
      {items.length === 0 ? (
        <p style={{ color: '#6b7280' }}>No notifications yet. New course launches, discounts, and announcements will appear here.</p>
      ) : (
        <ul style={{ listStyle: 'none', margin: 0, padding: 0 }}>
          {items.map((n) => (
            <li
              key={n.notificationId}
              onClick={() => markRead(n)}
              style={{
                padding: '12px 14px',
                borderRadius: '8px',
                marginBottom: '8px',
                cursor: n.read ? 'default' : 'pointer',
                background: n.read ? '#f9fafb' : '#ecfdf3',
                border: `1px solid ${n.read ? '#e5e7eb' : '#bbf7d0'}`,
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: '8px' }}>
                <strong style={{ fontWeight: n.read ? 500 : 700 }}>{!n.read && '● '}{n.title}</strong>
                <span style={{ color: '#6b7280', fontSize: '12px', whiteSpace: 'nowrap' }}>{fmt(n.createdAt)}</span>
              </div>
              <div style={{ color: '#4b5563', marginTop: '4px', fontSize: '14px', whiteSpace: 'pre-wrap' }}>{n.message}</div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

export default function NotificationCenter() {
  const { user } = useAuth();
  const isAdmin = String(user?.role || '').toUpperCase() === 'ADMIN';
  const [tab, setTab] = useState('admin');
  const tabStyle = (active) => ({
    padding: '8px 16px', border: 'none', borderRadius: '6px', fontWeight: 600, cursor: 'pointer',
    background: active ? '#15803d' : '#e5e7eb', color: active ? '#fff' : '#374151'
  });

  if (!isAdmin) {
    return (
      <div style={{ maxWidth: '1000px', margin: '0 auto', padding: '28px 24px 48px', fontFamily: 'var(--em-font)' }}>
        <h1 style={{ margin: '0 0 6px', fontSize: '26px', fontWeight: 700, color: '#0f172a', letterSpacing: '-0.02em' }}>
          Notifications Inbox
        </h1>
        <p style={{ color: '#64748b', marginTop: 0, marginBottom: '20px', fontSize: '14px' }}>
          Updates about new approved courses, discounts, and live sessions tailored to your interests.
        </p>
        <PersonalInbox user={user} />
      </div>
    );
  }

  return (
    <div style={{ maxWidth: '1200px', margin: '0 auto', padding: '28px 24px 48px', fontFamily: 'var(--em-font)' }}>
      <h1 style={{ margin: '0 0 6px', fontSize: '26px', fontWeight: 700, color: '#0f172a', letterSpacing: '-0.02em' }}>Notifications &amp; Updates</h1>
      <p style={{ color: '#64748b', marginTop: 0, marginBottom: '20px', fontSize: '14px' }}>
        Automated alerts about new courses, live sessions and discounts, sent to the students who care about them.
      </p>
      <div style={{ display: 'flex', gap: '8px', marginBottom: '20px' }}>
        <button style={tabStyle(tab === 'admin')} onClick={() => setTab('admin')}>Broadcast Manager</button>
        <button style={tabStyle(tab === 'student')} onClick={() => setTab('student')}>Student Inbox</button>
      </div>
      {tab === 'admin' ? <BroadcastManager /> : <StudentInbox />}
    </div>
  );
}
