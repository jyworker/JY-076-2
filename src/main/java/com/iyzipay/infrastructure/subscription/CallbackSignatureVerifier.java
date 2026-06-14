package com.iyzipay.infrastructure.subscription;

import com.iyzipay.HashValidator;
import com.iyzipay.ResponseSignatureGenerator;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.xml.bind.DatatypeConverter;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class CallbackSignatureVerifier implements ResponseSignatureGenerator {

    private static final String HMAC_SHA_256 = "HmacSHA256";
    private static final String SIGNATURE_HEADER = "iyzi-signature";
    private static final String SIGNATURE_VERSION = "v2";

    private final String secretKey;

    public CallbackSignatureVerifier(String secretKey) {
        this.secretKey = secretKey;
    }

    public boolean verifySignature(Map<String, String> headers, String body) {
        String signature = headers.get(SIGNATURE_HEADER);
        if (signature == null || signature.isEmpty()) {
            return false;
        }

        String calculatedSignature = generateSignature(headers, body);
        return HashValidator.hashValid(calculatedSignature, signature);
    }

    public boolean verifySignatureV2(Map<String, String> headers, String body, String path) {
        String signature = headers.get("x-iyzi-signature");
        if (signature == null || signature.isEmpty()) {
            return false;
        }

        String calculatedSignature = generateSignatureV2(path, headers, body);
        return HashValidator.hashValid(calculatedSignature, signature);
    }

    public String generateSignature(Map<String, String> headers, String body) {
        try {
            String dataToSign = buildSignatureData(headers, body);
            Mac mac = Mac.getInstance(HMAC_SHA_256);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA_256));
            return DatatypeConverter.printHexBinary(
                    mac.doFinal(dataToSign.getBytes(StandardCharsets.UTF_8))).toLowerCase();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new RuntimeException("Failed to generate signature", e);
        }
    }

    public String generateSignatureV2(String path, Map<String, String> headers, String body) {
        List<Object> params = new ArrayList<>();
        params.add(path);
        params.add(SIGNATURE_VERSION);

        Map<String, String> sortedHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        sortedHeaders.putAll(headers);

        for (Map.Entry<String, String> entry : sortedHeaders.entrySet()) {
            String key = entry.getKey().toLowerCase();
            if (key.startsWith("x-iyzi-") && !key.equals("x-iyzi-signature")) {
                params.add(entry.getValue());
            }
        }

        params.add(body);

        try {
            String dataToSign = appendSignatureParams(params);
            Mac mac = Mac.getInstance(HMAC_SHA_256);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA_256));
            return DatatypeConverter.printHexBinary(
                    mac.doFinal(dataToSign.getBytes(StandardCharsets.UTF_8))).toLowerCase();
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new RuntimeException("Failed to generate signature v2", e);
        }
    }

    public boolean verifyEventSignature(String eventType, String eventData,
                                        String timestamp, String nonce, String signature) {
        String dataToSign = eventType + "|" + eventData + "|" + timestamp + "|" + nonce;

        try {
            Mac mac = Mac.getInstance(HMAC_SHA_256);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA_256));
            String calculated = DatatypeConverter.printHexBinary(
                    mac.doFinal(dataToSign.getBytes(StandardCharsets.UTF_8))).toLowerCase();
            return HashValidator.hashValid(calculated, signature);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new RuntimeException("Failed to verify event signature", e);
        }
    }

    public boolean verifyWebhookSignature(String payload, String signatureHeader, String timestampHeader) {
        if (timestampHeader == null || signatureHeader == null) {
            return false;
        }

        long timestamp = Long.parseLong(timestampHeader);
        long currentTime = System.currentTimeMillis() / 1000;

        if (Math.abs(currentTime - timestamp) > 300) {
            return false;
        }

        String dataToSign = timestamp + "." + payload;

        try {
            Mac mac = Mac.getInstance(HMAC_SHA_256);
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), HMAC_SHA_256));
            String calculated = DatatypeConverter.printHexBinary(
                    mac.doFinal(dataToSign.getBytes(StandardCharsets.UTF_8))).toLowerCase();
            return HashValidator.hashValid(calculated, signatureHeader);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new RuntimeException("Failed to verify webhook signature", e);
        }
    }

    private String buildSignatureData(Map<String, String> headers, String body) {
        StringBuilder sb = new StringBuilder();
        Map<String, String> sortedHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        sortedHeaders.putAll(headers);

        for (Map.Entry<String, String> entry : sortedHeaders.entrySet()) {
            String key = entry.getKey().toLowerCase();
            if (key.startsWith("iyzi-") && !key.equals("iyzi-signature")) {
                if (sb.length() > 0) {
                    sb.append("&");
                }
                sb.append(entry.getKey()).append("=").append(entry.getValue());
            }
        }

        if (body != null && !body.isEmpty()) {
            if (sb.length() > 0) {
                sb.append("&");
            }
            sb.append(body);
        }

        return sb.toString();
    }
}
