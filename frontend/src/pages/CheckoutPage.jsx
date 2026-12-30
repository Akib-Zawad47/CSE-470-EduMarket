import React, { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  fetchCatalog,
  fetchActivePromotions,
  fetchMyStudentProfile,
  fetchGatewayStatus,
  createPaymentIntent,
  previewCart,
  processCheckout,
  verifySslCommerzPayment,
  trackFunnelEvent,
  downloadInvoicePdf,
  downloadBatchReceiptPdf
} from '../services/checkoutService';
import '../styles/checkout.css';

const PAYMENT_METHODS = ['Card', 'bKash', 'Nagad', 'Rocket'];

const DEFAULT_TOKEN_FOR_METHOD = {
  Card: 'tok_sandbox_card_approve',
  bKash: 'tok_sandbox_bkash_approve',
  Nagad: 'tok_sandbox_nagad_approve',
  Rocket: 'tok_sandbox_rocket_approve',
};

function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `chk_${crypto.randomUUID()}`;
  }
  return `chk_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
}

export default function CheckoutPage() {
  const [searchParams] = useSearchParams();
  const initialCourseIdParam = Number(searchParams.get('courseId') || 0);
  const affiliateClickIdParam = Number(searchParams.get('clickId') || 0) || null;
  const sslReturnTranId = searchParams.get('tran_id') || '';
  const sslReturnValId = searchParams.get('val_id') || '';
  const sslReturnStatus = searchParams.get('sslStatus') || '';

  const [activeStudent, setActiveStudent] = useState(null);
  const [catalog, setCatalog] = useState([]);
  const [promotions, setPromotions] = useState([]);
  const [cartCourseIds, setCartCourseIds] = useState([]);
  const [couponInput, setCouponInput] = useState('');
  const [appliedCoupon, setAppliedCoupon] = useState('');
  const [pointsToRedeem, setPointsToRedeem] = useState(0);

  const [preview, setPreview] = useState(null);
  const [loadingInitial, setLoadingInitial] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [downloadError, setDownloadError] = useState('');

  const [paymentMethod, setPaymentMethod] = useState('Card');
  const [payerName, setPayerName] = useState('');
  const [paymentToken, setPaymentToken] = useState(DEFAULT_TOKEN_FOR_METHOD.Card);
  const [walletAccountHint, setWalletAccountHint] = useState('');
  const [simulateFailure, setSimulateFailure] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [checkoutStep, setCheckoutStep] = useState('');
  const [checkoutResult, setCheckoutResult] = useState(null);

  const [gatewayStatus, setGatewayStatus] = useState(null);
  const [checkingGateway, setCheckingGateway] = useState(false);
  const [gatewayProvider, setGatewayProvider] = useState('AUTO');
  const [idempotencyNonce, setIdempotencyNonce] = useState(() => generateIdempotencyKey());
  const [verifyingSsl, setVerifyingSsl] = useState(false);

  const checkGatewayConnection = useCallback(async (providerOverride) => {
    setCheckingGateway(true);
    try {
      const status = await fetchGatewayStatus({
        provider: providerOverride || gatewayProvider,
      });
      setGatewayStatus(status);
    } catch (err) {
      setGatewayStatus({
        connected: false,
        provider: 'Payment Gateway API',
        message: err?.response?.data?.message || err?.message || 'Unable to reach Payment Gateway API.',
        latencyMs: 0,
      });
    } finally {
      setCheckingGateway(false);
    }
  }, [gatewayProvider]);

  const loadWorkspaceData = useCallback(async () => {
    setLoadingInitial(true);
    setLoadError('');
    try {
      const [catalogRes, profileRes, promosRes, gwStatus] = await Promise.all([
        fetchCatalog(),
        fetchMyStudentProfile(),
        fetchActivePromotions(),
        fetchGatewayStatus({ provider: gatewayProvider }).catch(() => null),
      ]);
      setCatalog(catalogRes || []);
      setActiveStudent(profileRes || null);
      setPromotions(promosRes || []);
      if (gwStatus) {
        setGatewayStatus(gwStatus);
      }
      if (profileRes?.name) {
        setPayerName((prev) => prev || profileRes.name);
      }
      if (initialCourseIdParam > 0 && Array.isArray(catalogRes)) {
        const existsInCatalog = catalogRes.some((c) => Number(c.courseId) === initialCourseIdParam);
        const alreadyEnrolled = (profileRes?.enrolledCourseIds || []).includes(initialCourseIdParam);
        if (existsInCatalog && !alreadyEnrolled) {
          setCartCourseIds((prev) => (prev.includes(initialCourseIdParam) ? prev : [...prev, initialCourseIdParam]));
        }
      }
    } catch (err) {
      setLoadError(
        err?.response?.data?.message ||
          err?.message ||
          'Unable to reach checkout backend API. Sign in as a Student and ensure Spring Boot is running.'
      );
    } finally {
      setLoadingInitial(false);
    }
  }, [gatewayProvider, initialCourseIdParam]);

  useEffect(() => {
    loadWorkspaceData();
  }, [loadWorkspaceData]);

  const studentId = activeStudent?.userId;
  const enrolledSet = new Set(activeStudent?.enrolledCourseIds || []);
  const allCoursesEnrolledForActive =
    Boolean(activeStudent) && catalog.length > 0 && catalog.every((c) => enrolledSet.has(c.courseId));
  const isZeroBalance = Boolean(preview?.valid) && Number(preview?.finalTotal || 0) === 0;
  const isSslCommerzMode = !isZeroBalance && gatewayProvider === 'SSLCOMMERZ';
  const idempotencyKey = `${idempotencyNonce}_${cartCourseIds.join('-')}_${Number(pointsToRedeem) || 0}_${paymentMethod}_${gatewayProvider}`.slice(0, 115);

  useEffect(() => {
    if (!studentId) return;
    if (cartCourseIds.length === 0) {
      setPreview(null);
      return;
    }

    let cancelled = false;
    const runPreview = async () => {
      try {
        const res = await previewCart({
          courseIds: cartCourseIds,
          couponCode: appliedCoupon,
          pointsToRedeem: Number(pointsToRedeem) || 0,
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
  }, [studentId, cartCourseIds, appliedCoupon, pointsToRedeem]);

  const handleMethodChange = (nextMethod) => {
    setPaymentMethod(nextMethod);
    setPaymentToken(DEFAULT_TOKEN_FOR_METHOD[nextMethod] || 'tok_sandbox_card_approve');
  };

  const toggleCourseInCart = (courseId) => {
    setCheckoutResult(null);
    setCartCourseIds((prev) => {
      if (prev.includes(courseId)) {
        return prev.filter((id) => id !== courseId);
      }
      if (studentId) {
        trackFunnelEvent(studentId, courseId, 'ADD_TO_CART');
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

  const handleDownloadInvoice = async (invoiceId, invoiceNumber) => {
    setDownloadError('');
    try {
      await downloadInvoicePdf(invoiceId, invoiceNumber);
    } catch (err) {
      setDownloadError(err?.message || 'Failed to download invoice PDF.');
    }
  };

  const handleDownloadBatch = async (invoiceIds) => {
    setDownloadError('');
    try {
      await downloadBatchReceiptPdf(invoiceIds);
    } catch (err) {
      setDownloadError(err?.message || 'Failed to download combined receipt PDF.');
    }
  };

  const handleVerifySslReturn = async () => {
    if (!sslReturnTranId || !sslReturnValId) return;
    setVerifyingSsl(true);
    setDownloadError('');
    try {
      const response = await verifySslCommerzPayment({
        tranId: sslReturnTranId,
        valId: sslReturnValId,
      });
      setCheckoutResult(response);
      if (response.success) {
        await loadWorkspaceData();
      }
    } catch (err) {
      setCheckoutResult({
        success: false,
        paymentStatus: 'VERIFICATION_FAILED',
        message: err?.response?.data?.message || err?.message || 'SSLCommerz verification failed.',
        validationErrors: [err?.message || 'Unable to verify SSLCommerz transaction.'],
        invoices: [],
      });
    } finally {
      setVerifyingSsl(false);
    }
  };

  const handleCheckoutSubmit = async (e) => {
    e.preventDefault();
    if (!studentId || cartCourseIds.length === 0) return;

    setSubmitting(true);
    setCheckoutResult(null);
    setDownloadError('');
    setCheckoutStep(
      isZeroBalance
        ? 'Settling ৳0.00 enrollment...'
        : isSslCommerzMode
          ? 'Initializing SSLCommerz Hosted Redirect Session...'
          : 'Initializing Tokenized Payment Intent...'
    );

    try {
      await Promise.all(
        cartCourseIds.map((cid) => trackFunnelEvent(studentId, cid, 'CHECKOUT_START'))
      );

      let intentId = null;
      if (!isSslCommerzMode) {
        const intent = await createPaymentIntent({
          courseIds: cartCourseIds,
          couponCode: appliedCoupon,
          pointsToRedeem: Number(pointsToRedeem) || 0,
          paymentMethod,
          gatewayProvider,
        });

        if (!intent.success) {
          setCheckoutResult({
            success: false,
            paymentStatus: intent.status || 'GATEWAY_ERROR',
            message: intent.message || 'Failed to initialize Payment Gateway session.',
            validationErrors: [intent.message || 'Gateway intent creation failed'],
            invoices: [],
            gatewayProvider: intent.provider,
            intentId: intent.intentId,
          });
          return;
        }
        intentId = intent.intentId;
        setCheckoutStep(
          isZeroBalance
            ? 'Activating enrollments and generating invoices...'
            : `Confirming tokenized payment via ${intent.provider}...`
        );
      }

      const response = await processCheckout({
        courseIds: cartCourseIds,
        couponCode: appliedCoupon,
        pointsToRedeem: Number(pointsToRedeem) || 0,
        paymentMethod,
        idempotencyKey,
        affiliateClickId: affiliateClickIdParam || undefined,
        paymentDetails: {
          payerName: payerName.trim() || activeStudent?.name || 'Student',
          paymentToken: isZeroBalance || isSslCommerzMode ? undefined : paymentToken.trim(),
          walletAccountHint: isZeroBalance || isSslCommerzMode ? undefined : walletAccountHint.trim() || undefined,
          simulateFailure: isZeroBalance ? false : simulateFailure,
          intentId: intentId || undefined,
          gatewayProvider,
        },
      });

      setCheckoutResult(response);
      if (response.success) {
        setCartCourseIds([]);
        setCouponInput('');
        setAppliedCoupon('');
        setPointsToRedeem(0);
        setIdempotencyNonce(generateIdempotencyKey());
        await loadWorkspaceData();
      }
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } catch (err) {
      setCheckoutResult({
        success: false,
        paymentStatus: 'ERROR',
        message: err?.response?.data?.message || err?.message || 'Checkout request failed.',
        validationErrors: [err?.message || 'Unexpected server error'],
        invoices: [],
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
          <h1>Integrated Checkout &amp; Invoicing</h1>
          <p>
            Validate cart eligibility, apply dynamic promotions &amp; reward points, confirm tokenized payments, and download authenticated PDF invoices.
          </p>
        </div>
        <button className="btn btn-outline" onClick={() => loadWorkspaceData()}>
          Refresh Catalog
        </button>
      </div>

      {loadError && <div className="alert alert-error">{loadError}</div>}
      {downloadError && <div className="alert alert-error">{downloadError}</div>}
      {sslReturnStatus && (
        <div className="alert alert-warn" style={{ marginBottom: '16px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
          <span>
            SSLCommerz redirect returned with status <strong>{sslReturnStatus}</strong>
            {sslReturnTranId ? ` (Ref: ${sslReturnTranId})` : ''}. Enrollment activates only after server-side Order Validation succeeds.
          </span>
          {sslReturnTranId && sslReturnValId && (
            <button
              type="button"
              className="btn btn-primary"
              onClick={handleVerifySslReturn}
              disabled={verifyingSsl}
            >
              {verifyingSsl ? 'Verifying with SSLCommerz...' : 'Verify Payment Now'}
            </button>
          )}
        </div>
      )}

      {/* Signed-in Student Summary */}
      {activeStudent && (
        <div className="student-bar">
          <div>
            <strong>{activeStudent.name}</strong>{' '}
            <span style={{ color: '#64748b', fontSize: '13px' }}>({activeStudent.email})</span>
          </div>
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
        </div>
      )}

      {/* Server-Managed Payment Gateway Status Banner */}
      <div className="student-bar" style={{ marginBottom: '16px', padding: '12px 18px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <span className={`pill ${gatewayStatus?.connected ? 'pill-green' : 'pill-amber'}`}>
            {gatewayStatus?.connected ? '● Gateway Ready' : '○ Gateway Status'}
          </span>
          <strong style={{ fontSize: '13px' }}>
            {gatewayStatus?.provider || 'EduMarket Tokenized Sandbox Gateway'}
          </strong>
          {gatewayStatus?.message && (
            <span style={{ fontSize: '12px', color: '#64748b' }}>
              {gatewayStatus.message}
            </span>
          )}
        </div>
        <div style={{ display: 'flex', gap: '8px', alignItems: 'center', flexWrap: 'wrap' }}>
          <select
            className="form-input"
            style={{ width: 'auto', fontSize: '12px', padding: '6px 10px' }}
            value={gatewayProvider}
            onChange={(e) => {
              setGatewayProvider(e.target.value);
              checkGatewayConnection(e.target.value);
            }}
            aria-label="Payment gateway mode"
          >
            <option value="AUTO">Auto (Server-Configured)</option>
            <option value="SANDBOX">EduMarket Tokenized Sandbox</option>
            <option value="STRIPE">Stripe Sandbox (Server Key)</option>
            <option value="SSLCOMMERZ">SSLCommerz Hosted Redirect (Server IPN)</option>
          </select>
          <button
            type="button"
            className="btn btn-outline"
            style={{ padding: '6px 12px', fontSize: '12px' }}
            onClick={() => checkGatewayConnection()}
            disabled={checkingGateway}
          >
            {checkingGateway ? 'Checking...' : 'Check Gateway'}
          </button>
        </div>
      </div>

      {checkoutResult?.success && (
        <div
          className="alert alert-success"
          role="status"
          style={{
            marginBottom: '20px',
            padding: '16px 20px',
            border: '2px solid #16a34a',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: '12px',
          }}
        >
          <div>
            <div style={{ fontSize: '18px', fontWeight: 800, color: '#14532d' }}>
              &#10003; Payment Successful!
            </div>
            <div style={{ marginTop: '4px', fontSize: '14px' }}>
              {checkoutResult.message || 'Your payment was completed, enrollments are now active, and your invoice is ready.'}
            </div>
            {checkoutResult.transactionRef && (
              <div style={{ fontSize: '12px', marginTop: '4px', color: '#166534' }}>
                Transaction Ref: <strong>{checkoutResult.transactionRef}</strong> · Paid ৳{Number(checkoutResult.finalTotal || 0).toFixed(2)}
              </div>
            )}
          </div>
          {checkoutResult.invoices?.length > 0 && (
            <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
              {checkoutResult.invoices.map((inv) => (
                <button
                  key={inv.invoiceId}
                  type="button"
                  className="btn btn-primary"
                  onClick={() => handleDownloadInvoice(inv.invoiceId, inv.invoiceNumber)}
                >
                  Download Invoice ({inv.invoiceNumber})
                </button>
              ))}
            </div>
          )}
        </div>
      )}

      {allCoursesEnrolledForActive && (
        <div className="alert alert-warn" style={{ marginBottom: '18px' }}>
          <strong>{activeStudent.name}</strong> is already enrolled in all {catalog.length} catalog courses, so duplicate purchases are blocked.
        </div>
      )}

      {/* Active Promotions Strip */}
      {promotions.length > 0 && (
        <div className="promo-strip">
          <strong style={{ color: '#713f12' }}>Active Promotions:</strong>
          {promotions.map((p) => (
            <button
              key={p.promotionId}
              type="button"
              className="promo-chip"
              onClick={() => handleQuickApplyPromo(p.couponCode)}
              title={`Click to apply ${p.couponCode}`}
            >
              {p.couponCode} · -৳{Number(p.discountValue).toFixed(0)} ({p.type}) · Course #{p.courseId}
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
                              Early Bird {course.earlyBirdCode}: -৳{Number(course.earlyBirdDiscount).toFixed(2)}
                            </span>
                          </div>
                        )}
                      </div>

                      <div className="course-price-row">
                        <span className="price-tag">৳{Number(course.price).toFixed(2)}</span>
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

        {/* Right Column: Cart Validation, Discounts & Tokenized Payment */}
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
                            ? `Applied ${item.couponCode} (${item.promotionType}): -৳${Number(item.discountAmount).toFixed(2)}`
                            : 'Standard pricing'}
                          {item.alreadyEnrolled && ' · Already enrolled'}
                        </div>
                      </div>
                      <div style={{ textAlign: 'right' }}>
                        {Number(item.discountAmount) > 0 && (
                          <div style={{ fontSize: '12px', color: '#94a3b8', textDecoration: 'line-through' }}>
                            ৳{Number(item.originalPrice).toFixed(2)}
                          </div>
                        )}
                        <div style={{ fontWeight: 700, fontSize: '15px' }}>
                          ৳{Number(item.finalPrice).toFixed(2)}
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
                      Redeem Reward Points (Available: {activeStudent.rewardPoints} pts · 1 pt = ৳1.00)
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
                      <span>৳{Number(preview.subtotal).toFixed(2)}</span>
                    </div>
                    <div className="summary-row" style={{ color: '#059669' }}>
                      <span>Promotion Discount</span>
                      <span>-৳{Number(preview.promotionDiscount).toFixed(2)}</span>
                    </div>
                    <div className="summary-row" style={{ color: '#059669' }}>
                      <span>Reward Points ({preview.pointsRedeemed} pts)</span>
                      <span>-৳{Number(preview.pointsDiscount).toFixed(2)}</span>
                    </div>
                    <div className="summary-total">
                      <span>Net Payable</span>
                      <span>৳{Number(preview.finalTotal).toFixed(2)}</span>
                    </div>
                  </div>
                )}

                {/* Tokenized Payment Form */}
                <form onSubmit={handleCheckoutSubmit}>
                  <h3 style={{ margin: '14px 0 6px', fontSize: '15px' }}>
                    {isZeroBalance
                      ? 'Zero-Balance Settlement (৳0.00)'
                      : isSslCommerzMode
                        ? 'SSLCommerz Hosted Redirect (Verified IPN)'
                        : 'Tokenized Payment Confirmation'}
                  </h3>
                  {isZeroBalance ? (
                    <div className="alert alert-success" style={{ marginBottom: '12px' }}>
                      Net payable is <strong>৳0.00</strong> (fully covered by promotions and/or reward points). No external payment gateway charge is required.
                    </div>
                  ) : isSslCommerzMode ? (
                    <div className="alert alert-warn" style={{ marginBottom: '12px' }}>
                      You will be redirected to SSLCommerz to complete payment. Your attempt remains <strong>PENDING</strong> until EduMarket verifies the transaction via SSLCommerz&apos;s server-side Order Validation API.
                    </div>
                  ) : (
                    <>
                      <p style={{ margin: '0 0 10px', fontSize: '12px', color: '#475569' }}>
                        For your security, EduMarket never collects raw card numbers, CVC codes, or mobile wallet PINs. Gateway credentials are managed on the server, and every checkout is protected by an idempotency key.
                      </p>
                      <div className="method-tabs">
                        {PAYMENT_METHODS.map((m) => (
                          <button
                            key={m}
                            type="button"
                            className={`method-tab ${paymentMethod === m ? 'active' : ''}`}
                            onClick={() => handleMethodChange(m)}
                          >
                            {m}
                          </button>
                        ))}
                      </div>

                      <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                        <div>
                          <label className="form-label" htmlFor="payer-name">Payer Full Name</label>
                          <input
                            id="payer-name"
                            className="form-input"
                            value={payerName}
                            onChange={(e) => setPayerName(e.target.value)}
                            placeholder="Full name"
                            required
                          />
                        </div>

                        <div>
                          <label className="form-label" htmlFor="payment-token">Gateway Payment Token</label>
                          <input
                            id="payment-token"
                            className="form-input"
                            value={paymentToken}
                            onChange={(e) => setPaymentToken(e.target.value)}
                            placeholder="tok_sandbox_card_approve or pm_card_visa"
                            required
                          />
                        </div>

                        {paymentMethod !== 'Card' && (
                          <div>
                            <label className="form-label" htmlFor="wallet-hint">
                              {paymentMethod} Masked Account Reference (optional, last 4 digits)
                            </label>
                            <input
                              id="wallet-hint"
                              className="form-input"
                              value={walletAccountHint}
                              onChange={(e) => setWalletAccountHint(e.target.value)}
                              placeholder="e.g. ****5678"
                            />
                          </div>
                        )}
                      </div>

                      <label
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '8px',
                          marginTop: '12px',
                          fontSize: '13px',
                          color: '#475569',
                          cursor: 'pointer',
                        }}
                      >
                        <input
                          type="checkbox"
                          checked={simulateFailure}
                          onChange={(e) => setSimulateFailure(e.target.checked)}
                        />
                        Simulate gateway decline (records FAILED payment audit log)
                      </label>
                    </>
                  )}

                  <button
                    type="submit"
                    className="btn btn-success"
                    style={{ width: '100%', marginTop: '14px', padding: '12px', fontSize: '15px' }}
                    disabled={submitting || !preview?.valid}
                  >
                    {submitting
                      ? checkoutStep || 'Processing Secure Payment...'
                      : isZeroBalance
                        ? 'Complete ৳0.00 Enrollment & Generate Invoice'
                        : isSslCommerzMode
                          ? `Continue to SSLCommerz (৳${Number(preview?.finalTotal || 0).toFixed(2)})`
                          : `Pay ৳${Number(preview?.finalTotal || 0).toFixed(2)} & Generate Invoice`}
                  </button>
                </form>
              </>
            )}
          </div>

          {/* Checkout Outcome & Authenticated PDF Invoice Download */}
          {checkoutResult && (
            <div className="panel-card">
              <div
                className={`alert ${checkoutResult.success ? 'alert-success' : 'alert-error'}`}
                style={{ marginBottom: checkoutResult.invoices?.length ? '14px' : 0 }}
              >
                <div style={{ fontWeight: 700, marginBottom: '4px' }}>
                  {checkoutResult.success ? '✓ Payment Successful!' : `Checkout ${checkoutResult.paymentStatus}`}
                </div>
                <div>{checkoutResult.message}</div>
                {checkoutResult.transactionRef && (
                  <div style={{ fontSize: '12px', marginTop: '6px' }}>
                    Ref: <strong>{checkoutResult.transactionRef}</strong> · {checkoutResult.maskedPaymentSource}
                    {checkoutResult.gatewayProvider && ` · via ${checkoutResult.gatewayProvider}`}
                    {checkoutResult.intentId && ` (${checkoutResult.intentId})`}
                  </div>
                )}
                {checkoutResult.gatewayPageUrl && (
                  <div style={{ marginTop: '10px' }}>
                    <a
                      href={checkoutResult.gatewayPageUrl}
                      className="btn btn-primary"
                      rel="noopener noreferrer"
                    >
                      Proceed to SSLCommerz Hosted Payment Page
                    </a>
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
                      <button
                        type="button"
                        className="btn btn-primary"
                        onClick={() => handleDownloadBatch(checkoutResult.invoices.map((i) => i.invoiceId))}
                      >
                        Download Combined Receipt PDF
                      </button>
                    )}
                  </div>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                    {checkoutResult.invoices.map((inv) => (
                      <div key={inv.invoiceId} className="cart-line">
                        <div>
                          <div style={{ fontWeight: 700, fontSize: '14px' }}>{inv.invoiceNumber}</div>
                          <div style={{ fontSize: '12px', color: '#475569' }}>
                            {inv.courseTitle} · Paid ৳{Number(inv.totalAmount).toFixed(2)}
                          </div>
                        </div>
                        <button
                          type="button"
                          className="btn btn-outline"
                          onClick={() => handleDownloadInvoice(inv.invoiceId, inv.invoiceNumber)}
                        >
                          Download PDF
                        </button>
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
