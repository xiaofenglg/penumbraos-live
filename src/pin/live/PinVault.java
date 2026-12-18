package pin.live;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.UserManager;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.security.*;
import java.util.Arrays;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** App-private storage only. No external storage or system data fallback. */
public final class PinVault {
    private static final String ALIAS="pin.live.openai.v1";
    private final Context app;
    private final AtomicFile record;
    public PinVault(Context context){
        app=context.getApplicationContext();
        File dir=app.getNoBackupFilesDir();
        if(dir==null)throw new IllegalStateException("Private storage unavailable");
        record=new AtomicFile(new File(dir,"live.enc"));
    }
    public boolean present(){return record.getBaseFile().isFile();}
    private KeyStore store()throws GeneralSecurityException,IOException{
        if(!app.getSystemService(UserManager.class).isUserUnlocked()
            || app.getSystemService(KeyguardManager.class).isKeyguardLocked())throw new IOException();
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        return ks;
    }
    public void save(CharSequence input)throws GeneralSecurityException,IOException{
        byte[] plain=SecretBox.encode(input);
        try{
            synchronized(PinVault.class){
                KeyStore ks=store();
                SecretKey key=(SecretKey)ks.getKey(ALIAS,null);
                if(key==null){
                    KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
                    generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                        .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true).build());
                    key=generator.generateKey();
                }
                byte[] encrypted=SecretBox.seal(key,plain);
                FileOutputStream out=record.startWrite();
                try{out.write(encrypted);record.finishWrite(out);}
                catch(IOException|RuntimeException failure){record.failWrite(out);throw failure;}
                if(!Arrays.equals(record.readFully(),encrypted))throw new IOException();
            }
        }finally{Arrays.fill(plain,(byte)0);}
    }
    byte[] read()throws IOException{
        synchronized(PinVault.class){
            try{
                SecretKey key=(SecretKey)store().getKey(ALIAS,null);
                if(key==null)throw new IOException();
                return SecretBox.open(key,record.readFully());
            }catch(GeneralSecurityException failure){throw new IOException();}
        }
    }
    public void erase()throws GeneralSecurityException,IOException{
        synchronized(PinVault.class){
            KeyStore ks=store();
            ks.deleteEntry(ALIAS);
            record.delete();
            if(present() || ks.containsAlias(ALIAS))throw new IOException();
        }
    }
}
