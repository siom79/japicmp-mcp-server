package com.github.siom79.japicmp.mcp.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClientKeyTest {

    @Test
    void countsIpv4AddressesSeparately() {
        assertThat(ClientKey.of("192.0.2.1")).isEqualTo("192.0.2.1");
        assertThat(ClientKey.of("192.0.2.2")).isNotEqualTo(ClientKey.of("192.0.2.1"));
    }

    @Test
    void countsIpv6AddressesPerSlash64Network() {
        assertThat(ClientKey.of("2001:db8:1:2:aaaa:bbbb:cccc:dddd"))
                .isEqualTo(ClientKey.of("2001:db8:1:2::1"))
                .isEqualTo("2001:db8:1:2:0:0:0:0/64");
        assertThat(ClientKey.of("2001:db8:1:3::1")).isNotEqualTo(ClientKey.of("2001:db8:1:2::1"));
    }

    @Test
    void countsIpv4MappedIpv6AddressAsIpv4Address() {
        assertThat(ClientKey.of("::ffff:192.0.2.1")).isEqualTo("192.0.2.1");
    }

    @Test
    void keepsValuesThatAreNoAddressLiteral() {
        assertThat(ClientKey.of("unknown")).isEqualTo("unknown");
    }
}
