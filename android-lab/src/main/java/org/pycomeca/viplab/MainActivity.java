package org.pycomeca.viplab;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.chaquo.python.*;
import com.chaquo.python.android.AndroidPlatform;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.charset.StandardCharsets;
import org.json.*;

public final class MainActivity extends Activity {
    private static final int PICK=20,SAVE=21;
    private static final String INK="#102E39", TEAL="#006D61", PAPER="#F1F5F5", MUTED="#4F676E", WHITE="#FFFFFF", MINT="#B5F8E3";
    private static final ExecutorService JOBS=Executors.newSingleThreadExecutor();
    private final AtomicBoolean consent=new AtomicBoolean();
    private final AtomicBoolean enrollment=new AtomicBoolean();
    private volatile long enrollmentUntil;
    private volatile boolean foreground=false;
    private volatile String profile="";
    private volatile String session="";
    private volatile long sessionExpiry;
    private volatile String doorLabel="";
    private boolean showChoices;
    private AccountVault vault;
    private boolean autoLogin=true;
    private volatile long expiry;
    private volatile long readyUntil,consentUntil;
    private boolean busy;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TextView net,status,detail,account,log,events;
    private Button start,login,pair,forget,load,lan,relay,open,save,share,clear;
    private ProgressBar spinner;
    private LinearLayout root;
    private String pending="";
    private final ArrayList<JSONObject> history=new ArrayList<>();
    private final StringBuilder display=new StringBuilder();
    private final Runnable expire=()->{if(!isFinishing()&&!isDestroyed())update();};
    private int d(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private int color(String c){return Color.parseColor(c);}
    private GradientDrawable shape(String c,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color(c));g.setCornerRadius(d(radius));return g;
    }
    private LinearLayout box(LinearLayout parent,boolean horizontal,String bg,int pad,int top){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        if(bg!=null)l.setBackground(shape(bg,18));
        l.setPadding(d(pad),d(pad),d(pad),d(pad));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=d(top);
        parent.addView(l,lp);return l;
    }
    private TextView label(LinearLayout parent,String text,int size,String c,boolean bold,int top){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color(c));
        t.setTypeface(Typeface.create("sans-serif"+(bold?"-medium":""),Typeface.NORMAL));
        t.setPadding(0,d(top),0,0); t.setLineSpacing(d(1),1);parent.addView(t);
        return t;
    }
    private Button button(LinearLayout parent,String text,String bg,String fg,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setPadding(d(8),d(9),d(8),d(9));b.setTextColor(color(fg));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x22000000),shape(bg,12),null));
        b.setMinHeight(d(48));b.setMinimumHeight(d(48));b.setStateListAnimator(null);
        b.setFilterTouchesWhenObscured(true);b.setOnClickListener(v->action.run());
        boolean row=parent.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(row?0:-1,-2,row?1:0);
        lp.topMargin=d(10);if(row&&parent.getChildCount()>0)lp.leftMargin=d(8);parent.addView(b,lp);
        return b;
    }
    private void enabled(Button b,boolean on){b.setEnabled(on);b.setAlpha(on?1f:.46f);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        vault=new AccountVault(this);
        getWindow().setStatusBarColor(color(INK));getWindow().setNavigationBarColor(color(INK));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(color(PAPER));
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(d(16),d(14),d(16),d(32));scroll.addView(root);setContentView(scroll);
        LinearLayout hero=box(root,false,INK,20,0);
        LinearLayout title=box(hero,true,null,0,0);
        ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.lab);title.addView(icon,d(36),d(36));
        TextView name=label(title," ViP Lab",25,WHITE,true,0);
        name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        net=label(title,"",12,MINT,true,0);
        spinner=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        spinner.setIndeterminate(true);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(color(MINT)));
        hero.addView(spinner,-1,d(6));
        status=label(hero,"Verifica la connessione",21,WHITE,true,13);
        detail=label(hero,"Il test di rete non aziona il portone.",14,"#D3E5E8",false,4);
        start=button(hero,"Esegui test di rete",MINT,INK,this::network);
        LinearLayout setup=box(root,false,WHITE,17,12);
        label(setup,"Impianto  ·  6741W",18,INK,true,0);
        account=label(setup,"",14,MUTED,false,4);
        login=button(setup,"Accedi con Comelit",TEAL,WHITE,this::signIn);
        pair=button(setup,"Collega con Comelit",TEAL,WHITE,this::listUsers);
        load=button(setup,"Importa profilo","#E0F2EF",TEAL,this::pick);
        forget=button(setup,"Dimentica account",PAPER,MUTED,this::forgetAccount);
        LinearLayout row=box(setup,true,null,0,0);
        lan=button(row,"Leggi in LAN","#E0F2EF",TEAL,()->session("lan"));
        relay=button(row,"Leggi via relay","#E0F2EF",TEAL,()->session("relay"));
        label(setup,"Il relay esclude la LAN.",13,MUTED,false,10);
        LinearLayout report=box(root,false,WHITE,17,12);
        events=label(report,"Registro",18,INK,true,0);
        log=label(report,"I risultati compariranno qui.",13,MUTED,false,8);
        log.setTypeface(Typeface.MONOSPACE);
        LinearLayout actions=box(report,true,null,0,1);
        save=button(actions,"Salva JSON",TEAL,WHITE,this::export);
        share=button(actions,"Condividi","#E0F2EF",TEAL,this::shareReport);
        clear=button(report,"Azzera registro",PAPER,MUTED,()->{
            history.clear();display.setLength(0);log.setText("Registro vuoto.");events.setText("Registro");update();
        });
        LinearLayout danger=box(root,false,"#FFF4E8",17,12);
        label(danger,"Serratura del monitor",18,"#703709",true,0);
        label(danger,"Prova reale. Richiede una lettura via relay riuscita negli ultimi 2 minuti e una conferma manuale.",14,"#734A27",false,6);
        open=button(danger,"Apri il portone…","#953D18",WHITE,this::confirm);
        label(root,"ViP Lab  0.3  /  Client sperimentale indipendente",12,MUTED,false,16);
        update();
    }
    private String transport(){
        ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        NetworkCapabilities n=cm.getNetworkCapabilities(cm.getActiveNetwork());
        if(n==null)return "Offline";
        if(n.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return "VPN";
        if(n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return "Wi-Fi";
        if(n.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))return "Mobile";
        return "Altra rete";
    }
    private boolean valid(){return !profile.isEmpty()&&System.currentTimeMillis()<expiry;}
    private void update(){
        handler.removeCallbacks(expire);
        net.setText(transport());
        if(!busy&&!valid()){profile="";readyUntil=0;}
        if(!busy&&sessionExpiry<=System.currentTimeMillis())session="";
        boolean has=valid(), signed=!session.isEmpty(), saved=vault.exists();
        account.setText(has?(signed?"Monitor associato":"Profilo importato")+" · sessione fino alle "+
            new java.text.SimpleDateFormat("HH:mm · dd/MM",Locale.ITALY).format(new Date(expiry)):
            signed?"Monitor trovato. Scegli il tuo utente ViP per collegare questo telefono senza file.":
            saved?"Account salvato sul telefono. Riconnettiti per aggiornare la sessione.":
            "Accedi con email e password. Puoi anche usare un profilo già esportato.");
        login.setText(saved?"Riconnetti account":has?"Accedi e associa":"Accedi con Comelit");
        login.setVisibility(signed&&!saved?View.GONE:View.VISIBLE);
        pair.setVisibility(signed&&!has?View.VISIBLE:View.GONE);
        enabled(pair,signed&&!has&&!busy);
        forget.setVisibility(saved||signed?View.VISIBLE:View.GONE);
        forget.setText(saved?"Dimentica account":"Esci dall’account");
        enabled(login,!busy);enabled(forget,!busy);
        load.setText(has?"Scollega profilo":"Importa profilo");
        enabled(load,!busy);enabled(start,!busy);
        for(Button b:new Button[]{lan,relay})enabled(b,has&&!busy);
        for(Button b:new Button[]{save,clear,share})enabled(b,!busy&&!history.isEmpty());
        long left=readyUntil-SystemClock.elapsedRealtime();
        enabled(open,!busy&&has&&left>0);
        spinner.setVisibility(busy?View.VISIBLE:View.GONE);
        if(!busy&&(has||signed))handler.postDelayed(expire,Math.max(100,Math.min(
            (signed?sessionExpiry:expiry)-System.currentTimeMillis(),left>0?left:60000)));
    }
    @Override public void onResume(){
        super.onResume();foreground=true;update();
        if(autoLogin||(!valid()&&session.isEmpty()&&!busy)){
            autoLogin=false;
            if(vault.exists()&&!busy)signIn();
        }
    }
    @Override public void onPause(){foreground=false;consent.set(false);enrollment.set(false);super.onPause();}
    @Override public void onDestroy(){
        handler.removeCallbacks(expire);profile="";session="";readyUntil=0;consent.set(false);super.onDestroy();
    }
    private void record(String message,long ms){
        if(isDestroyed())return;
        try{
            JSONObject e=new JSONObject();
            e.put("utc",java.time.Instant.now().toString());e.put("network",transport());
            e.put("result",message);if(ms>=0)e.put("elapsed_ms",ms);
            if(history.size()==100)history.remove(0);history.add(e);
        }catch(JSONException ignored){}
        String stamp=new java.text.SimpleDateFormat("HH:mm:ss",Locale.ITALY).format(new Date());
        display.insert(0,stamp+"  "+message+(ms>=0?"  ·  "+ms+" ms":"")+"\n");
        if(display.length()>2800)display.setLength(2800);
        log.setText(display.toString().trim());events.setText("Registro  ·  "+history.size());
    }
    public void note(String message,long duration){
        runOnUiThread(()->{record(message,duration);detail.setText(message);});
    }
    private interface Work {String run() throws Exception;}
    private void work(String title,Work task){
        if(busy||!foreground)return;
        busy=true;update();status.setText(title);detail.setText("Operazione in corso…");
        record(title,-1);
        JOBS.execute(()->{
            String result;
            try{result=task.run();}catch(Exception|LinkageError e){
                result="Operazione interrotta. Consulta il registro.";
            }
            final String last=result;
            runOnUiThread(()->{
                busy=false;if(isDestroyed())return;
                status.setText("Prova completata");detail.setText(last);record(last,-1);update();
                if(showChoices){showChoices=false;listUsers();}
            });
        });
    }
    private PyObject lab(){
        if(!Python.isStarted())Python.start(new AndroidPlatform(getApplicationContext()));
        return Python.getInstance().getModule("lab");
    }
    private void network(){
        work("Test di rete",()->{
            int ok=0;
            for(int i=0;i<2;i++){
                long begin=SystemClock.elapsedRealtime();
                String text=new String[]{"API Comelit","STUN UDP 3478"}[i];
                try{
                    if(i==1){lab().callAttr("binding");text+=" · risposta valida";ok++;}
                    else {
                        int code=Connections.ping();
                        if(i==0&&code>=200&&code<300){text+=" · HTTP "+code;ok++;}
                        else text+=code<0?" · risposta inattesa":" · HTTP "+code;
                    }
                }catch(Exception|LinkageError e){text+=" · "+(e instanceof java.net.SocketTimeoutException?"timeout":"verifica fallita");}
                note(text,SystemClock.elapsedRealtime()-begin);
            }
            return ok+" su 2 verifiche riuscite. Nessun comando inviato.";
        });
    }

    private void signIn(){
        if(vault.exists()){
            work("Accesso salvato",()->{
                JSONObject saved;
                try{saved=vault.read();}
                catch(Exception e){return "Archivio non leggibile. Dimentica l’account e accedi di nuovo.";}
                return authenticate(saved.getString("email"),saved.getString("password"),true,saved);
            });
            return;
        }
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);form.setPadding(d(20),d(4),d(20),d(4));
        EditText email=field(false),password=field(true);
        email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setHint("Email Comelit");password.setHint("Password Comelit");
        CheckBox remember=new CheckBox(this);
        remember.setText("Ricorda su questo telefono");remember.setSaveEnabled(false);
        form.addView(email);form.addView(password);form.addView(remember);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Accedi con Comelit")
            .setMessage("Il login va a Comelit. Se scegli Ricorda, email, password e associazione ViP saranno cifrate sul telefono.")
            .setView(form).setNegativeButton("Annulla",null)
            .setPositiveButton("Accedi",(dlg,id)->{
                String user=email.getText().toString().trim(),pass=password.getText().toString();
                boolean saveAccount=remember.isChecked();
                email.setText("");password.setText("");
                if(user.isEmpty()||pass.isEmpty()){toast("Inserisci email e password.");return;}
                work("Accesso Comelit",()->authenticate(user,pass,saveAccount,null));
            }).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
    private String authenticate(String email,String password,boolean remember,JSONObject saved) throws Exception {
        readyUntil=0;
        String current;
        try{current=lab().callAttr("account",email,password).toString();}
        catch(Exception e){return "Accesso non riuscito. Verifica rete, credenziali e presenza di un solo MSVF.";}
        JSONObject auth=new JSONObject(current);
        String device=auth.getString("device");
        String binding="",next="";
        if(saved!=null){
            if(!device.equals(saved.getString("device")))return "Monitor cambiato. Dimentica l’account prima di associarlo di nuovo.";
            binding=saved.getString("binding");
        }
        try{
            if(valid()&&session.isEmpty())binding=lab().callAttr("link",current,profile).toString();
            if(!binding.isEmpty())next=lab().callAttr("restore",current,binding).toString();
        }catch(Exception e){return "Associazione rifiutata. Verifica che il profilo corrisponda al monitor.";}
        if(remember&&(saved==null||!binding.equals(saved.getString("binding")))){
            try{vault.save(email,password,device,binding);}
            catch(Exception e){return "Salvataggio protetto non riuscito. Verifica l’archivio Android.";}
        }
        sessionExpiry=auth.getLong("expires")*1000;
        session=current;expiry=sessionExpiry;profile=next;
        showChoices=binding.isEmpty()&&saved==null;
        return binding.isEmpty()?"Accesso riuscito. Scegli Collega con Comelit.":
            "Account e monitor associati. Puoi leggere via relay.";
    }
    private void listUsers(){
        if(!foreground||isDestroyed()||busy||valid()||session.isEmpty())return;
        String current=session;
        work("Utenti ViP",()->{
            JSONArray users;
            try{users=new JSONArray(lab().callAttr("choices",current).toString());}
            catch(Exception e){return "Elenco non disponibile. Verifica la rete o riconnetti l’account.";}
            if(users.length()==0)return "Nessuna attivazione ViP disponibile. Verifica la configurazione sul monitor.";
            String[] labels=new String[users.length()];
            for(int i=0;i<users.length();i++){
                JSONObject u=users.getJSONObject(i);
                labels[i]=u.getBoolean("unique")?u.getString("name")+
                    (u.getBoolean("active")?" · già attivato":" · disponibile"):"Utente non distinguibile";
            }
            handler.post(()->{
                if(!foreground||isDestroyed()||!current.equals(session))return;
                AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Scegli il tuo utente ViP")
                    .setItems(labels,(dlg,i)->{
                        JSONObject u=users.optJSONObject(i);
                        if(u==null||!u.optBoolean("unique")){toast("Nome ambiguo. Usa un profilo verificato.");return;}
                        confirmUser(current,u);
                    }).setNegativeButton("Annulla",null).create();
                dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                dialog.show();
            });
            return "Seleziona solo il tuo utente. Nessuna modifica finora.";
        });
    }
    private void confirmUser(String current,JSONObject user){
        boolean used=user.optBoolean("active");
        String warning=used?"Questo utente risulta già attivato. Riattivarlo potrebbe disconnettere il telefono precedente. ":
                "Il monitor può registrare questo telefono. ";
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Collegare "+user.optString("name")+"?")
            .setMessage(warning+"Procedura sperimentale. Non apre la porta. "+
                (vault.exists()?"La nuova associazione sarà salvata sul telefono.":"Associazione solo in memoria. Abilita Ricorda al login per conservarla."))
            .setNegativeButton("Annulla",null)
            .setPositiveButton(used?"Riattiva il mio utente":"Collega",(d,id)->{
                if(busy||!foreground||valid()||!current.equals(session)||System.currentTimeMillis()>=sessionExpiry)return;
                enrollmentUntil=SystemClock.elapsedRealtime()+60000;
                enrollment.set(true);
                work("Collegamento ViP",()->enroll(current,user.optString("key")));
            }).create();
        dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setFilterTouchesWhenObscured(true);
    }
    public boolean consumeEnrollment(){
        return enrollment.getAndSet(false)&&foreground&&!valid()&&!session.isEmpty()&&
            SystemClock.elapsedRealtime()<enrollmentUntil&&System.currentTimeMillis()<sessionExpiry;
    }
    private String enroll(String current,String choice){
        readyUntil=0;
        try {
            JSONObject reply=new JSONObject(lab().callAttr("enroll",current,choice,this).toString());
            switch(reply.getString("status")){
                case "inventory": return "Dati ViP mancanti o cambiati. Nessuna attivazione inviata.";
                case "relay": return "Relay di attivazione non disponibile. Nessuna attivazione inviata.";
                case "cancelled": return "Conferma scaduta o app in pausa. Nessuna attivazione inviata.";
                case "refused": return "Il monitor non ha confermato l’attivazione. Controlla l’app ufficiale.";
                case "ok": break;
                default: return "Esito incerto. Controlla l’app ufficiale prima di riprovare.";
            }
            String binding=reply.getString("binding");
            String next=lab().callAttr("restore",current,binding).toString();
            if(!current.equals(session)||isDestroyed())return "Sessione interrotta. Verifica l’attivazione.";
            expiry=sessionExpiry;profile=next;
            if(vault.exists()){
                try {
                    JSONObject saved=vault.read();
                    if(!saved.getString("device").equals(new JSONObject(current).getString("device")))throw new IOException();
                    vault.save(saved.getString("email"),saved.getString("password"),saved.getString("device"),binding);
                }catch(Exception e){return "Monitor collegato solo in memoria. Salvataggio fallito.";}
            }
            return "Collegamento verificato. Ora puoi leggere via relay.";
        }catch(Exception e){return "Esito incerto. Verifica l’attivazione prima di riprovare.";}
        finally{enrollment.set(false);}
    }
    private void forgetAccount(){
        new AlertDialog.Builder(this).setTitle("Scollegare questo telefono?")
            .setMessage("Cancella il login e l’associazione da questa app. L’utente sul monitor rimane registrato.")
            .setNegativeButton("Annulla",null)
            .setPositiveButton("Scollega",(dlg,id)->work("Disconnessione",()->{
                session="";profile="";readyUntil=0;consent.set(false);
                try{vault.forget();return "Account e associazione rimossi dal telefono.";}
                catch(Exception e){return "Rimozione incompleta. Cancella i dati dell’app dalle impostazioni Android.";}
            })).show();
    }
    private void pick(){
        if(valid()){
            profile="";readyUntil=0;update();record("Profilo scollegato",-1);update();return;
        }
        new AlertDialog.Builder(this).setTitle("Importa profilo")
            .setItems(new String[]{"Apri file dal telefono","Incolla testo cifrato"},(d,i)->{
                if(i==0)pickFile();else unlock(null);
            }).setNegativeButton("Annulla",null).show();
    }
    private void pickFile(){
        try{ startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE),PICK); }catch(ActivityNotFoundException e){ toast("Gestore file assente"); }
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private EditText field(boolean password){
        EditText t=new EditText(this);t.setSingleLine(true);t.setSaveEnabled(false);
        t.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        t.setInputType(InputType.TYPE_CLASS_TEXT|(password?InputType.TYPE_TEXT_VARIATION_PASSWORD:
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS));
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});
        return t;
    }
    private void unlock(Uri uri){
        LinearLayout fields=new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(d(20),d(4),d(20),d(4));
        EditText cipher=field(true);
        if(uri==null){
            cipher.setHint("Testo cifrato del file");
            cipher.setFilters(new InputFilter[]{new InputFilter.LengthFilter(65536)});
            fields.addView(cipher);
        }
        EditText text=field(true);text.setHint("Frase di protezione");
        fields.addView(text);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Sblocca il profilo")
            .setMessage(!session.isEmpty()&&vault.exists()?
                "Inserisci la frase scelta sul PC. L’associazione ViP verrà salvata per gli accessi futuri.":
                "Inserisci la frase scelta sul PC. Il profilo resta in memoria durante questa sessione.")
            .setView(fields).setNegativeButton("Annulla",null)
            .setPositiveButton("Importa",(dialog,id)->{
                byte[] pasted=cipher.getText().toString().trim().getBytes(StandardCharsets.US_ASCII);
                cipher.setText("");
                char[] pw=new char[text.length()];text.getText().getChars(0,pw.length,pw,0);text.setText("");
                work("Importazione",()->{
                    try{
                        String clear=Connections.decrypt(uri==null?pasted:Connections.read(getContentResolver().openInputStream(uri),65536),pw);
                        JSONObject p=new JSONObject(clear).put("probe","");
                        clear=p.toString();
                        long expires=p.getLong("expires")*1000;
                        if(expires<=System.currentTimeMillis())return "Profilo scaduto. Creane uno nuovo sul PC.";
                        lab().callAttr("valid",clear);
                        if(!session.isEmpty()){
                            if(System.currentTimeMillis()>=sessionExpiry)return "Sessione scaduta. Accedi di nuovo.";
                            String binding;
                            try{binding=lab().callAttr("link",session,clear).toString();}
                            catch(Exception e){return "Il profilo non corrisponde al monitor di questo account.";}
                            JSONObject linked=new JSONObject(lab().callAttr("restore",session,binding).toString());
                            linked.put("probe","");
                            if(vault.exists()){
                                JSONObject saved=vault.read();
                                if(!saved.getString("device").equals(p.getString("device")))return "Monitor diverso da quello salvato.";
                                vault.save(saved.getString("email"),saved.getString("password"),p.getString("device"),binding);
                            }
                            expires=Math.min(sessionExpiry,expires);
                            clear=linked.put("expires",expires/1000).toString();
                        }
                        expiry=expires;profile=clear;
                        return "Profilo pronto. Inizia con una lettura via relay.";
                    }catch(Exception e){return "Importazione fallita. Controlla il file e la frase.";}
                    finally{Arrays.fill(pw,'\0');}
                });
            }).create();
        dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dlg.show();
    }
    public boolean consumeConsent(){
        return consent.getAndSet(false)&&foreground&&valid()&&SystemClock.elapsedRealtime()<consentUntil;
    }
    public void verifiedDoor(String label){doorLabel=label;}
    private void session(String mode){
        if(!valid()||busy||!foreground){update();return;}
        boolean actual=mode.equals("open");
        if(actual&&(!consent.get()||readyUntil<=SystemClock.elapsedRealtime())){toast("Ripeti la lettura via relay.");return;}
        readyUntil=0;
        work(actual?"Prova reale":mode.equals("lan")?"Lettura LAN":"Lettura relay",()->{
            try{
                String outcome=lab().callAttr("execute",mode,profile,this).toString();
                if(outcome.equals("read")){
                    if(mode.equals("relay"))readyUntil=SystemClock.elapsedRealtime()+120000;
                    return mode.equals("relay")?"Relay verificato. Prova reale disponibile per 2 minuti.":"LAN verificata. Nessun comando inviato.";
                }
                if(outcome.equals("event"))return "Evento di apertura dal monitor. Controlla lo scatto.";
                if(outcome.equals("uncertain"))return "Esito incerto. Controlla il portone e non ripetere.";
                if(outcome.equals("cancelled"))return "Conferma scaduta o app in pausa. Nessun invio.";
                return "Verifica fallita prima del comando.";
            }catch(Exception e){return actual?"Esito incerto. Non ripetere.":"Client non disponibile.";}
            finally{consent.set(false);}
        });
    }
    private void confirm(){
        if(!valid()||busy||readyUntil<=SystemClock.elapsedRealtime()){update();return;}
        EditText text=field(false);text.setHint("APRI");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Aprire "+doorLabel+"?")
            .setMessage("Può sbloccare realmente il portone. Controlla la zona e digita APRI. Resta in questa schermata.")
            .setView(text).setNegativeButton("Annulla",null)
            .setPositiveButton("Apri una volta",(dlg,id)->{
                if(!text.getText().toString().equals("APRI")||!foreground||busy||!valid()
                   ||readyUntil<=SystemClock.elapsedRealtime()){toast("Conferma non valida o scaduta.");return;}
                consentUntil=SystemClock.elapsedRealtime()+45000;
                consent.set(true);session("open");
            }).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setFilterTouchesWhenObscured(true);
    }
    private String report(){
        try{
            return new JSONObject().put("app","ViP Lab 0.3.0").put("android_api",Build.VERSION.SDK_INT)
                .put("events",new JSONArray(history)).toString(2);
        }catch(JSONException e){return "{}";}
    }
    private void export(){
        pending=report();
        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"ViPLab-"+System.currentTimeMillis()+".json"),SAVE);}
        catch(ActivityNotFoundException e){pending="";toast("Gestore file assente");}
    }
    private void shareReport(){
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report());
        startActivity(Intent.createChooser(send,"Condividi il report ViP Lab"));
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null){pending="";return;}
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme()))return;
        if(request==PICK)unlock(uri);
        if(request==SAVE&&!pending.isEmpty()){
            String output=pending;pending="";
            JOBS.execute(()->{
                try(OutputStream s=getContentResolver().openOutputStream(uri,"wt")){
                    if(s==null)throw new IOException();
                    s.write(output.getBytes(StandardCharsets.UTF_8));
                    runOnUiThread(()->toast("Report salvato"));
                }catch(Exception e){runOnUiThread(()->toast("Salvataggio non riuscito"));}
            });
        }
    }
}
