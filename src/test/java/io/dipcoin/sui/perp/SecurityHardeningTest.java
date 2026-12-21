package io.dipcoin.sui.perp;

import io.dipcoin.sui.perp.client.auth.AuthSession;
import io.dipcoin.sui.perp.client.core.AbstractHttpClient;
import io.dipcoin.sui.perp.config.PerpConfigs;
import io.dipcoin.sui.perp.enums.PerpNetwork;
import okhttp3.Interceptor;
import okhttp3.logging.HttpLoggingInterceptor;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityHardeningTest {

    @Test
    void debugHttpLoggingNeverUsesBodyLevel() {
        for (Interceptor interceptor : AbstractHttpClient.getOkHttpClientBuilder().interceptors()) {
            if (interceptor instanceof HttpLoggingInterceptor loggingInterceptor) {
                assertThat(loggingInterceptor.getLevel())
                        .isNotEqualTo(HttpLoggingInterceptor.Level.BODY);
            }
        }
    }

    @Test
    void authSessionToStringDoesNotExposeToken() {
        AuthSession authSession = new AuthSession("0xabc", "secret-token");

        assertThat(authSession.toString())
                .contains("0xabc")
                .doesNotContain("secret-token")
                .contains("<redacted>");
    }

    @Test
    void packageOverridePreservesTheSelectedNetworkDeployment() {
        String property = "dipcoin.perp.mainnet.package-id";
        String previous = System.getProperty(property);
        try {
            System.setProperty(property, "0x" + "a".repeat(64));
            assertThat(PerpNetwork.MAINNET.getConfig().packageId())
                    .isEqualTo("0x" + "a".repeat(64));
            assertThat(PerpNetwork.MAINNET.getConfig().suiRpc())
                    .isEqualTo(PerpConfigs.MAINNET_CONFIG.suiRpc());
        } finally {
            if (previous == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previous);
            }
        }
    }
}
