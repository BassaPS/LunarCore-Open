package emu.lunarcore.server.game.crypto;

import java.security.SecureRandom;

/** One gateway key per server process, with a fresh independent seed per connection. */
public final class RuntimeTransportKeys {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Ec2b GATEWAY = Ec2b.random(RANDOM);

    private RuntimeTransportKeys() {
    }

    public static Ec2b gateway() {
        return GATEWAY;
    }

    public static SessionCipher newSessionCipher() {
        return new SessionCipher(GATEWAY, RANDOM.nextLong());
    }
}
