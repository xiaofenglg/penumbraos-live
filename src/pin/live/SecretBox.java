package pin.live;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class SecretBox {
    private static final byte[] AAD="pin.live.openai.v1".getBytes(StandardCharsets.US_ASCII);
    static byte[] encode(CharSequence text)throws IOException {
        if(text.length()<20 || text.length()>512)throw new IOException();
        byte[] value=new byte[text.length()];
        for(int i=0;i<value.length;i++){
            char c=text.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='z'||c>='A'&&c<='Z'||c=='_'||c=='-')){
                Arrays.fill(value,(byte)0);
                throw new IOException();
            }
            value[i]=(byte)c;
        }
        if(value[0]!='s'||value[1]!='k'||value[2]!='-'){
            Arrays.fill(value,(byte)0);
            throw new IOException();
        }
        return value;
    }
    static byte[] seal(SecretKey key,byte[] plain)throws GeneralSecurityException {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key);
        cipher.updateAAD(AAD);
        byte[] iv=cipher.getIV();
        if(iv.length!=12)throw new GeneralSecurityException();
        byte[] ciphertext=cipher.doFinal(plain);
        byte[] record=Arrays.copyOf(iv,iv.length+ciphertext.length);
        System.arraycopy(ciphertext,0,record,iv.length,ciphertext.length);
        return record;
    }
    static byte[] open(SecretKey key,byte[] record)throws GeneralSecurityException {
        if(record.length<48||record.length>540)throw new GeneralSecurityException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,record,0,12));
        cipher.updateAAD(AAD);
        return cipher.doFinal(record,12,record.length-12);
    }
}
