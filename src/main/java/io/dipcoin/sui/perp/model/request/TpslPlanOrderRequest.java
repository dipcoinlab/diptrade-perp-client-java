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

import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.dipcoin.sui.perp.model.response.TradingPairResponse;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigInteger;

/**
 * @author : Same
 * @datetime : 2025/11/25 16:52
 * @Description : TpslPlanOrder request
 */
@Accessors(chain = true)
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TpslPlanOrderRequest implements OrderSigningRequest {

    /**
     * trading pair
     */
    private String symbol;

    /** Perpetual ID used only for signing. The API resolves it from the symbol. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String market;

    /** Both legs in one plancloseorder request use the same payload version and epoch. */
    private int payloadVersion = DEFAULT_PAYLOAD_VERSION;

    private long marketEpoch;

    /** Bind the symbol, perpetual ID and epoch from the same snapshot before signing. */
    public TpslPlanOrderRequest withTradingPair(TradingPairResponse pair) {
        return setSymbol(pair.getSymbol()).setMarket(pair.getPerpId()).setMarketEpoch(pair.getMarketEpoch());
    }

    /**
     * Closing side. SELL closes a long position, BUY closes a short position.
     * @see io.dipcoin.sui.perp.enums.OrderSide
     */
    private String side;

    /**
     * leverage multiplier
     */
    private BigInteger leverage;

    /**
     * order belongs to the master account
     */
    private String creator;

    // -------------------- take profit --------------------

    /**
     * take-profit order ID to be modified
     */
    private Long tpPlanId;
        
    /**
     * order types: Planned Limit (LIMIT), Planned Market (MARKET)
     */
    private String tpOrderType;
        
    /**
     * take-profit/stop-loss types: normal (regular) or position (position-based)
     */
    private String tpTpslType;
        
    /**
     * trigger price
     */
    private BigInteger tpTriggerPrice;
        
    /**
     * order price
     */
    private BigInteger tpOrderPrice;
        
    /**
     * quantity: Required when tpslType = normal; when position is specified, pass the maximum allowed value for the trading pair's market/limit order
     */
    private BigInteger tpQuantity;
        
    /**
     * mark price triggered by oracle
     */
    private String tpTriggerWay = "oracle";

    @JsonGetter("tpTriggerWay")
    private String tpTriggerWayForRequest() {
        return tpTriggerPrice == null ? null : tpTriggerWay;
    }

    /**
     * signature salt
     */
    private String tpSalt;
        
    /**
     * order signature
     */
    private String tpOrderSignature;
        
    /**
     * cancel order signature
     */
    private String tpCancelSignature;
        
    /**
     * whether to cancel the take-profit order
     */
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private Boolean tpRemove = false;

    // -------------------- stop loss --------------------
        
    /**
     * stop-loss order ID to be modified
     */
    private Long slPlanId;
        
    /**
     * order types: Planned Limit (LIMIT), Planned Market (MARKET)
     */
    private String slOrderType;
        
    /**
     * take-profit/stop-loss types: normal (regular) or position (position-based)
     */
    private String slTpslType;
        
    /**
     * trigger price
     */
    private BigInteger slTriggerPrice;
        
    /**
     * order price
     */
    private BigInteger slOrderPrice;
        
    /**
     * quantity: Required when tpslType = normal; when position is specified, pass the maximum allowed value for the trading pair's market/limit order
     */
    private BigInteger slQuantity;
        
    /**
     * mark price triggered by oracle
     */
    private String slTriggerWay = "oracle";

    @JsonGetter("slTriggerWay")
    private String slTriggerWayForRequest() {
        return slTriggerPrice == null ? null : slTriggerWay;
    }

    /**
     * signature salt
     */
    private String slSalt;
        
    /**
     * order signature
     */
    private String slOrderSignature;
        
    /**
     * cancel order signature
     */
    private String slCancelSignature;
        
    /**
     * whether to cancel the stop-loss order
     */
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private Boolean slRemove = false;

}
