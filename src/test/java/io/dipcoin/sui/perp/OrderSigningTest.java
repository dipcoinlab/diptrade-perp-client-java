package io.dipcoin.sui.perp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dipcoin.sui.crypto.Ed25519KeyPair;
import io.dipcoin.sui.crypto.Secp256k1KeyPair;
import io.dipcoin.sui.crypto.SuiKeyPair;
import io.dipcoin.sui.perp.client.PerpMarketClient;
import io.dipcoin.sui.perp.client.PerpTradeClient;
import io.dipcoin.sui.perp.client.auth.AuthSession;
import io.dipcoin.sui.perp.enums.PerpNetwork;
import io.dipcoin.sui.perp.model.ApiResponse;
import io.dipcoin.sui.perp.model.request.PlaceOrderRequest;
import io.dipcoin.sui.perp.model.request.TpslPlanOrderRequest;
import io.dipcoin.sui.perp.model.response.TradingPairResponse;
import io.dipcoin.sui.perp.util.OrderUtil;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import static java.math.BigInteger.ZERO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class OrderSigningTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String MARKET = "0x" + "1".repeat(64);
    private static final String CREATOR = "0xe14e74fa6e90067fa82bdf0b2fd3faab6ec649bedb02b662aed5e5c37a8a662c";
    private static final BigInteger QUANTITY = new BigInteger("50000000000000000");
    private static final BigInteger LEVERAGE = new BigInteger("10000000000000000000");
    private static final BigInteger PRICE = new BigInteger("80000000000000000000000");
    private static final String SALT = "1796601600000";
    private static final String TP_SALT = "1796601600001";
    private static final String SL_SALT = "1796601600002";

    private static PlaceOrderRequest order() {
        return new PlaceOrderRequest().setSymbol("BTC-PERP").setMarket(MARKET).setMarketEpoch(7)
                .setCreator(CREATOR).setSide("BUY").setOrderType("LIMIT")
                .setQuantity(QUANTITY).setLeverage(LEVERAGE).setPrice(PRICE).setSalt(SALT);
    }

    private static TpslPlanOrderRequest plan() {
        return new TpslPlanOrderRequest().setSymbol("BTC-PERP").setMarket(MARKET).setMarketEpoch(7)
                .setCreator(CREATOR).setSide("SELL").setLeverage(LEVERAGE);
    }

    private static TpslPlanOrderRequest tp(TpslPlanOrderRequest request) {
        return request.setTpTpslType("normal").setTpOrderType("MARKET").setTpSalt(TP_SALT)
                .setTpQuantity(QUANTITY).setTpTriggerPrice(new BigInteger("85000000000000000000000"))
                .setTpOrderPrice(ZERO);
    }

    private static TpslPlanOrderRequest sl(TpslPlanOrderRequest request) {
        return request.setSlTpslType("normal").setSlOrderType("MARKET").setSlSalt(SL_SALT)
                .setSlQuantity(QUANTITY).setSlTriggerPrice(new BigInteger("75000000000000000000000"))
                .setSlOrderPrice(ZERO);
    }

    private static String orderHash(String payload) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(payload.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void matchesIndependentSdkHashesUsedByTradeApi() throws Exception {
        // perp-trade-api order-signatures/place-order-sdk.json, SDK 17ef476c.
        PlaceOrderRequest request = order().setTpOrderPrice(ZERO).setTpSalt(TP_SALT)
                .setSlOrderPrice(ZERO).setSlSalt(SL_SALT);
        TpslPlanOrderRequest close = tp(sl(plan()));
        assertThat(orderHash(OrderUtil.getSerializedOrder(request)))
                .isEqualTo("a57b780a81bce1a90e63e522695145eb77830fa79373c3c8ad2282e78ffe299b");
        assertThat(orderHash(OrderUtil.getTpSerializedOrder(request)))
                .isEqualTo("d2eeb44b467e38ccd51047cc72d33ea205465bda480c05dbe08ef7083648a588");
        assertThat(orderHash(OrderUtil.getSlSerializedOrder(request)))
                .isEqualTo("c7915b7a4174d11c430fd0bd28cfe7fd189b6721023c1074522fe029c6d5add9");
        assertThat(OrderUtil.getTpSerializedOrder(close)).isEqualTo(OrderUtil.getTpSerializedOrder(request));
        assertThat(OrderUtil.getSlSerializedOrder(close)).isEqualTo(OrderUtil.getSlSerializedOrder(request));

        request.setPayloadVersion(4);
        close.setPayloadVersion(4);
        assertThat(orderHash(OrderUtil.getSerializedOrder(request)))
                .isEqualTo("cf3647019c6ea245a9d061c61f39df56c8ae9e682f6b2879c125fc1e04bf9fa1");
        assertThat(orderHash(OrderUtil.getTpSerializedOrder(request)))
                .isEqualTo("9549fb0aa8d0d13527c1502aad70b5baa43d8d13a3ed9bcfc492bbbd0b0c4173");
        assertThat(orderHash(OrderUtil.getSlSerializedOrder(request)))
                .isEqualTo("f10b83afe22af3bb2675b695340ff7ab733003417530522ae33efded1f4094dc");
        assertThat(OrderUtil.getTpSerializedOrder(close)).isEqualTo(OrderUtil.getTpSerializedOrder(request));
        assertThat(OrderUtil.getSlSerializedOrder(close)).isEqualTo(OrderUtil.getSlSerializedOrder(request));
    }

    @Test
    void matchesPythonDefaultSignaturesWithSeparateCreatorAndSigner() {
        // Python SDK b465730 create_signed_order, set_take_profit_plan and set_stop_loss_plan.
        byte[] testSeed = new byte[32];
        for (int i = 0; i < testSeed.length; i++) {
            testSeed[i] = (byte) i;
        }
        Ed25519KeyPair signer = Ed25519KeyPair.decode(testSeed);
        TpslPlanOrderRequest close = OrderUtil.signPlanCloseOrder(tp(sl(plan())), signer);
        PlaceOrderRequest parent = OrderUtil.signOrder(order()
                .setTpOrderType("MARKET").setTpTriggerPrice(close.getTpTriggerPrice()).setTpOrderPrice(ZERO)
                .setTpSalt(TP_SALT).setSlOrderType("MARKET").setSlTriggerPrice(close.getSlTriggerPrice())
                .setSlOrderPrice(ZERO).setSlSalt(SL_SALT), signer);
        assertThat(parent.getPayloadVersion()).isEqualTo(3);
        assertThat(close.getPayloadVersion()).isEqualTo(3);
        String suffix = "-1-A6EHv/POEL4dcN0Y50vAmWfk1jCbpQ1fHdyGZBJVMbg=";
        assertThat(parent.getOrderSignature()).isEqualTo(
                "1cea0bfb9c2b81fc17f11f381cc07f8ee6574f2fc90f46982668ee8a95d928f3"
                + "057ee69a30ea61b60584b04379d3d71a4036cb07e0b8df0ef7b42b9d0f384604" + suffix);
        assertThat(close.getTpOrderSignature()).isEqualTo(
                "3eb1d94ccb3c3013826b601717fb67518c192bf46e970a61eefc44044948f484"
                + "5bda14e3ec112c56e4c983c9a48b1cbf1c63f463061354da6d3bee900d3e9300" + suffix);
        assertThat(close.getSlOrderSignature()).isEqualTo(
                "9a52a89d1370ce7a57fd08d0974dbba13f36b5ad383e1b3f94435a8932f9dacc"
                + "9fc86806d88d53955c37baa5f0d4060f352e30c27baa7759ecc252b2e42c320f" + suffix);
        assertThat(parent.getTpOrderSignature()).isEqualTo(close.getTpOrderSignature());
        assertThat(parent.getSlOrderSignature()).isEqualTo(close.getSlOrderSignature());
    }

    @Test
    void keepsLegacyPayloadAndCancelFormat() throws Exception {
        PlaceOrderRequest request = order().setPayloadVersion(1).setMarketEpoch(0);
        String legacy = OrderUtil.getSerializedOrder(request);
        assertThat(orderHash(legacy)).isEqualTo("504d24dcce83eb35f1b0ca106177acaf6db92fdd741428df0e7fe92e6c49df68");
        assertThat(legacy).isEqualTo(OrderUtil.getSerializedOrder(MARKET, true, false, false, true, false,
                PRICE, QUANTITY, LEVERAGE, new BigInteger(SALT), ZERO, CREATOR, 24));
        Ed25519KeyPair signer = Ed25519KeyPair.generate();
        assertThat(OrderUtil.signOrder(request, signer).getOrderSignature())
                .isEqualTo(OrderUtil.getSignature(legacy, signer)).doesNotContain("-");
        assertThat(OrderUtil.getSerializedCancelOrder(List.of("abc", "def")))
                .isEqualTo("{\"orderHashes\":[\"abc\",\"def\"]}");
    }

    @Test
    void standaloneBuySignsEachLegQuantityAndLimitPriceWithoutTriggerPrice() throws Exception {
        TpslPlanOrderRequest request = tp(sl(plan())).setSide("BUY").setPayloadVersion(4)
                .setSlOrderType("LIMIT").setSlOrderPrice(PRICE).setSlQuantity(QUANTITY.add(BigInteger.ONE));
        JsonNode stop = JSON.readTree(OrderUtil.getSlSerializedOrder(request));
        assertThat(stop.path("orderFlag").textValue()).isEqualTo("28");
        assertThat(stop.path("quantity").textValue()).isEqualTo(request.getSlQuantity().toString());
        assertThat(stop.path("price").textValue()).isEqualTo(PRICE.toString());
        assertThat(stop.path("salt").textValue()).isEqualTo(SL_SALT);
        assertThat(stop.path("domain").textValue()).isEqualTo("diptrade.com");
        assertThat(JSON.readTree(OrderUtil.getTpSerializedOrder(request)).path("quantity").textValue())
                .isEqualTo(QUANTITY.toString());
        request.setSlTriggerPrice(PRICE.add(BigInteger.ONE));
        assertThat(JSON.readTree(OrderUtil.getSlSerializedOrder(request))).isEqualTo(stop);
        assertThatIllegalArgumentException().isThrownBy(() ->
                OrderUtil.signPlanCloseOrder(request, Ed25519KeyPair.generate())).withMessageContaining("equal");
    }

    @Test
    void singleLegHttpBodiesContainOnlyThatLegAndRawCreator() {
        Ed25519KeyPair signer = Ed25519KeyPair.generate();
        for (String leg : List.of("tp", "sl")) {
            TpslPlanOrderRequest request = "tp".equals(leg) ? tp(plan()) : sl(plan());
            request.setPayloadVersion(4).setMarketEpoch(0L);
            JsonNode body = JSON.valueToTree(OrderUtil.signPlanCloseOrder(request, signer));
            assertThat(body.path("payloadVersion").intValue()).isEqualTo(4);
            assertThat(body.path("marketEpoch").isIntegralNumber()).isTrue();
            assertThat(body.path("marketEpoch").longValue()).isZero();
            assertThat(body.path("creator").textValue()).isEqualTo(CREATOR);
            assertThat(body.path(leg + "OrderPrice").isIntegralNumber()).isTrue();
            assertThat(body.path(leg + "OrderPrice").bigIntegerValue()).isZero();
            assertThat(body.path(leg + "TriggerWay").textValue()).isEqualTo("oracle");
            assertThat(body.path(leg + "OrderSignature").textValue()).contains("-1-");
            assertThat(body.fieldNames()).toIterable().containsExactlyInAnyOrder(
                    "symbol", "side", "leverage", "creator", "payloadVersion", "marketEpoch",
                    leg + "OrderType", leg + "TpslType", leg + "TriggerPrice", leg + "OrderPrice",
                    leg + "Quantity", leg + "TriggerWay", leg + "Salt", leg + "OrderSignature");
        }
    }

    @Test
    void planCloseOrderPostsSignedUpdateAndPreservesTheOtherLegCancellation() {
        Ed25519KeyPair signer = Ed25519KeyPair.generate();
        TpslPlanOrderRequest plan = sl(plan()).setPayloadVersion(4).setSlPlanId(22L)
                .setSlTpslType("position").setSlTriggerWay("oracle")
                .setTpPlanId(11L).setTpRemove(true).setTpCancelSignature("cancel-tp");
        AuthSession session = new AuthSession(signer.address(), "offline");
        PerpTradeClient client = new PerpTradeClient(PerpNetwork.TESTNET, session) {
            @Override
            public <T> T post(Object request, String url, AuthSession auth, TypeReference<T> type) {
                assertThat(url).endsWith("/perp-trade-api/plan/batch/plancloseorder");
                assertThat(auth).isSameAs(session);
                JsonNode body = JSON.valueToTree(request);
                assertThat(body.path("payloadVersion").intValue()).isEqualTo(4);
                assertThat(body.path("marketEpoch").longValue()).isEqualTo(7);
                assertThat(body.path("tpPlanId").longValue()).isEqualTo(11);
                assertThat(body.path("tpRemove").booleanValue()).isTrue();
                assertThat(body.path("tpCancelSignature").textValue()).isEqualTo("cancel-tp");
                assertThat(body.has("tpOrderSignature")).isFalse();
                assertThat(body.path("slPlanId").longValue()).isEqualTo(22);
                assertThat(body.path("slOrderSignature").textValue()).isEqualTo(plan.getSlOrderSignature());
                return JSON.convertValue(ApiResponse.success(), type);
            }
        };
        assertThat(client.planCloseOrder(OrderUtil.signPlanCloseOrder(plan, signer))).isNull();
        assertThat(plan.getSlOrderSignature()).contains("-1-");
    }

    @Test
    void invalidPlanDoesNotPartiallyReplaceSignatures() {
        Ed25519KeyPair signer = Ed25519KeyPair.generate();
        TpslPlanOrderRequest plan = tp(sl(plan())).setSlSalt(null);
        assertThatIllegalArgumentException().isThrownBy(() -> OrderUtil.signPlanCloseOrder(plan, signer));
        assertThat(plan.getTpOrderSignature()).isNull();
        assertThat(plan.getSlOrderSignature()).isNull();
        assertThatIllegalArgumentException().isThrownBy(() -> OrderUtil.signPlanCloseOrder(plan(), signer));
        assertThatIllegalArgumentException().isThrownBy(() ->
                OrderUtil.signPlanCloseOrder(tp(plan()).setTpQuantity(ZERO), signer));
        assertThatIllegalArgumentException().isThrownBy(() ->
                OrderUtil.signPlanCloseOrder(sl(plan()).setSlTpslType("unknown"), signer));
        assertThatIllegalArgumentException().isThrownBy(() ->
                OrderUtil.signOrder(order().setTpTriggerPrice(PRICE).setReduceOnly(true), signer));
        assertThatIllegalArgumentException().isThrownBy(() ->
                OrderUtil.signOrder(order().setOrderType("MARKET"), signer));
    }

    @Test
    void marketLookupBindsOneFreshSnapshotForEachOrder() throws Exception {
        TradingPairResponse initial = JSON.readValue("""
                {"symbol":"BTC-PERP","perpId":"%s","visible":true,"defaultLeverage":5}
                """.formatted(MARKET), TradingPairResponse.class);
        TradingPairResponse rebased = JSON.readValue("""
                {"symbol":"BTC-PERP","perpId":"%s","marketEpoch":4294967297,"marketSubtypeCode":"crypto"}
                """.formatted(MARKET), TradingPairResponse.class);
        PerpMarketClient client = new PerpMarketClient(PerpNetwork.TESTNET) {
            private int calls;
            @Override
            public List<TradingPairResponse> tradingPair() {
                return List.of(calls++ == 0 ? initial : rebased);
            }
        };
        PlaceOrderRequest parent = order().withTradingPair(client.getTradingPair("BTC-PERP"));
        assertThat(OrderUtil.getSerializedOrder(parent)).contains("\"marketEpoch\":\"0\"");
        TpslPlanOrderRequest close = tp(plan()).withTradingPair(client.getTradingPair("BTC-PERP"));
        assertThat(close.getMarketEpoch()).isEqualTo(4294967297L);
        assertThat(OrderUtil.getTpSerializedOrder(close)).contains("\"marketEpoch\":\"4294967297\"");
        assertThatIllegalArgumentException().isThrownBy(() -> client.getTradingPair("unknown"));
    }

    @Test
    void validatesVersionAndSignedEpochAndCanonicalizesOnlyTheSigningAddress() throws Exception {
        assertThatIllegalArgumentException().isThrownBy(() -> OrderUtil.getSerializedOrder(order().setPayloadVersion(5)));
        assertThatIllegalArgumentException().isThrownBy(() -> OrderUtil.getSerializedOrder(order().setPayloadVersion(1)));
        assertThatIllegalArgumentException().isThrownBy(() -> OrderUtil.getTpSerializedOrder(tp(plan()).setMarketEpoch(-1)));
        assertThatIllegalArgumentException().isThrownBy(() ->
                OrderUtil.signPlanCloseOrder(sl(plan()).setSlOrderPrice(PRICE), Ed25519KeyPair.generate()));
        assertThatIllegalArgumentException().isThrownBy(() -> OrderUtil.getTpSerializedOrder(tp(plan()).setTpRemove(true)));
        assertThatIllegalArgumentException().isThrownBy(() -> OrderUtil.getSerializedOrder(order().setSide("invalid")));
        PlaceOrderRequest request = order().setCreator(CREATOR.toUpperCase(Locale.ROOT));
        assertThat(OrderUtil.getSerializedOrder(request)).isEqualTo(OrderUtil.getSerializedOrder(order()));
        JsonNode body = JSON.valueToTree(request);
        assertThat(body.path("creator").textValue()).isEqualTo(request.getCreator());
        assertThat(body.path("payloadVersion").intValue()).isEqualTo(3);
        assertThat(body.path("marketEpoch").longValue()).isEqualTo(7);
        assertThat(body.has("market")).isFalse();
    }

    @Test
    void secp256k1SignsTheRawOrderBytes() {
        Secp256k1KeyPair signer = Secp256k1KeyPair.generate();
        PlaceOrderRequest request = OrderUtil.signOrder(order().setPayloadVersion(4), signer);
        byte[] bytes = OrderUtil.getSerializedOrder(request).getBytes(StandardCharsets.UTF_8);
        assertThat(request.getOrderSignature()).isEqualTo(HexFormat.of().formatHex(signer.sign(bytes))
                + "-0-" + Base64.getEncoder().encodeToString(signer.publicKeyBytes()));
    }

    @Test
    void twoStepSigningMatchesNewHelpersButLoginAndCancelKeepPersonalSignatures() throws Exception {
        for (SuiKeyPair<?> signer : List.of(Ed25519KeyPair.generate(), Secp256k1KeyPair.generate())) {
            for (int version : List.of(3, 4)) {
                PlaceOrderRequest request = OrderUtil.signOrder(order().setPayloadVersion(version), signer);
                TpslPlanOrderRequest close = OrderUtil.signPlanCloseOrder(sl(plan()).setPayloadVersion(version), signer);
                assertThat(OrderUtil.getSignature(OrderUtil.getSerializedOrder(request), signer))
                        .isEqualTo(request.getOrderSignature());
                assertThat(OrderUtil.getSignature(OrderUtil.getSlSerializedOrder(close), signer))
                        .isEqualTo(close.getSlOrderSignature());
            }
            String scheme = signer instanceof Ed25519KeyPair ? "1" : "0";
            for (String message : List.of("{\"onboardingUrl\":\"dipcoin.io\"}",
                    OrderUtil.getSerializedCancelOrder(List.of("hash")))) {
                byte[] bytes = signer.signSignaturePersonalMessage(message.getBytes(StandardCharsets.UTF_8));
                assertThat(OrderUtil.getSignature(message, signer)).isEqualTo(HexFormat.of().formatHex(bytes)
                        + scheme + Base64.getEncoder().encodeToString(signer.publicKeyBytes()));
            }
        }
    }

    @Test
    void externalSignerCanReadSigningInputsWithoutSendingTheMarketInTheHttpBody() throws Exception {
        String input = """
                {"market":"%s","marketEpoch":7,"payloadVersion":4,"creator":"%s","side":"SELL",
                 "leverage":%s,"tpOrderPrice":0,"tpQuantity":%s,"tpSalt":"%s"}
                """.formatted(MARKET, CREATOR, LEVERAGE, QUANTITY, TP_SALT);
        TpslPlanOrderRequest close = JSON.readValue(input, TpslPlanOrderRequest.class);
        assertThat(OrderUtil.getTpSerializedOrder(close))
                .isEqualTo(OrderUtil.getTpSerializedOrder(tp(plan()).setPayloadVersion(4)));
        assertThat(JSON.valueToTree(close).has("market")).isFalse();
    }
}
