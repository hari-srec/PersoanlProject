package com.bakeflow.organization.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IpMaskingTest {

    @Test
    void masksIpv4To24AndIpv6To48AndNeverResolvesNames() {
        assertThat(IpMasking.mask("203.0.113.77")).isEqualTo("203.0.113.0/24");
        assertThat(IpMasking.mask("2001:db8:abcd:12::1")).isEqualTo("2001:db8:abcd:0:0:0:0:0/48");
        assertThat(IpMasking.mask("example.com")).isNull();
        assertThat(IpMasking.mask(null)).isNull();
        assertThat(IpMasking.mask("not an ip")).isNull();
    }
}
