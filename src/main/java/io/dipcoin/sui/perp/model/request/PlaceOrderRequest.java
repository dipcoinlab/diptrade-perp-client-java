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

package io.dipcoin.sui.perp.model.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.dipcoin.sui.perp.model.response.TradingPairResponse;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigInteger;

/**
 * @author : Same
 * @datetime : 2025/10/23 09:51
 * @Description : PlaceOrder request
 */
@Accessors(chain = true)
@Data
public class PlaceOrderRequest implements OrderSigningRequest {

    /**
     * trading pair
     */
    private String symbol;

    /** Perpetual ID used only for signing. The API resolves it from the symbol. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String market;

    /** Applies to the parent order and each attached TP/SL signature. */
    private int payloadVersion = DEFAULT_PAYLOAD_VERSION;

    /** Current market epoch from the trading pair. Zero before the first rebase. */
    private long marketEpoch;

    /** Bind the symbol, perpetual ID and epoch from the same snapshot before signing. */
    public PlaceOrderRequest withTradingPair(TradingPairResponse pair) {
        return setSymbol(pair.getSymbol()).setMarket(pair.getPerpId()).setMarketEpoch(pair.getMarketEpoch());
    }

    /**
     * price
     */
    private BigInteger price;

    /**
     * quantity
     */
    private BigInteger quantity;

    /**
     * trade direction: BUY / SELL
     * @see io.dipcoin.sui.perp.enums.OrderSide
     */
    private String side;

    /**
     * order types: LIMIT, MARKET
     * @see io.dipcoin.sui.perp.enums.OrderType
     */
    private String orderType;

    /**
     * leverage multiplier
     */
    private BigInteger leverage;

    /**
     * whether to reduce position only
     */
    private Boolean reduceOnly = false;

    /**
     * signature salt
     */
    private String salt;

    /**
     * order belongs to the master account
     */
    private String creator;

    /**
     * client ID
     */
    private String clientId = "";

    /**
     * order signature
     */
    private String orderSignature;

    /**
     * mark price triggered by oracle
     */
    private String triggerWay = "oracle";

    // ==================== tp/sl parameters ====================

    // -------------------- take profit --------------------

    /**
     * order types: Planned Limit (LIMIT), Planned Market (MARKET)
     */
    private String tpOrderType;

    /**
     * trigger price
     */
    private BigInteger tpTriggerPrice;

    /**
     * order price
     */
    private BigInteger tpOrderPrice;

    /**
     * signature salt
     */
    private String tpSalt;

    /**
     * order signature
     */
    private String tpOrderSignature;

    // -------------------- stop loss --------------------

    /**
     * order types: Planned Limit (LIMIT), Planned Market (MARKET)
     */
    private String slOrderType;

    /**
     * trigger price
     */
    private BigInteger slTriggerPrice;

    /**
     * order price
     */
    private BigInteger slOrderPrice;

    /**
     * signature salt
     */
    private String slSalt;

    /**
     * order signature
     */
    private String slOrderSignature;

}
