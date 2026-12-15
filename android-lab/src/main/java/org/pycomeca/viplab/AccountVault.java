package org.pycomeca.viplab;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** One authenticated account and its optional monitor binding, private to this installation. */
final class AccountVault {
    private static final String ALIAS="viplab.account.v1", STORE="AndroidKeyStore";
    private final SharedPreferences prefs;

    AccountVault(Context context) {
        prefs=context.getSharedPreferences("account", Context.MODE_PRIVATE);
    }
    boolean exists(){return prefs.contains("blob");}

    private KeyStore store() throws Exception {
        KeyStore store=KeyStore.getInstance(STORE);
        store.load(null);
        return store;
    }
    private SecretKey key(boolean create) throws Exception {
        KeyStore store=store();
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        if(!create)throw new IOException();
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,STORE);
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    void save(String email,String password,String device,String binding) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key(true));
        byte[] bytes=new JSONObject().put("email",email).put("password",password)
            .put("device",device).put("binding",binding).toString().getBytes(StandardCharsets.UTF_8);
        try {
            String iv=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP);
            String blob=Base64.encodeToString(cipher.doFinal(bytes),Base64.NO_WRAP);
            if(!prefs.edit().putString("iv",iv).putString("blob",blob).commit())throw new IOException();
        } finally {Arrays.fill(bytes,(byte)0);}
    }
    JSONObject read() throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        byte[] iv=Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP);
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));
        byte[] bytes=cipher.doFinal(Base64.decode(prefs.getString("blob",""),Base64.NO_WRAP));
        try {return new JSONObject(new String(bytes,StandardCharsets.UTF_8));}
        finally {Arrays.fill(bytes,(byte)0);}
    }
    void forget() throws Exception {
        try {store().deleteEntry(ALIAS);}
        finally {if(!prefs.edit().clear().commit())throw new IOException();}
    }
}
