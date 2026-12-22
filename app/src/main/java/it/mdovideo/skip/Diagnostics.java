package it.mdovideo.skip;
import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
final class Diagnostics {
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("diagnostics",Context.MODE_PRIVATE);}
    static synchronized void add(Context c,String event){
        ReportJob.record(c,event);
        String line=new SimpleDateFormat("HH:mm:ss",Locale.ITALY).format(new Date())+"  "+event;
        String old=prefs(c).getString("events","");
        String[] rows=(line+(old.isEmpty()?"":"\n"+old)).split("\n");
        StringBuilder out=new StringBuilder();
        for(int i=0;i<Math.min(rows.length,80);i++){if(i>0)out.append('\n');out.append(rows[i]);}
        prefs(c).edit().putString("events",out.toString()).apply();
    }
    static synchronized String read(Context c){return prefs(c).getString("events","");}
    static synchronized void clear(Context c){prefs(c).edit().remove("events").apply();ReportJob.clearReport(c);}
}
