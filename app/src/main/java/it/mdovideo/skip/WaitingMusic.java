package it.mdovideo.skip;

import android.content.Context;
import android.media.*;
import android.os.Handler;
import android.os.Looper;

/** Opt-in soft instrumental loop on the ordinary media output. Never changes stream volumes. */
final class WaitingMusic {
    private final AudioManager manager;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private AudioFocusRequest focus;
    private AudioTrack track;
    private boolean blocked,closed;
    private long since=-1;
    private static volatile short[] pcm;
    private static final int RATE=16000;
    private final Runnable timeout=this::stop;
    WaitingMusic(Context context){
        manager=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        if(pcm==null)new Thread(()->{if(pcm==null)pcm=WaitingScore.render(RATE);},"MDO melody").start();
    }
    void update(boolean ad,long now){
        if(!ad||closed){stop();return;}
        if(since<0)since=now;
        if(now-since>=120000){blocked=true;release();return;}
        if(blocked||manager==null||pcm==null||now-since<300)return;
        h.removeCallbacks(timeout);h.postDelayed(timeout,1600);
        if(track!=null)return;
        try{
            if(manager.getMode()!=AudioManager.MODE_NORMAL||manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
                blocked=true;return;
            }
            AudioTrack next=new AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(
                new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setSampleRate(RATE).build())
                .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
            track=next;
            if(next.write(pcm,0,pcm.length)!=pcm.length||next.setLoopPoints(0,pcm.length,-1)!=AudioTrack.SUCCESS)
                throw new IllegalStateException();
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{
                    if(change<0&&track==next){blocked=true;release();}
                },h).build();
            if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                blocked=true;release();return;
            }
            next.play();
        }catch(RuntimeException e){blocked=true;release();}
    }
    private void release(){
        if(track!=null){try{track.release();}catch(RuntimeException ignored){}track=null;}
        if(focus!=null){try{manager.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}focus=null;}
    }
    void stop(){h.removeCallbacks(timeout);release();since=-1;blocked=false;}
    void close(){closed=true;stop();}
}
