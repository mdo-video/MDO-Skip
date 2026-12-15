package it.mdovideo.skip;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.graphics.Color;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView status;
    private Updater updater;
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color); return t;
    }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        getWindow().setStatusBarColor(Color.rgb(17,21,24));
        getWindow().setNavigationBarColor(Color.rgb(17,21,24));
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(24),dp(56),dp(24),dp(32)); l.setBackgroundColor(Color.rgb(17,21,24));
        scroll.addView(l); setContentView(scroll);
        l.addView(text("MDO / UTILITIES", 13, 0xff9aaab0));
        l.addView(text("Skip", 42, 0xffe6f4f1));
        l.addView(text("Automazione locale per YouTube", 16, 0xffb7c8c8));
        status = text("", 17, 0xff8fe3ce); status.setPadding(0,dp(28),0,dp(18)); l.addView(status);
        Button permission = new Button(this); permission.setText("Impostazioni accessibilità");
        permission.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))); l.addView(permission);
        addSwitch(l,"Salta annunci disponibili", "skip");
        addSwitch(l,"Mantieni tutto schermo", "fullscreen");
        addSwitch(l,"Silenzia pubblicità", "mute_ads",false);
        l.addView(text("Solo annunci del player riconosciuti. Agisce sul volume multimediale del dispositivo, anche su altri audio contemporanei; ripristina il volume alla fine dell’annuncio o all’uscita da YouTube. In caso di arresto forzato può essere necessario ripristinarlo manualmente.",13,0xffb7c8c8));
        l.addView(text("Salta funziona anche in verticale. Mantieni tutto schermo ricorda il fullscreen durante pubblicità, pausa e passaggio alla Home di Android. Il tasto di uscita fullscreen annulla il ripristino.", 13, 0xffb7c8c8));
        Switch vision=new Switch(this); vision.setText("AI Vision • riconoscimento visivo"); vision.setTextSize(17); vision.setTextColor(0xffe6f4f1); vision.setPadding(0,dp(14),0,dp(14));
        boolean supported=android.os.Build.VERSION.SDK_INT>=30;
        vision.setEnabled(supported); vision.setChecked(supported&&prefs.getBoolean("vision",false));
        vision.setOnCheckedChangeListener((button,checked)->{
            if(!checked){prefs.edit().putBoolean("vision",false).apply();return;}
            new android.app.AlertDialog.Builder(this).setTitle("Attiva AI Vision?")
                .setMessage("Quando YouTube è in primo piano e il pulsante Salta non è accessibile, MDO Skip può acquisire schermate e riconoscere il testo in memoria con ML Kit. Le immagini non sono conservate né inviate dall'app. Interviene soltanto quando riconosce un annuncio e il relativo pulsante. Puoi disattivare questa funzione in qualsiasi momento.")
                .setPositiveButton("Attiva",(d,w)->prefs.edit().putBoolean("vision",true).apply())
                .setNegativeButton("Annulla",(d,w)->vision.setChecked(false))
                .setOnCancelListener(d->vision.setChecked(false)).show();
        });
        l.addView(vision);
        l.addView(text(supported?"Modello OCR locale, senza chiave API.":"AI Vision richiede Android 11 o superiore.",13,0xffb7c8c8));
        TextView note = text("Il servizio legge i controlli di YouTube. AI Vision, se attivata, analizza schermate temporanee senza conservarle. Gli aggiornamenti usano GitHub. Non salta gli annunci privi del pulsante Salta. Il ripristino del tutto schermo è sperimentale.", 14, 0xffb7c8c8);
        note.setPadding(0,dp(24),0,dp(24)); l.addView(note);
        Button youtube = new Button(this); youtube.setText("Apri YouTube"); youtube.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/")); i.setPackage("com.google.android.youtube");
            try { startActivity(i); } catch (android.content.ActivityNotFoundException e) { Toast.makeText(this,"YouTube non disponibile",Toast.LENGTH_SHORT).show(); }
        }); l.addView(youtube);
        l.addView(text("Diagnostica e aggiornamenti", 20, 0xffe6f4f1));
        Button logs=new Button(this); logs.setText("Registro attività"); logs.setOnClickListener(v->showLogs()); l.addView(logs);
        updater=new Updater(this);
        Button updates=new Button(this); updates.setText("Controlla aggiornamenti OTA"); updates.setOnClickListener(v->updater.check(true)); l.addView(updates);
        l.addView(text("Versione "+updater.versionName(),12,0xff9aaab0));
        l.post(()->{if(!isFinishing()&&!isDestroyed())updater.check(false);});
    }
    private void showLogs(){
        String entries=Diagnostics.read(this);
        new android.app.AlertDialog.Builder(this).setTitle("Registro attività")
          .setMessage(entries.isEmpty()?"Nessun evento registrato. Apri YouTube e riprova.":entries)
          .setPositiveButton("Chiudi",null)
          .setNeutralButton("Copia",(d,w)->{
              android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
              clipboard.setPrimaryClip(android.content.ClipData.newPlainText("MDO Skip",entries));
          })
          .setNegativeButton("Svuota",(d,w)->Diagnostics.clear(this)).show();
    }
    private void addSwitch(LinearLayout l,String label,String key) {addSwitch(l,label,key,true);}
    private void addSwitch(LinearLayout l,String label,String key,boolean defaultValue) {
        Switch s = new Switch(this); s.setText(label); s.setTextSize(17); s.setTextColor(0xffe6f4f1); s.setPadding(0,dp(14),0,dp(14));
        s.setChecked(prefs.getBoolean(key,defaultValue)); s.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean(key,checked).apply()); l.addView(s);
    }
    @Override protected void onResume() {
        super.onResume(); if(status == null) return;
        String enabled = Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName target = new ComponentName(this,SkipService.class); boolean active=false;
        if(enabled != null) { TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':'); splitter.setString(enabled);
            while(splitter.hasNext()) { if(target.equals(ComponentName.unflattenFromString(splitter.next()))) {active=true; break;} } }
        if(updater!=null)updater.onResume();
        status.setText(active ? "● Servizio abilitato" : "○ Servizio disattivato");
    }
}
