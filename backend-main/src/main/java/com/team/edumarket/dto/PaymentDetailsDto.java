package com.team.edumarket.dto;

public class PaymentDetailsDto {
    private String cardholderName;
    private String cardNumber;
    private String expiry;
    private String cvc;
    private String walletPhone;
    private String walletPin;
    private boolean simulateFailure;
    private String intentId;
    private String gatewayProvider;
    private String stripeSecretKey;
    private String sslStoreId;
    private String sslStorePasswd;

    public String getCardholderName() { return cardholderName; }
    public void setCardholderName(String cardholderName) { this.cardholderName = cardholderName; }
    public String getCardNumber() { return cardNumber; }
    public void setCardNumber(String cardNumber) { this.cardNumber = cardNumber; }
    public String getExpiry() { return expiry; }
    public void setExpiry(String expiry) { this.expiry = expiry; }
    public String getCvc() { return cvc; }
    public void setCvc(String cvc) { this.cvc = cvc; }
    public String getWalletPhone() { return walletPhone; }
    public void setWalletPhone(String walletPhone) { this.walletPhone = walletPhone; }
    public String getWalletPin() { return walletPin; }
    public void setWalletPin(String walletPin) { this.walletPin = walletPin; }
    public boolean isSimulateFailure() { return simulateFailure; }
    public void setSimulateFailure(boolean simulateFailure) { this.simulateFailure = simulateFailure; }
    public String getIntentId() { return intentId; }
    public void setIntentId(String intentId) { this.intentId = intentId; }
    public String getGatewayProvider() { return gatewayProvider; }
    public void setGatewayProvider(String gatewayProvider) { this.gatewayProvider = gatewayProvider; }
    public String getStripeSecretKey() { return stripeSecretKey; }
    public void setStripeSecretKey(String stripeSecretKey) { this.stripeSecretKey = stripeSecretKey; }
    public String getSslStoreId() { return sslStoreId; }
    public void setSslStoreId(String sslStoreId) { this.sslStoreId = sslStoreId; }
    public String getSslStorePasswd() { return sslStorePasswd; }
    public void setSslStorePasswd(String sslStorePasswd) { this.sslStorePasswd = sslStorePasswd; }
}
