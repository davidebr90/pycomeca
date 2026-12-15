package org.pycomeca.viplab;

import java.io.*;
import java.util.Arrays;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.JSONObject;

final class Connections {
    static final String API = "https://api.comelitgroup.com/";
    static byte[] read(InputStream raw, int limit) throws IOException {
        if (raw == null) throw new IOException();
        try (InputStream input=raw; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buf=new byte[4096];
            int n;
            while((n=input.read(buf))!=-1) {
                if(out.size()+n>limit) throw new IOException();
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }

    static String decrypt(byte[] data,char[] phrase) throws Exception {
        if (data.length>65536)throw new IOException();
        data=android.util.Base64.decode(data,android.util.Base64.URL_SAFE);
        if(data.length<48 || !new String(data,0,4,StandardCharsets.US_ASCII).equals("VPL1"))
            throw new IOException();
        PBEKeySpec spec=new PBEKeySpec(phrase,Arrays.copyOfRange(data,4,20),600000,256);
        byte[] key=null, plain=null;
        try {
            key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,data,20,12));
            cipher.updateAAD(data,0,4);
            plain=cipher.doFinal(data,32,data.length-32);
            return new String(plain,StandardCharsets.UTF_8);
        } finally {
            spec.clearPassword();
            if(key!=null) Arrays.fill(key,(byte)0);
            if(plain!=null) Arrays.fill(plain,(byte)0);
        }
    }
    static HttpsURLConnection connect(String target) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL(target).openConnection();
        c.setConnectTimeout(6500);
        c.setReadTimeout(9500);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept","application/json");
        return c;
    }
    static int ping() throws Exception {
        HttpsURLConnection c=connect(API);
        try {
            c.setRequestMethod("HEAD");
            return c.getResponseCode();
        } finally { c.disconnect(); }
    }
}
