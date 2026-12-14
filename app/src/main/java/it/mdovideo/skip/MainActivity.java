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
        addSwitch(l,"Salta solo a tutto schermo", "onlyFull");
        l.addView(text("Per verificare il salto anche se YouTube non espone il controllo tutto schermo, disattiva temporaneamente questa opzione.", 13, 0xffb7c8c8));
        TextView note = text("Il servizio legge soltanto i controlli dell'app YouTube. Non registra lo schermo, usa Internet solo per gli aggiornamenti GitHub e non salta gli annunci privi del pulsante Salta. Il ripristino del tutto schermo è sperimentale.", 14, 0xffb7c8c8);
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
    private void addSwitch(LinearLayout l,String label,String key) {
        Switch s = new Switch(this); s.setText(label); s.setTextSize(17); s.setTextColor(0xffe6f4f1); s.setPadding(0,dp(14),0,dp(14));
        s.setChecked(prefs.getBoolean(key,true)); s.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean(key,checked).apply()); l.addView(s);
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
