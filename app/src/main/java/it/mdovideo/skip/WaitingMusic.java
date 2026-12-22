package it.mdovideo.skip;

import android.content.Context;
import android.media.*;
import android.os.Handler;
import android.os.Looper;

/** Opt-in soft instrumental loop on the ordinary media output. Compensates music gain while temporarily reducing shared media output. */
final class WaitingMusic {
    private final AudioManager manager;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private AudioFocusRequest focus;
    private AudioTrack track;
    private boolean blocked,closed;
    private long since=-1;
    private static final java.util.concurrent.ExecutorService synth=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicReferenceArray<short[]> cache=new java.util.concurrent.atomic.AtomicReferenceArray<>(5);
    private final int tune;
    private final boolean preview;
    private int original=-1,applied=-1,route=-1;
    private boolean adjusted;
    private int routeTries;
    private final Runnable adjust=this::adjustOutput;
    private static final int RATE=16000;
    private final Runnable timeout=this::stop;
    WaitingMusic(Context context,int tune,boolean preview){
        this.preview=preview;this.tune=WaitingScore.valid(tune);
        manager=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        if(cache.get(this.tune)==null)synth.execute(()->{
            if(cache.get(this.tune)!=null)return;
            short[] samples=WaitingScore.render(RATE,this.tune);
            for(int i=0;i<samples.length;i++)samples[i]=(short)Math.max(-32767,Math.min(32767,3*samples[i]));
            cache.set(this.tune,samples);
        });
    }
    void update(boolean ad,long now){
        if(!ad||closed){stop();return;}
        if(since<0)since=now;
        if(now-since>=120000){blocked=true;release();return;}
        short[] pcm=cache.get(tune);
        if(blocked||manager==null||pcm==null)return;
        h.removeCallbacks(timeout);h.postDelayed(timeout,1600);
        if(track!=null){
            if(applied>=0)try{
                AudioDeviceInfo device=track.getRoutedDevice();
                if(manager.getStreamVolume(AudioManager.STREAM_MUSIC)!=applied||device==null||device.getId()!=route){
                    original=applied=-1;
                    track.setVolume(1f/3);
                }
            }catch(RuntimeException ignored){}
            return;
        }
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
            next.setVolume(1f/3);
            next.play();
            if(!preview&&!adjusted)adjustOutput();
        }catch(RuntimeException e){blocked=true;release();}
    }
    private void adjustOutput(){
        if(track==null||preview||adjusted||android.os.Build.VERSION.SDK_INT<28)return;
        try{
            AudioDeviceInfo device=track.getRoutedDevice();
            if(device==null&&routeTries++<5){
                h.postDelayed(adjust,16);
                return;
            }
            adjusted=true;
            if(device==null||manager.isVolumeFixed()||manager.getMode()!=AudioManager.MODE_NORMAL)return;
            int stream=AudioManager.STREAM_MUSIC;
            int current=manager.getStreamVolume(stream);
            if(current<=1)return;
            float[] db=new float[current+1];
            for(int i=1;i<=current;i++)db[i]=manager.getStreamVolumeDb(stream,i,device.getType());
            int target=WaitingScore.quieter(db,current);
            if(target==current||manager.getStreamVolume(stream)!=current)return;
            route=device.getId();original=current;applied=target;
            manager.setStreamVolume(stream,target,0);
            if(manager.getStreamVolume(stream)==target)
                track.setVolume((float)(Math.pow(10,(db[current]-db[target])/20.0)/3));
        }catch(RuntimeException ignored){}
    }
    private void release(){
        h.removeCallbacks(adjust);
        if(original>=0&&track!=null)try{
            AudioDeviceInfo device=track.getRoutedDevice();
            if(device!=null&&device.getId()==route&&manager.getStreamVolume(AudioManager.STREAM_MUSIC)==applied){
                track.setVolume(1f/3);
                manager.setStreamVolume(AudioManager.STREAM_MUSIC,original,0);
            }
        }catch(RuntimeException ignored){}
        original=applied=route=-1;
        if(track!=null){try{track.release();}catch(RuntimeException ignored){}track=null;}
        if(focus!=null){try{manager.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}focus=null;}
    }
    void stop(){routeTries=0;adjusted=false;h.removeCallbacks(timeout);release();since=-1;blocked=false;}
    void close(){closed=true;stop();}
}
