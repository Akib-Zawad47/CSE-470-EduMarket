import React, { useEffect, useState } from 'react';
import {
  fetchCatalog,
  fetchActivePromotions,
  fetchStudents,
  fetchGatewayStatus,
  createPaymentIntent,
  previewCart,
  processCheckout,
  trackFunnelEvent,
  getInvoicePdfUrl,
  getBatchReceiptPdfUrl
} from '../services/checkoutService';
import '../styles/checkout.css';

const PAYMENT_METHODS = ['Card', 'bKash', 'Nagad', 'Rocket'];

export default function CheckoutPage() {
  const [students, setStudents] = useState([]);
  const [catalog, setCatalog] = useState([]);
  const [promotions, setPromotions] = useState([]);
  const [selectedStudentId, setSelectedStudentId] = useState('');
  const [cartCourseIds, setCartCourseIds] = useState([]);
  const [couponInput, setCouponInput] = useState('');
  const [appliedCoupon, setAppliedCoupon] = useState('');
  const [pointsToRedeem, setPointsToRedeem] = useState(0);

  const [preview, setPreview] = useState(null);
  const [loadingInitial, setLoadingInitial] = useState(true);
  const [loadError, setLoadError] = useState('');

  const [paymentMethod, setPaymentMethod] = useState('Card');
  const [cardholderName, setCardholderName] = useState('');
  const [cardNumber, setCardNumber] = useState('4242 4242 4242 4242');
  const [expiry, setExpiry] = useState('12/28');
  const [cvc, setCvc] = useState('123');
  const [walletPhone, setWalletPhone] = useState('01712345678');
  const [walletPin, setWalletPin] = useState('12345');
  const [simulateFailure, setSimulateFailure] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [checkoutStep, setCheckoutStep] = useState('');
  const [checkoutResult, setCheckoutResult] = useState(null);

  const [gatewayStatus, setGatewayStatus] = useState(null);
  const [checkingGateway, setCheckingGateway] = useState(false);
  const [showGatewayConfig, setShowGatewayConfig] = useState(false);
  const [gatewayProvider, setGatewayProvider] = useState('AUTO');
  const [stripeSecretKey, setStripeSecretKey] = useState('');
  const [sslStoreId, setSslStoreId] = useState('');
  const [sslStorePasswd, setSslStorePasswd] = useState('');

  const checkGatewayConnection = async (providerOverride) => {
    setCheckingGateway(true);
    try {
      const status = await fetchGatewayStatus({
        provider: providerOverride || gatewayProvider,
        ...(stripeSecretKey.trim() ? { stripeSecretKey: stripeSecretKey.trim() } : {}),
        ...(sslStoreId.trim() ? { sslStoreId: sslStoreId.trim() } : {})
      });
      setGatewayStatus(status);
    } catch (err) {
      setGatewayStatus({
        connected: false,
        provider: 'Payment Gateway API',
        message: err?.response?.data?.message || 'Unable to reach Payment Gateway API.',
        latencyMs: 0
      });
    } finally {
      setCheckingGateway(false);
    }
  };

  const loadWorkspaceData = async (preserveStudentId) => {
    setLoadingInitial(true);
    setLoadError('');
    try {
      const [catalogRes, studentsRes, promosRes, gwStatus] = await Promise.all([
        fetchCatalog(),
        fetchStudents(),
        fetchActivePromotions(),
        fetchGatewayStatus({ provider: gatewayProvider }).catch(() => null)
      ]);
      setCatalog(catalogRes);
      setStudents(studentsRes);
      setPromotions(promosRes);
      if (gwStatus) {
        setGatewayStatus(gwStatus);
      }

      if (studentsRes.length > 0) {
        const eligible =
          studentsRes.find((s) => (s.enrolledCourseIds?.length || 0) < catalogRes.length) ||
          studentsRes[0];
        const targetId = preserveStudentId || String(eligible.userId);
        setSelectedStudentId(targetId);
        const match = studentsRes.find((s) => String(s.userId) === targetId) || eligible;
        if (!cardholderName || !preserveStudentId) {
          setCardholderName(match.name);
        }
      }
    } catch (err) {
      setLoadError(
        err?.response?.data?.message ||
          'Unable to reach backend API at http://localhost:8080. Start Spring Boot and ensure PostgreSQL is running.'
      );
    } finally {
      setLoadingInitial(false);
    }
  };

  useEffect(() => {
    loadWorkspaceData();
  }, []);

  const activeStudent = students.find((s) => String(s.userId) === String(selectedStudentId)) || null;
  const enrolledSet = new Set(activeStudent?.enrolledCourseIds || []);
  const eligibleStudent =
    students.find((s) => (s.enrolledCourseIds?.length || 0) < catalog.length) || null;
  const allCoursesEnrolledForActive =
    Boolean(activeStudent) && catalog.length > 0 && catalog.every((c) => enrolledSet.has(c.courseId));

  useEffect(() => {
    if (!selectedStudentId) return;
    if (cartCourseIds.length === 0) {
      setPreview(null);
      return;
    }

    let cancelled = false;
    const runPreview = async () => {
      try {
        const res = await previewCart({
          studentId: Number(selectedStudentId),
          courseIds: cartCourseIds,
          couponCode: appliedCoupon,
          pointsToRedeem: Number(pointsToRedeem) || 0
        });
        if (!cancelled) {
          setPreview(res);
        }
      } catch (err) {
        console.error('Cart preview failed:', err);
      }
    };
    runPreview();
    return () => {
      cancelled = true;
    };
  }, [selectedStudentId, cartCourseIds, appliedCoupon, pointsToRedeem]);

  const handleStudentChange = (nextId) => {
    setSelectedStudentId(nextId);
    setCartCourseIds([]);
    setPointsToRedeem(0);
    setCheckoutResult(null);
    const nextStudent = students.find((s) => String(s.userId) === String(nextId));
    if (nextStudent) {
      setCardholderName(nextStudent.name);
    }
  };

  const toggleCourseInCart = (courseId) => {
    setCheckoutResult(null);
    setCartCourseIds((prev) => {
      if (prev.includes(courseId)) {
        return prev.filter((id) => id !== courseId);
      }
      if (selectedStudentId) {
        trackFunnelEvent(Number(selectedStudentId), courseId, 'ADD_TO_CART');
      }
      return [...prev, courseId];
    });
  };

  const handleApplyCoupon = (e) => {
    e.preventDefault();
    setAppliedCoupon(couponInput.trim());
    setCheckoutResult(null);
  };

  const handleQuickApplyPromo = (code) => {
    setCouponInput(code);
    setAppliedCoupon(code);
    setCheckoutResult(null);
  };

  const handleCheckoutSubmit = async (e) => {
    e.preventDefault();
    if (!selectedStudentId || cartCourseIds.length === 0) return;

    setSubmitting(true);
    setCheckoutResult(null);
    setCheckoutStep('Initializing Payment Intent via Gateway API...');

    try {
      await Promise.all(
        cartCourseIds.map((cid) => trackFunnelEvent(Number(selectedStudentId), cid, 'CHECKOUT_START'))
      );

      const intent = await createPaymentIntent({
        studentId: Number(selectedStudentId),
        courseIds: cartCourseIds,
        couponCode: appliedCoupon,
        pointsToRedeem: Number(pointsToRedeem) || 0,
        paymentMethod,
        gatewayProvider,
        stripeSecretKey: stripeSecretKey.trim() || undefined,
        sslStoreId: sslStoreId.trim() || undefined,
        sslStorePasswd: sslStorePasswd.trim() || undefined
      });

      if (!intent.success) {
        setCheckoutResult({
          success: false,
          paymentStatus: intent.status || 'GATEWAY_ERROR',
          message: intent.message || 'Failed to initialize Payment Gateway API session.',
          validationErrors: [intent.message || 'Gateway API intent creation failed'],
          invoices: [],
          gatewayProvider: intent.provider,
          intentId: intent.intentId
        });
        return;
      }

      setCheckoutStep(`Authorizing via ${intent.provider}...`);

      const response = await processCheckout({
        studentId: Number(selectedStudentId),
        courseIds: cartCourseIds,
        couponCode: appliedCoupon,
        pointsToRedeem: Number(pointsToRedeem) || 0,
        paymentMethod,
        paymentDetails: {
          cardholderName,
          cardNumber,
          expiry,
          cvc,
          walletPhone,
          walletPin,
          simulateFailure,
          intentId: intent.intentId,
          gatewayProvider,
          stripeSecretKey: stripeSecretKey.trim() || undefined,
          sslStoreId: sslStoreId.trim() || undefined,
          sslStorePasswd: sslStorePasswd.trim() || undefined
        }
      });

      setCheckoutResult(response);
      if (response.success) {
        setCartCourseIds([]);
        setCouponInput('');
        setAppliedCoupon('');
        setPointsToRedeem(0);
        await loadWorkspaceData(selectedStudentId);
      }
    } catch (err) {
      setCheckoutResult({
        success: false,
        paymentStatus: 'ERROR',
        message: err?.response?.data?.message || 'Checkout request failed.',
        validationErrors: [err?.message || 'Unexpected server error'],
        invoices: []
      });
    } finally {
      setSubmitting(false);
      setCheckoutStep('');
    }
  };

  return (
    <div className="checkout-page">
      <div className="checkout-header">
        <div>
          <h1>Integrated Checkout & Invoicing</h1>
          <p>
            Validate cart eligibility, apply dynamic promotions &amp; reward points, process payments, and download PDF invoices.
          </p>
        </div>
        <button className="btn btn-outline" onClick={() => loadWorkspaceData(selectedStudentId)}>
          Refresh Catalog
        </button>
      </div>

      {loadError && <div className="alert alert-error">{loadError}</div>}

      {/* Active Student Selector */}
      <div className="student-bar">
        <div className="student-select-group">
          <label htmlFor="student-select" style={{ fontWeight: 700, fontSize: '14px' }}>
            Active Student:
          </label>
          <select
            id="student-select"
            value={selectedStudentId}
            onChange={(e) => handleStudentChange(e.target.value)}
            disabled={loadingInitial || students.length === 0}
          >
            {students.map((s) => {
              const availableCount = Math.max(0, catalog.length - (s.enrolledCourseIds?.length || 0));
              return (
                <option key={s.userId} value={s.userId}>
                  #{s.userId} — {s.name} ({s.email}) · {availableCount > 0 ? `${availableCount} available` : 'All enrolled'}
                </option>
              );
            })}
          </select>
        </div>

        {activeStudent && (
          <div className="student-pills">
            <span className="pill pill-slate">
              {activeStudent.major || 'General'} · {activeStudent.level || 'Student'}
            </span>
            <span className="pill pill-amber">
              Reward Points: {activeStudent.rewardPoints} pts
            </span>
            <span className="pill pill-blue">
              Enrolled Courses: {activeStudent.enrolledCourseIds.length}
            </span>
          </div>
        )}
      </div>

      {/* Payment Gateway API Connection Banner */}
      <div className="student-bar" style={{ marginBottom: '16px', padding: '12px 18px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <span
            className={`pill ${gatewayStatus?.connected ? 'pill-green' : 'pill-amber'}`}
          >
            {gatewayStatus?.connected ? '● API Connected' : '○ Checking Gateway API'}
          </span>
          <strong style={{ fontSize: '13px' }}>
            {gatewayStatus?.provider || 'EduMarket Payment Gateway API'}
          </strong>
          {gatewayStatus?.endpoint && (
            <span style={{ fontSize: '12px', color: '#64748b' }}>
              {gatewayStatus.endpoint}
              {gatewayStatus.latencyMs > 0 ? ` · ${gatewayStatus.latencyMs}ms` : ''}
            </span>
          )}
        </div>
        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-outline"
            style={{ padding: '6px 12px', fontSize: '12px' }}
            onClick={() => checkGatewayConnection()}
            disabled={checkingGateway}
          >
            {checkingGateway ? 'Checking...' : 'Test API Connection'}
          </button>
          <button
            type="button"
            className="btn btn-outline"
            style={{ padding: '6px 12px', fontSize: '12px' }}
            onClick={() => setShowGatewayConfig((v) => !v)}
          >
            {showGatewayConfig ? 'Hide API Settings' : 'Gateway API Settings'}
          </button>
        </div>
      </div>

      {showGatewayConfig && (
        <div className="panel-card" style={{ marginBottom: '18px' }}>
          <h3 style={{ margin: '0 0 8px', fontSize: '15px' }}>
            Payment Gateway API Provider Configuration
          </h3>
          <p style={{ margin: '0 0 12px', fontSize: '12px', color: '#475569' }}>
            Defaults to the connected EduMarket Payment Gateway REST API. Optionally supply Stripe Sandbox or SSLCommerz Sandbox credentials to route live HTTP requests to external gateways.
          </p>
          <div className="form-row" style={{ flexWrap: 'wrap' }}>
            <select
              className="form-input"
              style={{ maxWidth: '240px' }}
              value={gatewayProvider}
              onChange={(e) => {
                setGatewayProvider(e.target.value);
                checkGatewayConnection(e.target.value);
              }}
            >
              <option value="AUTO">Auto (External if configured, else REST API)</option>
              <option value="REST_API">EduMarket Payment Gateway REST API</option>
              <option value="STRIPE">Stripe Sandbox API (Card)</option>
              <option value="SSLCOMMERZ">SSLCommerz Sandbox API (bKash/Nagad/Rocket/Card)</option>
            </select>

            {gatewayProvider === 'STRIPE' && (
              <input
                className="form-input"
                type="password"
                placeholder="Stripe sk_test_... secret key"
                value={stripeSecretKey}
                onChange={(e) => setStripeSecretKey(e.target.value)}
              />
            )}

            {gatewayProvider === 'SSLCOMMERZ' && (
              <>
                <input
                  className="form-input"
                  placeholder="SSLCommerz Store ID"
                  value={sslStoreId}
                  onChange={(e) => setSslStoreId(e.target.value)}
                />
                <input
                  className="form-input"
                  type="password"
                  placeholder="SSLCommerz Store Password"
                  value={sslStorePasswd}
                  onChange={(e) => setSslStorePasswd(e.target.value)}
                />
              </>
            )}

            <button
              type="button"
              className="btn btn-primary"
              onClick={() => checkGatewayConnection()}
            >
              Verify Connection
            </button>
          </div>
          {gatewayStatus?.message && (
            <div style={{ fontSize: '12px', color: gatewayStatus.connected ? '#065f46' : '#991b1b' }}>
              {gatewayStatus.message}
            </div>
          )}
        </div>
      )}

      {allCoursesEnrolledForActive && (
        <div
          className="alert alert-warn"
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: '10px',
            marginBottom: '18px'
          }}
        >
          <span>
            <strong>{activeStudent.name}</strong> is already enrolled in all {catalog.length} catalog courses, so duplicate purchases are blocked.
            {eligibleStudent
              ? ` Switch to ${eligibleStudent.name} to complete a new checkout payment.`
              : ''}
          </span>
          {eligibleStudent && (
            <button
              type="button"
              className="btn btn-primary"
              style={{ padding: '6px 12px', fontSize: '12px' }}
              onClick={() => handleStudentChange(String(eligibleStudent.userId))}
            >
              Switch to {eligibleStudent.name}
            </button>
          )}
        </div>
      )}

      {/* Active Promotions Strip */}
      {promotions.length > 0 && (
        <div className="promo-strip">
          <strong style={{ color: '#1e3a8a' }}>Active Promotions:</strong>
          {promotions.map((p) => (
            <button
              key={p.promotionId}
              type="button"
              className="promo-chip"
              onClick={() => handleQuickApplyPromo(p.couponCode)}
              title={`Click to apply ${p.couponCode}`}
            >
              {p.couponCode} · -${Number(p.discountValue).toFixed(0)} ({p.type}) · Course #{p.courseId}
            </button>
          ))}
        </div>
      )}

      <div className="checkout-grid">
        {/* Left Column: Course Catalog */}
        <div className="panel-card">
          <h2 className="panel-title">Course Catalog</h2>
          {loadingInitial ? (
            <p style={{ color: '#64748b' }}>Loading courses...</p>
          ) : catalog.length === 0 ? (
            <p style={{ color: '#64748b' }}>No courses found in database.</p>
          ) : (
            <div className="course-grid">
              {[...catalog]
                .sort((a, b) => Number(enrolledSet.has(a.courseId)) - Number(enrolledSet.has(b.courseId)))
                .map((course) => {
                const inCart = cartCourseIds.includes(course.courseId);
                const alreadyEnrolled = enrolledSet.has(course.courseId);
                return (
                  <div key={course.courseId} className={`course-card ${inCart ? 'in-cart' : ''}`}>
                    <div>
                      <div className="course-meta" style={{ marginBottom: '6px' }}>
                        <span>Course #{course.courseId} · {course.level || 'All Levels'}</span>
                        {alreadyEnrolled && <span className="pill pill-green">Enrolled</span>}
                      </div>
                      <h3 className="course-title">{course.title}</h3>
                      <p className="course-desc">{course.description || 'Comprehensive EduMarket course.'}</p>
                      <div className="course-meta">
                        <span>Instructor: {course.instructorName}</span>
                      </div>
                      {course.earlyBirdCode && (
                        <div style={{ marginTop: '8px' }}>
                          <span className="pill pill-amber">
                            Early Bird {course.earlyBirdCode}: -${Number(course.earlyBirdDiscount).toFixed(2)}
                          </span>
                        </div>
                      )}
                    </div>

                    <div className="course-price-row">
                      <span className="price-tag">${Number(course.price).toFixed(2)}</span>
                      {alreadyEnrolled ? (
                        <button
                          type="button"
                          className="btn btn-outline"
                          disabled
                          style={{ opacity: 0.65, cursor: 'not-allowed' }}
                        >
                          ✓ Already Enrolled
                        </button>
                      ) : (
                        <button
                          type="button"
                          className={`btn ${inCart ? 'btn-danger-outline' : 'btn-primary'}`}
                          onClick={() => toggleCourseInCart(course.courseId)}
                        >
                          {inCart ? 'Remove' : '+ Add to Cart'}
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Right Column: Cart Validation, Discounts & Payment Gateway */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '18px' }}>
          <div className="panel-card">
            <h2 className="panel-title">Cart &amp; Dynamic Pricing ({cartCourseIds.length})</h2>

            {cartCourseIds.length === 0 ? (
              <p style={{ color: '#64748b', fontSize: '14px', margin: 0 }}>
                Select one or more courses from the catalog to preview discounts and check out.
              </p>
            ) : (
              <>
                <div className="cart-lines">
                  {(preview?.items || []).map((item) => (
                    <div
                      key={item.courseId}
                      className={`cart-line ${item.alreadyEnrolled ? 'invalid' : ''}`}
                    >
                      <div>
                        <div style={{ fontWeight: 700, fontSize: '14px' }}>{item.title}</div>
                        <div style={{ fontSize: '12px', color: '#475569' }}>
                          {item.couponCode
                            ? `Applied ${item.couponCode} (${item.promotionType}): -$${Number(item.discountAmount).toFixed(2)}`
                            : 'Standard pricing'}
                          {item.alreadyEnrolled && ' · Already enrolled'}
                        </div>
                      </div>
                      <div style={{ textAlign: 'right' }}>
                        {Number(item.discountAmount) > 0 && (
                          <div style={{ fontSize: '12px', color: '#94a3b8', textDecoration: 'line-through' }}>
                            ${Number(item.originalPrice).toFixed(2)}
                          </div>
                        )}
                        <div style={{ fontWeight: 700, fontSize: '15px' }}>
                          ${Number(item.finalPrice).toFixed(2)}
                        </div>
                      </div>
                    </div>
                  ))}
                </div>

                {/* Coupon Input */}
                <form onSubmit={handleApplyCoupon} className="form-row">
                  <input
                    className="form-input"
                    type="text"
                    placeholder="Enter coupon code (e.g. PY300)"
                    value={couponInput}
                    onChange={(e) => setCouponInput(e.target.value)}
                  />
                  <button type="submit" className="btn btn-outline" style={{ whiteSpace: 'nowrap' }}>
                    Apply Code
                  </button>
                </form>

                {/* Reward Points Redemption */}
                {activeStudent && (
                  <div style={{ marginBottom: '12px' }}>
                    <label className="form-label" htmlFor="points-input">
                      Redeem Reward Points (Available: {activeStudent.rewardPoints} pts · 1 pt = $1.00)
                    </label>
                    <div className="form-row" style={{ marginBottom: 0 }}>
                      <input
                        id="points-input"
                        className="form-input"
                        type="number"
                        min={0}
                        max={activeStudent.rewardPoints}
                        value={pointsToRedeem}
                        onChange={(e) => setPointsToRedeem(e.target.value)}
                      />
                      <button
                        type="button"
                        className="btn btn-outline"
                        style={{ whiteSpace: 'nowrap' }}
                        onClick={() => setPointsToRedeem(activeStudent.rewardPoints)}
                      >
                        Use Max
                      </button>
                    </div>
                  </div>
                )}

                {/* Validation Messages */}
                {preview?.validationErrors?.length > 0 && (
                  <div className="alert alert-error">
                    <strong>Cart Validation Errors:</strong>
                    <ul style={{ margin: '6px 0 0', paddingLeft: '18px' }}>
                      {preview.validationErrors.map((err, idx) => (
                        <li key={idx}>{err}</li>
                      ))}
                    </ul>
                  </div>
                )}

                {preview?.warnings?.length > 0 && (
                  <div className="alert alert-warn">
                    {preview.warnings.map((w, idx) => (
                      <div key={idx}>{w}</div>
                    ))}
                  </div>
                )}

                {/* Price Breakdown */}
                {preview && (
                  <div className="summary-box">
                    <div className="summary-row">
                      <span>Subtotal</span>
                      <span>${Number(preview.subtotal).toFixed(2)}</span>
                    </div>
                    <div className="summary-row" style={{ color: '#059669' }}>
                      <span>Promotion Discount</span>
                      <span>-${Number(preview.promotionDiscount).toFixed(2)}</span>
                    </div>
                    <div className="summary-row" style={{ color: '#059669' }}>
                      <span>Reward Points ({preview.pointsRedeemed} pts)</span>
                      <span>-${Number(preview.pointsDiscount).toFixed(2)}</span>
                    </div>
                    <div className="summary-total">
                      <span>Net Payable</span>
                      <span>${Number(preview.finalTotal).toFixed(2)}</span>
                    </div>
                  </div>
                )}

                {/* Payment Gateway Form */}
                <form onSubmit={handleCheckoutSubmit}>
                  <h3 style={{ margin: '14px 0 10px', fontSize: '15px' }}>Payment Gateway</h3>
                  <div className="method-tabs">
                    {PAYMENT_METHODS.map((m) => (
                      <button
                        key={m}
                        type="button"
                        className={`method-tab ${paymentMethod === m ? 'active' : ''}`}
                        onClick={() => setPaymentMethod(m)}
                      >
                        {m}
                      </button>
                    ))}
                  </div>

                  {paymentMethod === 'Card' ? (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                      <div>
                        <label className="form-label">Cardholder Name</label>
                        <input
                          className="form-input"
                          value={cardholderName}
                          onChange={(e) => setCardholderName(e.target.value)}
                          placeholder="Full name on card"
                        />
                      </div>
                      <div>
                        <label className="form-label">Card Number (Test approve: 4242... / Decline: ...0002)</label>
                        <input
                          className="form-input"
                          value={cardNumber}
                          onChange={(e) => setCardNumber(e.target.value)}
                          placeholder="4242 4242 4242 4242"
                        />
                      </div>
                      <div className="form-row" style={{ marginBottom: 0 }}>
                        <div style={{ flex: 1 }}>
                          <label className="form-label">Expiry (MM/YY)</label>
                          <input
                            className="form-input"
                            value={expiry}
                            onChange={(e) => setExpiry(e.target.value)}
                            placeholder="12/28"
                          />
                        </div>
                        <div style={{ flex: 1 }}>
                          <label className="form-label">CVC</label>
                          <input
                            className="form-input"
                            value={cvc}
                            onChange={(e) => setCvc(e.target.value)}
                            placeholder="123"
                          />
                        </div>
                      </div>
                    </div>
                  ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                      <div>
                        <label className="form-label">{paymentMethod} Account Number</label>
                        <input
                          className="form-input"
                          value={walletPhone}
                          onChange={(e) => setWalletPhone(e.target.value)}
                          placeholder="01712345678"
                        />
                      </div>
                      <div>
                        <label className="form-label">{paymentMethod} PIN / OTP</label>
                        <input
                          className="form-input"
                          type="password"
                          value={walletPin}
                          onChange={(e) => setWalletPin(e.target.value)}
                          placeholder="4-6 digit PIN"
                        />
                      </div>
                    </div>
                  )}

                  <label
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '8px',
                      marginTop: '12px',
                      fontSize: '13px',
                      color: '#475569',
                      cursor: 'pointer'
                    }}
                  >
                    <input
                      type="checkbox"
                      checked={simulateFailure}
                      onChange={(e) => setSimulateFailure(e.target.checked)}
                    />
                    Simulate gateway decline (records FAILED payment audit log)
                  </label>

                  <button
                    type="submit"
                    className="btn btn-success"
                    style={{ width: '100%', marginTop: '14px', padding: '12px', fontSize: '15px' }}
                    disabled={submitting || !preview?.valid}
                  >
                    {submitting
                      ? checkoutStep || 'Processing Secure Payment...'
                      : `Pay $${Number(preview?.finalTotal || 0).toFixed(2)} & Generate Invoice`}
                  </button>
                </form>
              </>
            )}
          </div>

          {/* Checkout Outcome & Instant PDF Invoice Download */}
          {checkoutResult && (
            <div className="panel-card">
              <div className={`alert ${checkoutResult.success ? 'alert-success' : 'alert-error'}`} style={{ marginBottom: checkoutResult.invoices?.length ? '14px' : 0 }}>
                <div style={{ fontWeight: 700, marginBottom: '4px' }}>
                  {checkoutResult.success ? 'Payment Confirmed' : `Checkout ${checkoutResult.paymentStatus}`}
                </div>
                <div>{checkoutResult.message}</div>
                {checkoutResult.transactionRef && (
                  <div style={{ fontSize: '12px', marginTop: '6px' }}>
                    Ref: <strong>{checkoutResult.transactionRef}</strong> · {checkoutResult.maskedPaymentSource}
                    {checkoutResult.gatewayProvider && ` · via ${checkoutResult.gatewayProvider}`}
                    {checkoutResult.intentId && ` (${checkoutResult.intentId})`}
                  </div>
                )}
                {checkoutResult.validationErrors?.length > 0 && (
                  <ul style={{ margin: '6px 0 0', paddingLeft: '18px' }}>
                    {checkoutResult.validationErrors.map((err, i) => (
                      <li key={i}>{err}</li>
                    ))}
                  </ul>
                )}
              </div>

              {checkoutResult.invoices?.length > 0 && (
                <div>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px', flexWrap: 'wrap', gap: '8px' }}>
                    <strong>Generated PDF Invoices</strong>
                    {checkoutResult.invoices.length > 1 && (
                      <a
                        className="btn btn-primary"
                        href={getBatchReceiptPdfUrl(checkoutResult.invoices.map((i) => i.invoiceId))}
                        target="_blank"
                        rel="noreferrer"
                      >
                        Download Combined Receipt PDF
                      </a>
                    )}
                  </div>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                    {checkoutResult.invoices.map((inv) => (
                      <div key={inv.invoiceId} className="cart-line">
                        <div>
                          <div style={{ fontWeight: 700, fontSize: '14px' }}>{inv.invoiceNumber}</div>
                          <div style={{ fontSize: '12px', color: '#475569' }}>
                            {inv.courseTitle} · Paid ${Number(inv.totalAmount).toFixed(2)}
                          </div>
                        </div>
                        <a
                          className="btn btn-outline"
                          href={getInvoicePdfUrl(inv.invoiceId)}
                          target="_blank"
                          rel="noreferrer"
                        >
                          Download PDF
                        </a>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
