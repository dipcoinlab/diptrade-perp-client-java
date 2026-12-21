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

package io.dipcoin.sui.perp.config;

import io.dipcoin.sui.perp.enums.PerpNetwork;
import io.dipcoin.sui.perp.model.PerpConfig;
import io.dipcoin.sui.pyth.model.PythNetwork;

import java.util.Locale;

/**
 * @author : Same
 * @datetime : 2025/10/21 10:04
 * @Description : perp network configuration
 */
public class PerpConfigs {

    private PerpConfigs() {}

    public static final PerpConfig MAINNET_CONFIG = new PerpConfig(
            "https://fullnode.mainnet.sui.io:443",  // RPC node
            "https://gray-api.dipcoin.io/api",  // perp endpoint
            // Current mainnet deployment (v12). Override with
            // -Ddipcoin.perp.mainnet.package-id=<packageId> when a newer deployment is released.
            "0xf75a0a60bd14656fcdb01c0cb8ffead88153b9c917e272d27bd276b64ea7cd96", // packageId
            "0xdeff2ed27dfe5402e38d60b090a7dcf9b4842c16ec63e472119272173603dfd8", // protocolConfig
            "0xdba34672e30cb065b1f93e3ab55318768fd6fef66c15942c9f7cb846e2f900e7::usdc::USDC", // coinType
            "0x3cc2bfbe6b9dc346f3f27a47b4b0c9eaaf0143c0c704726a1513a1e8c5d9a4c1", // bank
            "0x3ad8c911dff3ee0aeeaf86f0c7e7a540a23743477e831d14f62b63e58fb8eb0d", // subAccounts
            "0x5dd7fa4c14b88167458df2ea281f4253213137ef4cd91d9b83fb56d0494f6741", // txIndexer
            PythNetwork.MAINNET
    );

    public static final PerpConfig TESTNET_CONFIG = new PerpConfig(
            "https://fullnode.testnet.sui.io:443",  // RPC node
            "https://demoapi.dipcoin.io/exchange/api",  // perp endpoint
            "0x0114b1d4656ac42a9523da1c7241f0291918f9517fd30f3e6e84b9fd5b3e3730", // packageId (v12)
            "0x05a630c36e8a6cb9ff99e2d2595e55ec70d002a8069a90c2d1bac0bfa12271fa", // protocolConfig
            "0x1f2788918b609959c9052a1f00c49765752acb24d99997a102903be7da18dd0d::coin::COIN", // coinType
            "0x16be93006a3ced6fa2dde428c9b8418b4986efd4abc6980d7f4367bbfd638353", // bank
            "0x62a28e07b1e3ddb2cb1108349761ec1cf096b0c3523863af3bfd4e36e14beb5b", // subAccounts
            "0xaed1352c3f6f2a44fd521350f53a98f675d4b07cc36916607eae24c2650a9cb9", // txIndexer
            PythNetwork.TESTNET
    );

    /**
     * Resolve a network configuration while preserving the original enum based API. A package
     * override lets applications move to a newly deployed compatible package without changing
     * source code or waiting for a client release.
     */
    public static PerpConfig forNetwork(PerpNetwork network) {
        if (network == null) {
            throw new IllegalArgumentException("network must not be null");
        }
        PerpConfig config = switch (network) {
            case MAINNET -> MAINNET_CONFIG;
            case TESTNET -> TESTNET_CONFIG;
        };
        String propertyName = "dipcoin.perp." + network.name().toLowerCase(Locale.ROOT) + ".package-id";
        String override = System.getProperty(propertyName);
        if (override == null || override.isBlank()) {
            String envName = "DIPCOIN_PERP_" + network.name() + "_PACKAGE_ID";
            override = System.getenv(envName);
        }
        if (override == null || override.isBlank()) {
            return config;
        }
        return withPackageId(config, override);
    }

    /**
     * Copy a deployment configuration with a different package ID. The remaining object IDs and
     * network endpoints stay together, which prevents callers from having to duplicate a full
     * deployment record just to follow a package upgrade.
     */
    public static PerpConfig withPackageId(PerpConfig config, String packageId) {
        if (config == null) {
            throw new IllegalArgumentException("config must not be null");
        }
        if (packageId == null || packageId.isBlank()) {
            throw new IllegalArgumentException("packageId must not be blank");
        }
        return new PerpConfig(
                config.suiRpc(),
                config.perpEndpoint(),
                packageId,
                config.protocolConfig(),
                config.coinType(),
                config.bank(),
                config.subAccounts(),
                config.txIndexer(),
                config.pythNetwork()
        );
    }

}
