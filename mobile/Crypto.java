package app.duemate.local;

import java.nio.charset.StandardCharsets;
import javax.crypto.Cipher;

final class Crypto {
    static String open(Cipher cipher,byte[] msg) throws Exception {
        cipher.updateAAD("DueMate/1".getBytes(StandardCharsets.US_ASCII));
        return new String(cipher.doFinal(msg,12,msg.length-12), StandardCharsets.UTF_8);
    }
}
