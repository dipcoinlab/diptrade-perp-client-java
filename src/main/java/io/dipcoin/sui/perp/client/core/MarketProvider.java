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

package io.dipcoin.sui.perp.client.core;

import io.dipcoin.sui.perp.exception.PerpHttpException;
import io.dipcoin.sui.perp.model.response.TradingPairResponse;

import java.util.List;
import java.util.function.Supplier;

/**
 * @author : Same
 * @datetime : 2025/10/24 13:29
 * @Description : market provider
 */
public interface MarketProvider {

    /**
     * get trading pairs by symbol
     * @param symbol
     * @return
     */
    TradingPairResponse getTradingPair(String symbol);

    /** Resolve both the ID and the epoch from one fresh response, even if the ID is cached. */
    static TradingPairResponse lookup(String symbol, Supplier<List<TradingPairResponse>> fetchPairs) {
        if (symbol == null || symbol.isBlank()) {
            throw new IllegalArgumentException("symbol is required");
        }
        List<TradingPairResponse> pairs = fetchPairs.get();
        if (pairs == null) {
            throw new PerpHttpException("Missing trading pair data");
        }
        return pairs.stream()
                .filter(pair -> symbol.equals(pair.getSymbol()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown trading pair: " + symbol));
    }
}
