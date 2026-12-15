package org.pycomeca.viplab;

import android.content.Context;
import android.test.InstrumentationTestCase;
import android.content.SharedPreferences;
import android.content.Intent;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import org.json.JSONObject;

public final class AccountVaultTest extends InstrumentationTestCase {
    public void testConsentRequiresAnExplicitChoice() throws Exception {
        Context app=getInstrumentation().getTargetContext();
        assertFalse(new AccountVault(app).exists());
        Intent launch=new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity=(MainActivity)getInstrumentation().startActivitySync(launch);
        try {
            assertFalse(activity.consumeEnrollment());
            assertFalse(activity.consumeConsent());
            java.lang.reflect.Field deadline=MainActivity.class.getDeclaredField("enrollmentUntil");
            java.lang.reflect.Field flag=MainActivity.class.getDeclaredField("enrollment");
            java.lang.reflect.Field auth=MainActivity.class.getDeclaredField("session");
            java.lang.reflect.Field expires=MainActivity.class.getDeclaredField("sessionExpiry");
            for(java.lang.reflect.Field f:new java.lang.reflect.Field[]{deadline,flag,auth,expires})f.setAccessible(true);
            auth.set(activity,"test");
            expires.setLong(activity,System.currentTimeMillis()+60000);
            java.util.concurrent.atomic.AtomicBoolean permit=(java.util.concurrent.atomic.AtomicBoolean)flag.get(activity);
            permit.set(true);
            assertFalse(activity.consumeEnrollment());
            deadline.setLong(activity,android.os.SystemClock.elapsedRealtime()+60000);
            permit.set(true);
            assertFalse(activity.consumeConsent());
            assertTrue(activity.consumeEnrollment());
            assertFalse(activity.consumeEnrollment());
        }finally{activity.finish();}
    }

    public void testRememberedLogin() throws Exception {
        Context app=getInstrumentation().getTargetContext();
        AccountVault vault=new AccountVault(app);
        assertFalse("Expected an empty test device",vault.exists());
        if(!Python.isStarted())Python.start(new AndroidPlatform(app));
        Python py=Python.getInstance();
        PyObject lab=py.getModule("lab");
        PyObject http=lab.get("p2p"),original=http.get("_post");
        Intent launch=new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity=null;
        try {
            // Replace the HTTP transport in this test process only. No account or network is needed.
            py.getBuiltins().callAttr("exec",
                "import json, lab\n"+
                "def fake_post(url, data, headers, timeout):\n"+
                " if url.endswith('/auth'):\n"+
                "  req=json.loads(data)\n"+
                "  assert req['username']=='test@example.invalid' and req['password']=='test-only'\n"+
                "  return json.dumps({'location':req['redirectUri']+'?code=fake&state='+req['state']})\n"+
                " if url.endswith('/token'): return json.dumps({'access_token':'fresh_fake'})\n"+
                " assert url.endswith('/jfs/lst')\n"+
                " entry={'tag':'VIP_CONNECTION','ownerUuid':'mock_device','metadata':{'model-id':'MSVF'}}\n"+
                " return json.dumps({'ccapi':{'endpoint':json.loads(data)['ccapi']['endpoint'],'body':{'entries':[entry]}}})\n"+
                "lab.p2p._post=fake_post",py.getModule("__main__").get("__dict__"));
            activity=(MainActivity)getInstrumentation().startActivitySync(launch);
            java.lang.reflect.Field profile=MainActivity.class.getDeclaredField("profile");
            java.lang.reflect.Field expiry=MainActivity.class.getDeclaredField("expiry");
            profile.setAccessible(true);expiry.setAccessible(true);
            long until=System.currentTimeMillis()+600000;
            expiry.setLong(activity,until);
            profile.set(activity,new JSONObject().put("v",1).put("device","mock_device")
                .put("expires",until/1000).put("oauth","old_fake").put("probe","mock_php")
                .put("host","192.168.10.1").put("door","DOOR001").put("relay",1)
                .put("vip","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa").toString());
            java.lang.reflect.Method method=MainActivity.class.getDeclaredMethod(
                "authenticate",String.class,String.class,boolean.class,JSONObject.class);
            method.setAccessible(true);
            method.invoke(activity,"test@example.invalid","test-only",true,null);
            assertTrue(vault.exists());
            assertFalse(vault.read().toString().contains("mock_php"));
            assertFalse(vault.read().toString().contains("fake"));
            activity.finish();
            getInstrumentation().waitForIdleSync();
            activity=(MainActivity)getInstrumentation().startActivitySync(launch);
            for(int i=0;i<100 && ((String)profile.get(activity)).isEmpty();i++)Thread.sleep(100);
            JSONObject restored=new JSONObject((String)profile.get(activity));
            assertEquals("fresh_fake",restored.getString("oauth"));
            assertEquals("",restored.getString("probe"));
            assertEquals("mock_device",restored.getString("device"));
        } finally {
            if(activity!=null)activity.finish();
            http.put("_post",original);
            vault.forget();
        }
    }

    public void testAccountLifecycle() throws Exception {
        Context app=getInstrumentation().getTargetContext();
        AccountVault vault=new AccountVault(app);
        assertFalse("Expected an empty test device",vault.exists());
        String fake="local-test-password";
        SharedPreferences prefs=app.getSharedPreferences("account",Context.MODE_PRIVATE);
        try{
            vault.save("test@example.invalid",fake,"MSVF_fake","binding-test");
            assertTrue(vault.exists());
            String first=prefs.getString("iv","");
            assertFalse(prefs.getAll().toString().contains(fake));
            assertEquals(fake,new AccountVault(app).read().getString("password"));
            vault.save("test@example.invalid",fake,"MSVF_fake","binding-test");
            assertFalse(first.equals(prefs.getString("iv","")));
            assertEquals("binding-test",new AccountVault(app).read().getString("binding"));
            prefs.edit().putString("iv",first).commit();
            try{vault.read();fail("Accepted a modified IV");}catch(java.security.GeneralSecurityException expected){}
        }finally{vault.forget();}
        assertFalse(vault.exists());
        assertTrue(prefs.getAll().isEmpty());
    }
}
