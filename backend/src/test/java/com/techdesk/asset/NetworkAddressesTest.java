package com.techdesk.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.techdesk.common.BusinessRuleException;

class NetworkAddressesTest {

    @Test
    void macAddressesAreNormalisedToUppercaseWithColons() {
        assertThat(NetworkAddresses.normalizeMac("02-1a-2b-3c-4d-5e")).isEqualTo("02:1A:2B:3C:4D:5E");
        assertThat(NetworkAddresses.normalizeMac("021a2b3c4d5e")).isEqualTo("02:1A:2B:3C:4D:5E");
        assertThat(NetworkAddresses.normalizeMac(" 02:1A:2B:3C:4D:5E ")).isEqualTo("02:1A:2B:3C:4D:5E");
    }

    @Test
    void invalidMacAddressesAreRejected() {
        assertThatThrownBy(() -> NetworkAddresses.normalizeMac("02:1A:2B:3C:4D")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> NetworkAddresses.normalizeMac("02:1A-2B:3C:4D:5E")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> NetworkAddresses.normalizeMac("GG:1A:2B:3C:4D:5E")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void validIpAddressesAreAccepted() {
        assertThat(NetworkAddresses.normalizeIp(" 10.20.0.1 ")).isEqualTo("10.20.0.1");
        assertThat(NetworkAddresses.normalizeIp("192.168.255.255")).isEqualTo("192.168.255.255");
        assertThat(NetworkAddresses.normalizeIp("FD00::1")).isEqualTo("fd00:0:0:0:0:0:0:1");
    }

    @Test
    void invalidIpAddressesAreRejected() {
        assertThatThrownBy(() -> NetworkAddresses.normalizeIp("256.1.1.1")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> NetworkAddresses.normalizeIp("10.0.0")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> NetworkAddresses.normalizeIp("example.com")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> NetworkAddresses.normalizeIp("fd00:::1:::2")).isInstanceOf(BusinessRuleException.class);
    }
}
