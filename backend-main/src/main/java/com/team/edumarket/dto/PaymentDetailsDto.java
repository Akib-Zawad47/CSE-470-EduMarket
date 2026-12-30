package com.team.edumarket.dto;

/**
 * Tokenized payment confirmation details.
 * Raw card numbers, CVC, expiry, wallet PINs, and gateway secret keys are intentionally omitted.
 */
public class PaymentDetailsDto {
    private String payerName;
    private String paymentToken;
    private String walletAccountHint;
    private boolean simulateFailure;
    private String intentId;
    private String gatewayProvider;

    public String getPayerName() { return payerName; }
    public void setPayerName(String payerName) { this.payerName = payerName; }
    public String getPaymentToken() { return paymentToken; }
    public void setPaymentToken(String paymentToken) { this.paymentToken = paymentToken; }
    public String getWalletAccountHint() { return walletAccountHint; }
    public void setWalletAccountHint(String walletAccountHint) { this.walletAccountHint = walletAccountHint; }
    public boolean isSimulateFailure() { return simulateFailure; }
    public void setSimulateFailure(boolean simulateFailure) { this.simulateFailure = simulateFailure; }
    public String getIntentId() { return intentId; }
    public void setIntentId(String intentId) { this.intentId = intentId; }
    public String getGatewayProvider() { return gatewayProvider; }
    public void setGatewayProvider(String gatewayProvider) { this.gatewayProvider = gatewayProvider; }
}
