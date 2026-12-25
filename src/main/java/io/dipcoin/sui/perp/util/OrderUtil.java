/*
 * Copyright 2025 Dipcoin LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");you may not use this file except in compliance with
 * the License.You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,software distributed under the License is distributed on
 * an "AS IS" BASIS,WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.See the License for the
 * specific language governing permissions and limitations under the License.
 */

package io.dipcoin.sui.perp.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dipcoin.sui.crypto.SuiKeyPair;
import io.dipcoin.sui.crypto.exceptions.SigningException;
import io.dipcoin.sui.crypto.signature.SignatureScheme;
import io.dipcoin.sui.perp.enums.OrderScheme;
import io.dipcoin.sui.perp.enums.OrderSide;
import io.dipcoin.sui.perp.enums.OrderType;
import io.dipcoin.sui.perp.enums.TpslTypeEnum;
import io.dipcoin.sui.perp.model.request.OrderSigningRequest;
import io.dipcoin.sui.perp.model.request.PlaceOrderRequest;
import io.dipcoin.sui.perp.model.request.TpslPlanOrderRequest;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.util.encoders.Base64;
import org.bouncycastle.util.encoders.Hex;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/**
 * @author : Same
 * @datetime : 2025/10/23 10:42
 * @Description : order util
 */
@Slf4j
public class OrderUtil {

    private static final RandomGenerator random = RandomGenerator.getDefault();
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final String CANCEL_KEY = "orderHashes";
    private static final int LEGACY_VERSION = 1;
    private static final int VERSION_3 = 3;
    private static final int VERSION_4 = 4;
    private static final String VERSIONED_ORDER_PREFIX = "{\n\"action\":\"PlaceOrder\",\n";
    private static final Pattern SUI_ADDRESS = Pattern.compile("[0-9a-f]{64}");

    /** Sign a parent order and any attached TP/SL legs, returning the populated request. */
    public static PlaceOrderRequest signOrder(PlaceOrderRequest request, SuiKeyPair<?> keyPair) {
        if (request.getQuantity() == null || request.getQuantity().signum() <= 0) {
            throw new IllegalArgumentException("Order quantity must be positive");
        }
        boolean tp = request.getTpTriggerPrice() != null;
        boolean sl = request.getSlTriggerPrice() != null;
        if ((tp || sl) && Boolean.TRUE.equals(request.getReduceOnly())) {
            throw new IllegalArgumentException("A reduce-only order cannot have attached TP/SL");
        }
        validateExecutionPrice(request.getOrderType(), request.getPrice());
        if (tp) {
            validateExecutionPrice(request.getTpOrderType(), request.getTpOrderPrice());
        }
        if (sl) {
            validateExecutionPrice(request.getSlOrderType(), request.getSlOrderPrice());
        }
        int version = request.getPayloadVersion();
        String parent = signOrderPayload(getSerializedOrder(request), keyPair, version);
        String takeProfit = tp ? signOrderPayload(getTpSerializedOrder(request), keyPair, version) : null;
        String stopLoss = sl ? signOrderPayload(getSlSerializedOrder(request), keyPair, version) : null;
        return request.setOrderSignature(parent).setTpOrderSignature(takeProfit).setSlOrderSignature(stopLoss);
    }

    /**
     * Sign the active legs of a standalone plancloseorder add/update. Cancellation signatures
     * for removed legs are supplied separately and are never replaced with PlaceOrder signatures.
     */
    public static TpslPlanOrderRequest signPlanCloseOrder(TpslPlanOrderRequest request, SuiKeyPair<?> keyPair) {
        boolean tp = request.getTpTriggerPrice() != null && !Boolean.TRUE.equals(request.getTpRemove());
        boolean sl = request.getSlTriggerPrice() != null && !Boolean.TRUE.equals(request.getSlRemove());
        if (!tp && !sl) {
            throw new IllegalArgumentException("A TP or SL trigger price is required to sign a plan");
        }
        if (tp) {
            validatePlanType(request.getTpTpslType(), request.getTpQuantity());
            validateExecutionPrice(request.getTpOrderType(), request.getTpOrderPrice());
        }
        if (sl) {
            validatePlanType(request.getSlTpslType(), request.getSlQuantity());
            validateExecutionPrice(request.getSlOrderType(), request.getSlOrderPrice());
        }
        if (tp && sl && !request.getTpQuantity().equals(request.getSlQuantity())) {
            throw new IllegalArgumentException("TP and SL in the same plan must have equal quantities");
        }
        int version = request.getPayloadVersion();
        String takeProfit = tp ? signOrderPayload(getTpSerializedOrder(request), keyPair, version) : null;
        String stopLoss = sl ? signOrderPayload(getSlSerializedOrder(request), keyPair, version) : null;
        return request.setTpOrderSignature(takeProfit).setSlOrderSignature(stopLoss);
    }

    private static void validatePlanType(String type, BigInteger quantity) {
        boolean normal = TpslTypeEnum.NORMAL.getTpslType().equals(type);
        if (!normal && !TpslTypeEnum.POSITION.getTpslType().equals(type)) {
            throw new IllegalArgumentException("Plan type must be normal or position");
        }
        if (quantity == null || quantity.signum() < 0 || (normal && quantity.signum() == 0)) {
            throw new IllegalArgumentException("Invalid quantity for " + type + " plan");
        }
    }

    private static void validateExecutionPrice(String type, BigInteger price) {
        boolean marketOrder = OrderType.MARKET.getCode().equals(type);
        if (!marketOrder && !OrderType.LIMIT.getCode().equals(type)) {
            throw new IllegalArgumentException("Order type must be MARKET or LIMIT");
        }
        if (price == null || price.signum() < 0 || (marketOrder && price.signum() != 0)) {
            throw new IllegalArgumentException("Invalid execution price for " + type + " order");
        }
    }

    /** Serialize the parent order. All amounts are already in base units. */
    public static String getSerializedOrder(PlaceOrderRequest request) {
        return serialize(request, isBuy(request), request.getReduceOnly(),
                request.getPrice(), request.getQuantity(), request.getSalt());
    }

    /** An attached take-profit closes the parent order, so its side is reversed. */
    public static String getTpSerializedOrder(PlaceOrderRequest request) {
        return serialize(request, !isBuy(request), true,
                request.getTpOrderPrice(), request.getQuantity(), request.getTpSalt());
    }

    /** An attached stop-loss closes the parent order, so its side is reversed. */
    public static String getSlSerializedOrder(PlaceOrderRequest request) {
        return serialize(request, !isBuy(request), true,
                request.getSlOrderPrice(), request.getQuantity(), request.getSlSalt());
    }

    /** Standalone plancloseorder TP uses the requested closing side and its own execution price. */
    public static String getTpSerializedOrder(TpslPlanOrderRequest request) {
        return serializePlan(request, request.getTpOrderPrice(),
                request.getTpQuantity(), request.getTpSalt(), request.getTpRemove());
    }

    /** Standalone plancloseorder SL uses the requested closing side and its own execution price. */
    public static String getSlSerializedOrder(TpslPlanOrderRequest request) {
        return serializePlan(request, request.getSlOrderPrice(),
                request.getSlQuantity(), request.getSlSalt(), request.getSlRemove());
    }

    private static String serializePlan(TpslPlanOrderRequest request, BigInteger price,
                                        BigInteger quantity, String salt, Boolean remove) {
        if (Boolean.TRUE.equals(remove)) {
            throw new IllegalArgumentException("Removing a plan requires a cancel signature");
        }
        if (price == null || quantity == null) {
            throw new IllegalArgumentException("Plan order price and quantity are required");
        }
        return serialize(request, isBuy(request), true, price, quantity, salt);
    }

    private static boolean isBuy(OrderSigningRequest request) {
        return OrderSide.fromCode(request.getSide()) == OrderSide.BUY;
    }

    private static String serialize(OrderSigningRequest request, boolean isBuy, boolean reduceOnly,
                                    BigInteger price, BigInteger quantity, String salt) {
        if (salt == null || salt.isBlank()) {
            throw new IllegalArgumentException("An order salt in decimal milliseconds is required");
        }
        if (request.getLeverage() == null || request.getLeverage().signum() < 0) {
            throw new IllegalArgumentException("A non-negative leverage value is required");
        }
        int flags = getOrderFlags(false, false, reduceOnly, isBuy, true);
        return getSerializedOrder(request.getMarket(), isBuy, reduceOnly, false, true, false,
                price, quantity, request.getLeverage(), BigInteger.valueOf(Long.parseLong(salt)),
                BigInteger.ZERO, request.getCreator(), flags, request.getPayloadVersion(), request.getMarketEpoch());
    }

    /** Preserve the original low-level v1 API for callers that sign legacy orders. */
    public static String getSerializedOrder(String market, boolean isLong, boolean reduceOnly,
                                            boolean postOnly, boolean orderbookOnly, boolean ioc,
                                            BigInteger price, BigInteger quantity, BigInteger leverage,
                                            BigInteger salt, BigInteger expiration, String creator, int orderFlags) {
        return getSerializedOrder(market, isLong, reduceOnly, postOnly, orderbookOnly, ioc,
                price, quantity, leverage, salt, expiration, creator, orderFlags, LEGACY_VERSION, 0L);
    }

    /**
     * Serialize the exact UTF-8 signing text used by trade-api OrderData and the Move contract.
     * The market is the perpetual object ID. Field order, quoted values and LF separators matter.
     */
    public static String getSerializedOrder(String market, boolean isLong, boolean reduceOnly,
                                            boolean postOnly, boolean orderbookOnly, boolean ioc,
                                            BigInteger price, BigInteger quantity, BigInteger leverage,
                                            BigInteger salt, BigInteger expiration, String creator, int orderFlags,
                                            int payloadVersion, long marketEpoch) {
        String domain = switch (payloadVersion) {
            case LEGACY_VERSION, VERSION_3 -> "dipcoin.io";
            case VERSION_4 -> "diptrade.com";
            default -> throw new IllegalArgumentException("Unsupported order payload version: " + payloadVersion);
        };
        if (marketEpoch < 0 || (payloadVersion == LEGACY_VERSION && marketEpoch != 0)) {
            throw new IllegalArgumentException("Invalid marketEpoch for order payload v" + payloadVersion);
        }
        if (market == null || market.isBlank() || creator == null || creator.isBlank()) {
            throw new IllegalArgumentException("Market ID and creator are required");
        }

        StringBuilder sb = new StringBuilder(payloadVersion >= VERSION_3 ? VERSIONED_ORDER_PREFIX : "{\n");
        sb.append("\"market\":\"").append(market).append("\",\n");
        if (payloadVersion >= VERSION_3) {
            sb.append("\"marketEpoch\":\"").append(marketEpoch).append("\",\n");
            creator = suiDisplayAddress(creator);
        }
        sb.append("\"creator\":\"").append(creator).append("\",\n");
        sb.append("\"isLong\":\"").append(isLong).append("\",\n");
        sb.append("\"reduceOnly\":\"").append(reduceOnly).append("\",\n");
        sb.append("\"postOnly\":\"").append(postOnly).append("\",\n");
        sb.append("\"orderbookOnly\":\"").append(orderbookOnly).append("\",\n");
        sb.append("\"ioc\":\"").append(ioc).append("\",\n");
        sb.append("\"quantity\":\"").append(quantity != null ? quantity.toString() : "0").append("\",\n");
        sb.append("\"price\":\"").append(price != null ? price.toString() : "0").append("\",\n");
        sb.append("\"leverage\":\"").append(leverage != null ? leverage.toString() : "0").append("\",\n");
        sb.append("\"expiration\":\"").append(expiration != null ? expiration.toString() : "0").append("\",\n");
        sb.append("\"salt\":\"").append(salt != null ? salt.toString() : "0").append("\",\n");
        sb.append("\"orderFlag\":\"").append(orderFlags).append("\",\n");
        sb.append("\"domain\":\"").append(domain).append("\"\n");
        sb.append("}");
        return sb.toString();
    }

    private static String suiDisplayAddress(String creator) {
        String address = creator.strip().toLowerCase(Locale.ROOT);
        if (address.startsWith("0x")) {
            address = address.substring(2);
        }
        if (address.length() == 63) {
            address = "0" + address;
        }
        if (!SUI_ADDRESS.matcher(address).matches()) {
            throw new IllegalArgumentException("creator must be a raw 32-byte Sui address");
        }
        return "Sui:0x" + address;
    }

    private static String signOrderPayload(String payload, SuiKeyPair<?> keyPair, int version) {
        return sign(payload, keyPair, true, version == LEGACY_VERSION ? "" : "-");
    }

    /**
     * serialize cancel order
     * @param orderHashes
     * @return
     */
    public static String getSerializedCancelOrder(List<String> orderHashes) {
        try {
            Map<String, List<String>> msg = new HashMap();
            msg.put(CANCEL_KEY, orderHashes);
            return objectMapper.writeValueAsString(msg);
        } catch (Exception e) {
            log.error("Failed to encode message", e);
            return "";
        }
    }

    /**
     * get order flag bits
     * 0th bit = ioc
     * 1st bit = postOnly
     * 2nd bit = reduceOnly
     * 3rd bit = isBuy
     * 4th bit = orderbookOnly
     */
    public static int getOrderFlags(boolean ioc, boolean postOnly, boolean reduceOnly, boolean isBuy, boolean orderbookOnly) {
        int flag = 0;
        if (ioc) flag += 1;
        if (postOnly) flag += 2;
        if (reduceOnly) flag += 4;
        if (isBuy) flag += 8;
        if (orderbookOnly) flag += 16;
        return flag;
    }

    /**
     * Support existing getSignature(getSerializedOrder(...), key) callers. Versioned PlaceOrder
     * text uses the same envelope as signOrder. Other messages keep the legacy personal signature.
     */
    public static String getSignature(String msg, SuiKeyPair<?> suiKeyPair) {
        if (msg.startsWith(VERSIONED_ORDER_PREFIX)) {
            return sign(msg, suiKeyPair, true, "-");
        }
        return sign(msg, suiKeyPair, false, "");
    }

    private static String sign(String message, SuiKeyPair<?> keyPair, boolean order, String separator) {
        SignatureScheme scheme = keyPair.signatureScheme();
        String type = switch (scheme) {
            case ED25519 -> OrderScheme.KP_ED25519.getType();
            case SECP256K1 -> OrderScheme.KP_SECP256.getType();
            default -> throw new IllegalArgumentException("Unsupported signature scheme: " + scheme);
        };
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        try {
            // Only Sui secp256k1 orders use raw order bytes in the trade API.
            byte[] signature = order && scheme == SignatureScheme.SECP256K1
                    ? keyPair.sign(bytes) : keyPair.signSignaturePersonalMessage(bytes);
            return Hex.toHexString(signature) + separator + type + separator
                    + Base64.toBase64String(keyPair.publicKeyBytes());
        } catch (IOException e) {
            throw new SigningException("Failed to generate signature", e);
        }
    }

    /**
     * get random salt
     * @return
     */
    public static byte[] getSalt() {
        long salt = System.currentTimeMillis() +
                getRandomInt(0, 1_000_000) +
                getRandomInt(0, 1_000_000) +
                getRandomInt(0, 1_000_000);
        return longToBytes(salt);
    }

    private static byte[] longToBytes(long value) {
        byte[] result = new byte[8];
        for (int i = 7; i >= 0; i--) {
            result[i] = (byte) (value & 0xFF);
            value >>= 8;
        }
        return result;
    }

    private static int getRandomInt(int min, int max) {
        return random.nextInt(min, max + 1);
    }
}
