package com.observe.server;

import lombok.extern.slf4j.Slf4j;

import java.net.InetAddress;
import java.net.UnknownHostException;

@Slf4j
public record ServerArgs(String host, int port) {

    private static final int DEFAULT_PORT = 8080;
    private static final String DEFAULT_HOST = "127.0.0.1";

    public static ServerArgs parse(String[] args) {
        return new ServerArgs(resolveHost(args), resolvePort(args));
    }

    private static int resolvePort(String[] args) {
        if (args.length == 0) return DEFAULT_PORT;
        try {
            int port = Integer.parseInt(args[0]);
            if (port < 1 || port > 65535) throw new NumberFormatException();
            return port;
        } catch (NumberFormatException e) {
            log.error("Not a valid port: {}", args[0]);
            System.exit(2);
            return DEFAULT_PORT;
        }
    }

    private static String resolveHost(String[] args) {
        if (args.length < 2 || args[1] == null || args[1].isBlank()) {
            return DEFAULT_HOST;
        }

        String host = args[1].trim();

        try {
            return InetAddress.getByName(host).getHostAddress();
        } catch (UnknownHostException e) {
            log.error("Not a valid host: {}", host);
            System.exit(2);
            throw new IllegalStateException("Unreachable");
        }
    }
}