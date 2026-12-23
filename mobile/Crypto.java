package app.duemate.local;

import java.nio.charset.StandardCharsets;
import javax.crypto.Cipher;

final class Crypto {
    static String topic(byte[] key) throws Exception {
        javax.crypto.Mac mac=javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(key,"HmacSHA256"));
        byte[] digest=mac.doFinal("DueMate/relay/1".getBytes(StandardCharsets.US_ASCII));
        StringBuilder out=new StringBuilder("dm-");
        for(int i=0;i<20;i++)out.append(String.format(java.util.Locale.ROOT,"%02x",digest[i]&255));
        return out.toString();
    }
    static String unpack(Cipher cipher,byte[] msg) throws Exception {
        cipher.updateAAD("DueMate/relay-gzip/1".getBytes(StandardCharsets.US_ASCII));
        byte[] packed=cipher.doFinal(msg,12,msg.length-12);
        try(java.io.InputStream in=new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(packed));
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=in.read(buf))!=-1;){
                if(out.size()+n>2097152)throw new java.io.IOException();
                out.write(buf,0,n);
            }
            return out.toString("UTF-8");
        }
    }
    static String open(Cipher cipher,byte[] msg) throws Exception {
        cipher.updateAAD("DueMate/1".getBytes(StandardCharsets.US_ASCII));
        return new String(cipher.doFinal(msg,12,msg.length-12), StandardCharsets.UTF_8);
    }
}
