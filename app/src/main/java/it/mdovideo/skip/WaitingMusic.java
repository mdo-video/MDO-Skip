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
    private Object track;
    private MediaPlayer glass;
    private boolean ready;
    private int generation;
    private long fadeStart;
    private boolean fading;
    private final Runnable fade=new Runnable(){
        public void run(){
            if(!fading||track==null)return;
            float remaining=1f-(android.os.SystemClock.uptimeMillis()-fadeStart)/200f;
            if(remaining<=0){release();return;}
            volume(remaining/3);
            h.postDelayed(this,Math.min(16,Math.max(1,(long)(remaining*200))));
        }
    };
    private AudioDeviceInfo routedDevice(){
        if(track instanceof AudioTrack audio)return audio.getRoutedDevice();
        if(android.os.Build.VERSION.SDK_INT>=28&&track instanceof MediaPlayer player)return player.getRoutedDevice();
        return null;
    }
    private void volume(float gain){
        try{
            if(track instanceof MediaPlayer player)player.setVolume(gain,gain);
            else if(track instanceof AudioTrack audio)audio.setVolume(gain);
        }catch(RuntimeException ignored){}
    }
    private void prepareGlass(Context context){
        try(android.content.res.AssetFileDescriptor fd=context.getResources().openRawResourceFd(R.raw.glass_walls)){
            glass=new MediaPlayer();
            glass.setAudioAttributes(attrs);
            glass.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            glass.setLooping(true);
            glass.setOnErrorListener((player,what,extra)->{
                if(player==glass){ready=false;blocked=true;release();player.release();glass=null;}
                return true;
            });
            glass.setOnPreparedListener(player->{
                if(closed||player!=glass)return;
                ready=true;
                if(since>=0)update(true,android.os.SystemClock.elapsedRealtime());
            });
            glass.prepareAsync();
        }catch(java.io.IOException|RuntimeException e){
            if(glass!=null)glass.release();
            glass=null;
        }
    }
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
        if(this.tune==WaitingScore.GLASS){prepareGlass(context);return;}
        if(cache.get(this.tune)==null)synth.execute(()->{
            if(cache.get(this.tune)!=null)return;
            short[] samples=WaitingScore.render(RATE,this.tune);
            for(int i=0;i<samples.length;i++)samples[i]=(short)Math.max(-32767,Math.min(32767,3*samples[i]));
            cache.set(this.tune,samples);
        });
    }
    void update(boolean ad,long now){
        if(closed)return;
        if(!ad){
            if(fading)return;
            if(track!=null&&track==glass&&!preview){
                h.removeCallbacks(timeout);
                since=-1;
                restoreOutput();
                abandonFocus();
                adjusted=false;routeTries=0;
                fading=true;fadeStart=android.os.SystemClock.uptimeMillis();fade.run();
            }else stop();
            return;
        }
        if(fading)release();
        if(since<0)since=now;
        if(now-since>=120000){blocked=true;release();return;}
        boolean recorded=tune==WaitingScore.GLASS;
        short[] pcm=recorded?null:cache.get(tune);
        if(blocked||manager==null)return;
        h.removeCallbacks(timeout);h.postDelayed(timeout,1600);
        if(recorded ? !ready : pcm==null)return;
        if(track!=null){
            if(applied>=0)try{
                AudioDeviceInfo device=routedDevice();
                if(manager.getStreamVolume(AudioManager.STREAM_MUSIC)!=applied||device==null||device.getId()!=route){
                    original=applied=-1;
                    volume(1f/3);
                }
            }catch(RuntimeException ignored){}
            return;
        }
        try{
            if(manager.getMode()!=AudioManager.MODE_NORMAL||manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
                blocked=true;return;
            }
            if(recorded)track=glass;
            else{
                AudioTrack next=new AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(
                    new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setSampleRate(RATE).build())
                    .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
                track=next;
                if(next.write(pcm,0,pcm.length)!=pcm.length||next.setLoopPoints(0,pcm.length,-1)!=AudioTrack.SUCCESS)
                    throw new IllegalStateException();
            }
            final int session=++generation;
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{
                    if(change<0&&generation==session&&track!=null){blocked=true;release();}
                },h).build();
            if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                blocked=true;release();return;
            }
            volume(1f/3);
            if(recorded)glass.start();
            else ((AudioTrack)track).play();
            if(!preview&&!adjusted)adjustOutput();
        }catch(RuntimeException e){blocked=true;release();}
    }
    private void adjustOutput(){
        if(track==null||preview||adjusted||android.os.Build.VERSION.SDK_INT<28)return;
        try{
            AudioDeviceInfo device=routedDevice();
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
                volume((float)(Math.pow(10,(db[current]-db[target])/20.0)/3));
        }catch(RuntimeException ignored){}
    }
    private void restoreOutput(){
        h.removeCallbacks(adjust);
        if(original>=0&&track!=null)try{
            AudioDeviceInfo device=routedDevice();
            if(device!=null&&device.getId()==route&&manager.getStreamVolume(AudioManager.STREAM_MUSIC)==applied){
                volume(1f/3);
                manager.setStreamVolume(AudioManager.STREAM_MUSIC,original,0);
            }
        }catch(RuntimeException ignored){}
        original=applied=route=-1;
    }
    private void abandonFocus(){
        generation++;
        if(focus!=null){try{manager.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}focus=null;}
    }
    private void release(){
        fading=false;
        h.removeCallbacks(fade);
        restoreOutput();
        try{
            if(track instanceof MediaPlayer player){
                if(ready){player.pause();player.seekTo(0);}
            }else if(track instanceof AudioTrack audio)audio.release();
        }catch(RuntimeException ignored){}
        track=null;
        abandonFocus();
    }
    void stop(){routeTries=0;adjusted=false;h.removeCallbacks(timeout);release();since=-1;blocked=false;}
    void close(){closed=true;stop();ready=false;if(glass!=null){glass.release();glass=null;}}
}
