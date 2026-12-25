package io.dipcoin.sui.perp.model.request;

import java.math.BigInteger;

/** Fields shared by placeorder and plancloseorder when building the signed order. */
public interface OrderSigningRequest {

    int DEFAULT_PAYLOAD_VERSION = 3;

    String getMarket();

    long getMarketEpoch();

    int getPayloadVersion();

    String getCreator();

    String getSide();

    BigInteger getLeverage();
}
