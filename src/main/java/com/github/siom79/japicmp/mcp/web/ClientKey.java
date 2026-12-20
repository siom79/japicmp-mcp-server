package com.github.siom79.japicmp.mcp.web;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

/**
 * The key under which a client's requests are counted. An IPv6 client usually gets a whole /64 network from its
 * provider and could use a new address for every request, so IPv6 addresses are counted per /64 network.
 */
final class ClientKey {

    private static final int IPV6_NETWORK_PREFIX_BYTES = 8;

    private ClientKey() {
    }

    static String of(String remoteAddress) {
        try {
            InetAddress address = InetAddress.ofLiteral(remoteAddress);
            return address instanceof Inet6Address ipv6 ? networkOf(ipv6) : address.getHostAddress();
        } catch (IllegalArgumentException e) {
            return remoteAddress;
        }
    }

    private static String networkOf(Inet6Address address) {
        byte[] network = address.getAddress();
        Arrays.fill(network, IPV6_NETWORK_PREFIX_BYTES, network.length, (byte) 0);
        return toLiteral(network) + "/64";
    }

    private static String toLiteral(byte[] ipv6Address) {
        try {
            return InetAddress.getByAddress(ipv6Address).getHostAddress();
        } catch (UnknownHostException e) {
            throw new IllegalStateException("16 bytes are always a valid IPv6 address", e);
        }
    }
}
