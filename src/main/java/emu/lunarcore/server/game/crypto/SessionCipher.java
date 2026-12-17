package emu.lunarcore.server.game.crypto;

import java.util.Objects;

/** Whole-KCP-message cipher with one explicit dispatch-to-session transition. */
public final class SessionCipher {
    private enum Phase { DISPATCH, SESSION }

    private final byte[] dispatchKey;
    private final byte[] sessionKey;
    private final long sessionSeed;
    private Phase phase = Phase.DISPATCH;
    private boolean tokenExchangeInProgress;

    public SessionCipher(Ec2b gateway, long sessionSeed) {
        this.dispatchKey = Objects.requireNonNull(gateway, "gateway").dispatchKey();
        this.sessionKey = Mt19937_64.sessionKey(sessionSeed);
        this.sessionSeed = sessionSeed;
    }

    public long sessionSeed() {
        return sessionSeed;
    }

    public synchronized boolean isSessionKeyActive() {
        return phase == Phase.SESSION;
    }

    public synchronized byte[] encryptCopy(byte[] message) {
        return transformCopy(message);
    }

    public synchronized byte[] decryptCopy(byte[] message) {
        return transformCopy(message);
    }

    /** Decrypt one complete message whose array is owned exclusively by the caller. */
    public synchronized void decryptOwnedMessage(byte[] ownedMessage) {
        Objects.requireNonNull(ownedMessage, "ownedMessage");
        Mt19937_64.xorMessage(ownedMessage, phase == Phase.DISPATCH ? dispatchKey : sessionKey);
    }

    private byte[] transformCopy(byte[] message) {
        byte[] result = Objects.requireNonNull(message, "message").clone();
        Mt19937_64.xorMessage(result, phase == Phase.DISPATCH ? dispatchKey : sessionKey);
        return result;
    }

    /**
     * Send the complete token response using the dispatch key, then activate the
     * session key. A failed send leaves dispatch active so the caller can retry.
     * Holding the monitor keeps other messages from crossing this boundary;
     * the callback can reentrantly call encryptCopy on this same instance.
     */
    public synchronized void completeTokenExchange(Runnable sendUnderDispatch) {
        if (phase != Phase.DISPATCH || tokenExchangeInProgress) {
            throw new IllegalStateException("Token exchange can complete only once under the dispatch key");
        }
        Objects.requireNonNull(sendUnderDispatch, "sendUnderDispatch");
        tokenExchangeInProgress = true;
        try {
            sendUnderDispatch.run();
            phase = Phase.SESSION;
        } finally {
            tokenExchangeInProgress = false;
        }
    }
}
