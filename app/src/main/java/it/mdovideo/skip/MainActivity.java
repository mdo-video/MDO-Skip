package it.mdovideo.skip;

import android.Manifest;
import android.accounts.AccountManager;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView status,detail,notificationStatus,protectionStatus;
    private Button run,stop,permission,notifications,recover;
    private Updater updater;
    private int bg,surface,outline,ink,muted,accent,accentInk;
    private boolean light;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,key)->{if("run_state".equals(key)||"service_connection".equals(key)||"notification_status".equals(key)||"keeper_connection".equals(key))refreshState();};
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private void palette(){
        light=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)!=Configuration.UI_MODE_NIGHT_YES;
        bg=light?0xfff2f6f5:0xff101719;surface=light?0xffffffff:0xff1b2528;outline=light?0xffd8e4e0:0xff344447;
        ink=light?0xff172926:0xffe6f4f1;muted=light?0xff526d67:0xffa4bbb7;accent=light?0xff087c6a:0xff67d9c1;accentInk=light?Color.WHITE:0xff102b24;
    }
    private GradientDrawable panel(int color,int border,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;
    }
    private TextView text(String value,int size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;
    }
    private TextView bold(String value,int size,int color){TextView t=text(value,size,color);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void add(LinearLayout l,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);l.addView(v,lp);}
    private LinearLayout card(LinearLayout parent){
        LinearLayout l=column();l.setBackground(panel(surface,outline,20));l.setPadding(dp(18),dp(16),dp(18),dp(16));add(parent,l,12);return l;
    }
    private Button button(String label,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?accentInk:ink);
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(12),dp(8),dp(12),dp(8));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(light?0x18000000:0x25ffffff),panel(primary?accent:surface,primary?0:outline,18),null));
        b.setOnClickListener(v->action.run());return b;
    }
    private void line(LinearLayout l){View v=new View(this);v.setBackgroundColor(outline);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.topMargin=dp(8);lp.bottomMargin=dp(8);l.addView(v,lp);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);if(b!=null)pendingAccount=b.getString("drivePending");ReportJob.resume(this);prefs=getSharedPreferences("settings",MODE_PRIVATE);SafePlaybackSettings.migrate(prefs);palette();SkipNotification.ensureChannel(this);
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(light?View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(bg);
        LinearLayout root=column();root.setPadding(dp(20),dp(24),dp(20),dp(24));android.widget.FrameLayout frame=new android.widget.FrameLayout(this);scroll.addView(frame);android.widget.FrameLayout.LayoutParams contentParams=new android.widget.FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,dp(680)),-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);frame.addView(root,contentParams);frame.addOnLayoutChangeListener((v,l,t,r,bt,ol,ot,orr,ob)->{int width=Math.min(r-l,dp(680));if(width>0&&contentParams.width!=width){contentParams.width=width;root.setLayoutParams(contentParams);}});setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.mdo_skip_brand);mark.setContentDescription("MDO Skip");
        brand.addView(mark,new LinearLayout.LayoutParams(dp(64),dp(64)));
        LinearLayout titles=column();LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,-2,1);titleParams.leftMargin=dp(12);
        titles.addView(bold("MDO / UTILITIES",12,accent));titles.addView(bold("Skip",36,ink));titles.addView(text("YouTube · Automazione locale",15,muted));brand.addView(titles,titleParams);add(root,brand,0);
        LinearLayout hero=card(root);
        add(hero,bold("STATO SERVIZIO",12,muted),0);
        status=bold("",24,accent);add(hero,status,8);detail=text("",14,muted);add(hero,detail,4);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);actions.setGravity(Gravity.CENTER_VERTICAL);
        run=button("Pausa",true,()->{
            if(!accessEnabled()||!SkipService.connected){openAccessibility();return;}
            ControlReceiver.set(prefs,ControlReceiver.RUNNING.equals(ControlReceiver.state(prefs))?ControlReceiver.PAUSED:ControlReceiver.RUNNING);refreshState();
        });
        stop=button("Interrompi",false,()->{ControlReceiver.set(prefs,ControlReceiver.STOPPED);refreshState();});
        actions.addView(run,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,-2,1);sp.leftMargin=dp(8);actions.addView(stop,sp);add(hero,actions,16);
        permission=button("Abilita accessibilità",false,this::openAccessibility);add(hero,permission,8);
        notifications=button("Impostazioni notifiche",false,this::askNotifications);add(hero,notifications,8);
        notificationStatus=text("",13,muted);add(hero,notificationStatus,10);
        add(hero,button("Ripubblica notifica",false,()->{if(!SkipService.connected){openAccessibility();return;}if(!notificationsEnabled()){askNotifications();return;}prefs.edit().putLong("notification_refresh",System.nanoTime()).apply();}),8);
        protectionStatus=text("",13,muted);add(hero,protectionStatus,8);
        recover=button("Ripristina automazione",false,()->{
            if(!accessEnabled()||!SkipService.connected){openAccessibility();return;}
            if(!ControlReceiver.RUNNING.equals(ControlReceiver.state(prefs)))return;
            SkipKeeperService.request(this,prefs);
            prefs.edit().putLong("recover_request",System.nanoTime()).apply();
            Toast.makeText(this,"Ripristino scansione richiesto",Toast.LENGTH_SHORT).show();
        });add(hero,recover,8);
        add(hero,button("Gestione batteria",false,()->{
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
            catch(RuntimeException e){Toast.makeText(this,"Apri le impostazioni di MDO Skip",Toast.LENGTH_SHORT).show();}
        }),8);
        add(hero,text("Su Xiaomi/HyperOS: in Batteria scegli Nessuna restrizione e, se presente, abilita l'avvio automatico in background.",13,muted),4);
        addSwitch(hero,"Notifica standard","Alternativa se HyperOS non mostra la vista compatta. I comandi possono richiedere l’espansione.","notification_native",false);
        LinearLayout features=card(root);add(features,bold("Automazione",19,ink),0);
        addSwitch(features,"Salta annunci","Cerca il pulsante in tutta la finestra di YouTube, anche con il video ridotto.","skip",true);line(features);
        addSwitch(features,"Mantieni tutto schermo","Ripristina la modalità scelta anche dopo blocco e sblocco del tablet.","fullscreen",true);line(features);
        add(features,button("Modalità video memorizzata",false,()->new FluidDialog(this,"MDO SKIP","La tua scelta ha priorità","Usa questo comando se YouTube non comunica il gesto di entrata o uscita dal fullscreen. La modalità scelta resta memorizzata.").action("Schermo normale",true,()->prefs.edit().putString("preferred_player_mode","normal").putLong("manual_mode_request",System.nanoTime()).apply()).action("Schermo intero",false,()->prefs.edit().putString("preferred_player_mode","full").putLong("manual_mode_request",System.nanoTime()).apply()).action("Annulla",false,null).show()),6);line(features);
        addSwitch(features,"Riprendi dopo lo sblocco","Riprende il video soltanto se era in riproduzione prima del blocco.","resume_after_screen_off",true);line(features);
        Switch mute=toggle("Silenzia pubblicità"),music=toggle("Musica d’attesa");
        music.setChecked(prefs.getBoolean("waiting_music",false));
        mute.setChecked(!music.isChecked()&&prefs.getBoolean("mute_ads",true));
        mute.setOnCheckedChangeListener((audioSwitch,on)->{
            if(on)music.setChecked(false);
            prefs.edit().putBoolean("mute_ads",on).apply();
        });
        music.setOnCheckedChangeListener((audioSwitch,on)->{
            if(on)mute.setChecked(false);
            else if(!mute.isChecked())mute.setChecked(true);
            prefs.edit().putBoolean("waiting_music",on).apply();
        });
        add(features,mute,4);add(features,text("Azzera temporaneamente il volume multimediale condiviso.",13,muted),0);line(features);
        add(features,music,4);
        add(features,text("Durante lo spot il volume multimediale condiviso viene ridotto e la melodia compensata. Il ripristino rispetta le modifiche manuali.",13,muted),0);
        Button choose=button(WaitingScore.NAMES[WaitingScore.valid(prefs.getInt("waiting_tune_v2",WaitingScore.GLASS))]+"  ›",false,()->{});
        choose.setOnClickListener(v->chooseMusic(choose));
        add(features,choose,8);line(features);
        addSwitch(features,"Schermo nero durante gli annunci","Mostra “Pubblicità in corso...” e lascia visibile e toccabile il pulsante Salta.","black_ad_screen",true);line(features);
        addSwitch(features,"Ritaglio neutro","Riquadro più piccolo e scuro con bordi sfumati. AI Vision mantiene il contrasto per leggere Salta.","mono_cutout",true);line(features);
        Switch vision=toggle("AI Vision · riconoscimento visivo");
        boolean supported=Build.VERSION.SDK_INT>=30;vision.setEnabled(supported);vision.setChecked(supported&&prefs.getBoolean("vision",false));
        vision.setOnCheckedChangeListener((b1,checked)->{
            if(!checked){prefs.edit().putBoolean("vision",false).apply();return;}
            new FluidDialog(this,"MDO SKIP · PRIVACY","Attiva AI Vision?","Quando YouTube è in primo piano e Salta non è accessibile, MDO Skip può acquisire schermate e riconoscere il testo in memoria con ML Kit. Le immagini non sono conservate né inviate dall’app. Interviene soltanto con un annuncio e relativo pulsante riconosciuti.").action("Attiva",true,()->prefs.edit().putBoolean("vision",true).apply()).action("Annulla",false,()->vision.setChecked(false)).cancelAction(()->vision.setChecked(false)).show();
        });
        add(features,vision,0);add(features,text(supported?"OCR locale, senza chiave API.":"Richiede Android 11 o superiore.",13,muted),2);
        line(features);
        addSwitch(features,"MDO AI locale · supporto OCR","Gemma analizza solo brevi etichette dubbie, offline. Richiede AI Vision e autorizzazione in MDO AI. Non rallenta il riconoscimento standard.","shared_ai",false);
        TextView aiStatus=text("MDO AI: verifica connessione",13,muted);add(features,aiStatus,4);
        add(features,button("Verifica MDO AI",false,()->{
            aiStatus.setText("Verifica in corso…");
            new Thread(()->{String state=SharedMdoAi.status(this);runOnUiThread(()->{if(!isDestroyed())aiStatus.setText(state);});},"mdo-ai-status").start();
        }),8);
        add(features,button("Apri MDO AI",false,()->{try{SharedMdoAi.open(this);}catch(Exception e){Toast.makeText(this,"MDO AI non disponibile",Toast.LENGTH_SHORT).show();}}),4);
        LinearLayout tools=card(root);add(tools,bold("Strumenti",19,ink),0);
        add(tools,button("Apri YouTube",true,()->{
            Intent i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.youtube.com/"));i.setPackage("com.google.android.youtube");
            try{startActivity(i);}catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"YouTube non disponibile",Toast.LENGTH_SHORT).show();}
        }),12);
        addSwitch(tools,"Diagnostica visiva","Riquadro verde per un comando inviato, arancione per un controllo in attesa o scartato, rosso se il comando fallisce. Consulta il registro dopo la prova.","skip_debug",false);
        add(tools,button("Registro attività",false,this::showLogs),8);
        add(tools,button("Diagnostica automatica · Drive",false,this::reportOptions),8);
        reportStatus=text(ReportJob.status(this),13,muted);
        add(tools,reportStatus,6);
        add(tools,button("MediaSession · modalità predittiva",false,()->new FluidDialog(this,"MDO SKIP · LAB",
            SessionProbe.connected?"Analisi collegata":"Analisi dei cambi di riproduzione",
            "Android richiede accesso alle notifiche. MDO Skip osserva solo la sessione YouTube, senza leggere il testo delle notifiche. Modalità sperimentale facoltativa. Al cambio di durata, posizione o indicatore pubblicitario, con lo schermo nero abilitato, l’app intensifica i controlli per 1,2 secondi e prepara una maschera trasparente. Il cambio da solo non oscura il video e non modifica il volume. La diagnostica distingue i cambi seguiti da segnali pubblicitari da quelli senza conferma. Puoi revocare il permesso qui.")
            .action("Gestisci accesso",true,()->{
                try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
                catch(RuntimeException e){Toast.makeText(this,"Apri Accesso alle notifiche nelle impostazioni Android",Toast.LENGTH_LONG).show();}
            }).action("Chiudi",false,null).show()),8);
        updater=new Updater(this);
        Switch automatic=toggle("Scarica aggiornamenti automaticamente");
        automatic.setChecked(OtaJob.enabled(this));
        automatic.setOnCheckedChangeListener((button,enabled)->{
            prefs.edit().putBoolean(OtaJob.KEY,enabled).apply();
            OtaJob.schedule(this);
            if(enabled)updater.check(false);
        });
        add(tools,automatic,8);
        add(tools,text("Su reti non a consumo, controllo all’apertura e circa ogni ora. L’APK viene verificato prima dell’installazione. Tocca la notifica quando è pronto e conferma in Android.",13,muted),0);
        add(tools,button("Controlla aggiornamenti OTA",false,()->updater.check(true)),8);
        add(root,text("MDO Fluid · Versione "+updater.versionName(),12,muted),18);
        prefs.registerOnSharedPreferenceChangeListener(listener);
        boolean install=ControlReceiver.INSTALL.equals(getIntent().getAction());
        if(install){getIntent().setAction(null);scroll.post(()->updater.checkAndDownload());}
        else scroll.post(()->{if(!isFinishing()&&!isDestroyed())updater.check(false);});
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!prefs.getBoolean("asked_notifications",false)){
            prefs.edit().putBoolean("asked_notifications",true).apply();askNotifications();
        }
    }
    private Switch toggle(String label){
        Switch s=new Switch(this);s.setText(label);s.setTextSize(16);s.setTextColor(ink);s.setMinHeight(dp(48));
        s.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));
        s.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{light?0xffb3ded5:0xff315f58,outline}));return s;
    }
    private void addSwitch(LinearLayout parent,String title,String description,String key,boolean def){
        Switch s=toggle(title);s.setChecked(prefs.getBoolean(key,def));s.setOnCheckedChangeListener((b,v)->prefs.edit().putBoolean(key,v).apply());add(parent,s,4);add(parent,text(description,13,muted),0);
    }
    private void openAccessibility(){startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
    private boolean accessEnabled(){return SkipKeeperService.accessEnabled(this);}
    private boolean notificationsEnabled(){return SkipNotification.channelEnabled(this);}
    private void openChannel(){startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,SkipNotification.CHANNEL));}
    private void askNotifications(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},707);
        }else if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!prefs.getBoolean("notification_requested_once",false)){
            prefs.edit().putBoolean("notification_requested_once",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},707);
        }else if(getSystemService(android.app.NotificationManager.class).areNotificationsEnabled()){openChannel();}else{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
    }
    private void refreshState(){
        if(reportStatus!=null)reportStatus.setText(ReportJob.status(this));
        if(status==null||run==null)return;
        boolean access=accessEnabled();boolean bound=SkipService.connected;String mode=ControlReceiver.state(prefs);boolean active=access&&bound&&ControlReceiver.RUNNING.equals(mode),paused=access&&bound&&ControlReceiver.PAUSED.equals(mode);
        status.setText(active?"●  Attivo":paused?"●  In pausa":access&&!bound&&!ControlReceiver.STOPPED.equals(mode)?"○  Non collegato":"○  Interrotto");status.setTextColor(active?accent:muted);
        detail.setText(!access?"Abilita il servizio di accessibilità per iniziare.":!bound?"Accessibilità abilitata, ma Android non ha collegato il servizio. Apri le impostazioni se non si ripristina.":active?"Salto e fullscreen pronti secondo le impostazioni.":paused?"Automazione sospesa. Riprendi quando vuoi.":"Automazione ferma. Le impostazioni restano salvate.");
        run.setText(!access||!bound?"Attiva":active?"Pausa":paused?"Riprendi":"Avvia");stop.setEnabled(access&&!ControlReceiver.STOPPED.equals(mode));stop.setAlpha(stop.isEnabled()?1f:.45f);
        permission.setVisibility(access&&bound?View.GONE:View.VISIBLE);notifications.setVisibility(notificationsEnabled()?View.GONE:View.VISIBLE);
        if(recover!=null)recover.setVisibility(active?View.VISIBLE:View.GONE);
        if(protectionStatus!=null){
            android.os.PowerManager pm=getSystemService(android.os.PowerManager.class);
            String battery=pm!=null&&pm.isIgnoringBatteryOptimizations(getPackageName())?"Esente dall'ottimizzazione Android":"Ottimizzazione batteria Android attiva";
            protectionStatus.setText((SkipKeeperService.active?"Protezione in primo piano: attiva":"Protezione in primo piano: non attiva")+" · "+battery);
        }
        if(notificationStatus!=null)notificationStatus.setText(!bound?"Notifica: servizio non collegato":!notificationsEnabled()?"Notifica: permesso o canale disattivato":ControlReceiver.STOPPED.equals(mode)?"Notifica: servizio interrotto":SkipNotification.posted(this)?"Notifica: pubblicata da Android":prefs.getString("notification_status","Notifica: in attesa di pubblicazione"));
    }
    private WaitingMusic sample;
    private final android.os.Handler previewHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private void stopSample(){
        previewHandler.removeCallbacksAndMessages(null);
        if(sample!=null){sample.close();sample=null;}
    }
    private void chooseMusic(Button choose){
        int selected=WaitingScore.valid(prefs.getInt("waiting_tune_v2",WaitingScore.GLASS));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("Musica d’attesa")
            .setSingleChoiceItems(WaitingScore.NAMES,selected,(d,index)->playSample(index))
            .setPositiveButton("Salva",(d,which)->{
                int index=WaitingScore.valid(((android.app.AlertDialog)d).getListView().getCheckedItemPosition());
                prefs.edit().putInt("waiting_tune_v2",index).apply();
                choose.setText(WaitingScore.NAMES[index]+"  ›");
            }).setNegativeButton("Annulla",null).setNeutralButton("Ferma",null).create();
        dialog.setOnDismissListener(d->stopSample());
        dialog.show();
        dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->stopSample());
    }
    private void playSample(int index){
        stopSample();
        sample=new WaitingMusic(this,index,true);
        long start=android.os.SystemClock.elapsedRealtime();
        previewHandler.post(new Runnable(){
            public void run(){
                long now=android.os.SystemClock.elapsedRealtime();
                if(sample==null||now-start>=12000){stopSample();return;}
                sample.update(true,now);previewHandler.postDelayed(this,150);
            }
        });
    }
    @Override protected void onPause(){if(updater!=null)updater.onPause();stopSample();super.onPause();}
    private static final int CREATE_REPORT=5421;
    private TextView reportStatus;
    private static final int OPEN_REPORT=5422;
    private void chooseReport(boolean existing){
        Intent i=new Intent(existing?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if(!existing)i.putExtra(Intent.EXTRA_TITLE,ReportJob.FILE);
        try{startActivityForResult(i,existing?OPEN_REPORT:CREATE_REPORT);}
        catch(android.content.ActivityNotFoundException e){reportResult("Selettore file non disponibile.");}
    }
    private void reportResult(String message){
        if(isFinishing()||isDestroyed())return;
        refreshState();
        new FluidDialog(this,"MDO SKIP · DRIVE","Esito sincronizzazione",message)
            .action("Chiudi",true,null).show();
    }
    private static final int ACCOUNT=5480,CONSENT=5481;
    private String pendingAccount;
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putString("drivePending",pendingAccount);
    }
    private void chooseGoogle(){
        try{
            startActivityForResult(AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},
                "Seleziona il tuo account per la diagnostica MDO Skip",null,null,null),ACCOUNT);
        }catch(RuntimeException e){reportResult("Selettore account Google non disponibile.");}
    }
    private void authStopped(String message){
        pendingAccount=null;
        reportResult(message+"\n\nLa sincronizzazione resta invariata.");
    }
    private void authError(String stage,Exception e){
        authStopped(DriveCloud.authFailure(stage,e));
    }
    private void authorize(AuthorizationResult result,boolean afterConsent){
        if(pendingAccount==null){authStopped("Account assente. Ripeti la selezione.");return;}
        if(result==null){authStopped("Risposta Google vuota.");return;}
        if(result.hasResolution()){
            if(afterConsent){authStopped("Google richiede ancora il consenso per Drive.");return;}
            try{startIntentSenderForResult(result.getPendingIntent().getIntentSender(),CONSENT,null,0,0,0);}
            catch(Exception e){authError("Apertura consenso",e);}
        }else if(!android.text.TextUtils.isEmpty(result.getAccessToken())){
            String account=pendingAccount;
            pendingAccount=null;
            reportStatus.setText("Verifica su Google Drive in corso…");
            ReportJob.google(this,account,this::reportResult);
        }else authStopped("Google non ha restituito l’autorizzazione per Drive.");
    }
    private void reportOptions(){
        boolean linked=ReportJob.linked(this),direct=ReportJob.direct(this);
        FluidDialog d=new FluidDialog(this,"MDO SKIP · DRIVE","Diagnostica automatica",
            ReportJob.status(this)+"\n\nAccedi con Google per salvare su Drive gli eventi tecnici filtrati, inclusi quelli già raccolti. L’app crea un TXT privato e lo rilegge online dopo ogni invio. Invio automatico 10 secondi dopo la fine rilevata dell’ultimo spot, con lo stato del player se disponibile. Controllo periodico ogni 15 minuti circa. Scollega interrompe gli invii e lascia il file su Drive.");
        if(!direct)d.action("Accedi con Google",true,this::chooseGoogle);
        if(linked){
            d.action("Sincronizza ora",direct,()->{
                reportStatus.setText("Invio in corso…");
                ReportJob.send(this,this::reportResult);
            });
            if(direct)d.action("Riautorizza Google",false,this::chooseGoogle);
            d.action("Scollega",false,()->{ReportJob.disconnect(this);refreshState();});
        }
        if(!direct)d.action("Usa selettore Android",false,()->new FluidDialog(this,"MDO SKIP · DRIVE","Modalità file",
            "Scegli un TXT diagnostico da sostituire o creane uno nuovo. Il controllo avviene solo sul tablet.")
            .action("Collega TXT su Drive",true,()->chooseReport(true))
            .action("Crea nuovo TXT",false,()->chooseReport(false)).action("Annulla",false,null).show());
        d.action("Chiudi",false,null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==ACCOUNT){
            pendingAccount=null;
            if(result!=RESULT_OK||data==null){authStopped("Selezione account interrotta (Android "+result+").");return;}
            try{
                pendingAccount=data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
                if(android.text.TextUtils.isEmpty(pendingAccount)){authStopped("Account non selezionato.");return;}
                Identity.getAuthorizationClient(this).authorize(DriveCloud.request(pendingAccount))
                    .addOnSuccessListener(this,r->authorize(r,false))
                    .addOnFailureListener(this,e->authError("Richiesta di accesso",e))
                    .addOnCanceledListener(this,()->authStopped("Richiesta di accesso interrotta da Google Play Services."));
            }catch(Exception e){authError("Richiesta di accesso",e);}
            return;
        }
        if(request==CONSENT){
            // Even a canceled result may carry a Google API status. Never use it to start uploads.
            if(data==null){authStopped(DriveAuth.interrupted(result));return;}
            try{
                AuthorizationResult response=Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data);
                if(result!=RESULT_OK){authStopped(DriveAuth.interrupted(result));return;}
                authorize(response,true);
            }catch(Exception e){authError("Consenso Drive (Android "+result+")",e);}
            return;
        }
        if((request!=CREATE_REPORT&&request!=OPEN_REPORT)||result!=RESULT_OK||data==null||data.getData()==null)return;
        reportStatus.setText("Controllo del file in corso…");
        ReportJob.link(this,data.getData(),request==OPEN_REPORT,this::reportResult);
    }
    private void showLogs(){
        String entries=Diagnostics.read(this);
        new FluidDialog(this,"MDO SKIP · DIAGNOSTICA","Registro attività",entries.isEmpty()?"Nessun evento registrato. Apri YouTube e riprova.":entries)
        .action("Copia registro",true,()->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("MDO Skip",entries));
        }).action("Svuota",false,()->new FluidDialog(this,"MDO SKIP · DIAGNOSTICA","Svuotare il registro?","Verranno rimossi gli eventi locali. Se collegato, anche il file sincronizzato verrà svuotato alla prossima scrittura.").action("Svuota registro",true,()->Diagnostics.clear(this)).action("Annulla",false,null).show()).action("Chiudi",false,null).show();
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(ControlReceiver.INSTALL.equals(i.getAction())&&updater!=null){i.setAction(null);updater.checkAndDownload();}}
    @Override protected void onResume(){super.onResume();refreshState();if(updater!=null)updater.onResume();if(prefs!=null){SkipKeeperService.request(this,prefs);prefs.edit().putLong("notification_refresh",System.nanoTime()).apply();}}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);refreshState();if(prefs!=null)prefs.edit().putLong("notification_refresh",System.nanoTime()).apply();}
    @Override protected void onDestroy(){if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(listener);super.onDestroy();}
}

