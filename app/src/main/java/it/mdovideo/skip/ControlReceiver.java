package it.mdovideo.skip;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public final class ControlReceiver extends BroadcastReceiver {
    static final String RUNNING="running",PAUSED="paused",STOPPED="stopped";
    static final String PAUSE="it.mdovideo.skip.PAUSE",RESUME="it.mdovideo.skip.RESUME",STOP="it.mdovideo.skip.STOP",CHECK="it.mdovideo.skip.CHECK",INSTALL="it.mdovideo.skip.INSTALL";
    static String state(SharedPreferences p){
        String s=p.getString("run_state",RUNNING);
        return PAUSED.equals(s)||STOPPED.equals(s)?s:RUNNING;
    }
    static void set(SharedPreferences p,String state){p.edit().putString("run_state",state).apply();}
    @Override public void onReceive(Context context,Intent intent){
        SharedPreferences p=context.getSharedPreferences("settings",Context.MODE_PRIVATE);
        String action=intent.getAction(),state=state(p);
        if(PAUSE.equals(action)&&RUNNING.equals(state))set(p,PAUSED);
        else if(RESUME.equals(action)&&PAUSED.equals(state))set(p,RUNNING);
        else if(STOP.equals(action))set(p,STOPPED);
        else if(CHECK.equals(action)&&!STOPPED.equals(state))p.edit().putLong("ota_request",System.nanoTime()).apply();
    }
}
