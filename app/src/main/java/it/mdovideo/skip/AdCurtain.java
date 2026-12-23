package it.mdovideo.skip;

import android.graphics.*;
import android.os.*;
import android.view.*;

/** Transparent, non-interactive accessibility window. All bounds are screen coordinates. */
final class AdCurtain {
    private final SkipService service;
    private final WindowManager wm;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final AdCurtainPolicy policy=new AdCurtainPolicy();
    private final Runnable expire=this::stop;
    // Main thread owns policy and OCR geometry. Only the renderer touches WindowManager and Mask.
    private final HandlerThread thread=new HandlerThread("MDO-Curtain",android.os.Process.THREAD_PRIORITY_DISPLAY);
    private final Handler render;
    private Mask view;
    private boolean active,warm;
    private final Rect aperture=new Rect();
    private int light=255;
    private final Runnable watchdog=this::detach;
    private void attach(){
        if(view==null){
            try{
                Mask mask=new Mask();
                WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-1,-1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
                lp.gravity=Gravity.TOP|Gravity.START;
                wm.addView(mask,lp);
                view=mask;
            }catch(RuntimeException e){
                h.post(()->Diagnostics.add(service,"Schermo nero | finestra non disponibile"));
            }
        }
    }
    private void detach(){
        render.removeCallbacks(watchdog);
        if(view!=null){
            try{wm.removeViewImmediate(view);}catch(RuntimeException ignored){}
            view=null;
        }
    }
    void close(){stop();thread.quitSafely();}
    private void hide(){
        if(!active)return;
        active=false;aperture.setEmpty();
        h.removeCallbacks(expire);
        render.post(()->{
            render.removeCallbacks(watchdog);
            if(view!=null){view.black=false;view.gray=null;view.invalidate();}
        });
    }
    private boolean mono;
    private int window=-1;
    private Rect visual;
    private final Rect lastPlayer=new Rect();
    private long visualAt=-1;
    AdCurtain(SkipService s){
        service=s;
        thread.start();render=new Handler(thread.getLooper());
        wm=(WindowManager)s.getSystemService(android.content.Context.WINDOW_SERVICE);
    }
    private long holdUntil=-1;
    // Transparent preparation only. Do not set active, draw black or extend the ad policy.
    void prepare(int id,long now){
        if(active)return;
        if(window!=id){stop();window=id;}
        if(now<holdUntil)return;
        holdUntil=now+MediaWatch.WINDOW;
        warm=true;
        render.post(()->{
            attach();
            if(view!=null&&!view.black&&!view.drawn)view.invalidate();
        });
    }
    boolean showing(){return active;}
    void found(int id,Rect box){
        if(window!=id)return;
        visual=new Rect(box);
        visualAt=SystemClock.elapsedRealtime();
        if(active){
            Rect b=compactHole(box,true);
            aperture.set(b);
            render.post(()->{if(view!=null&&view.black)view.setHole(b);});
        }
    }
    private Rect compactHole(Rect b,boolean ocr){
        Rect r=new Rect(b);
        float density=service.getResources().getDisplayMetrics().density;
        int w=AdCurtainPolicy.extent(b.width(),density,ocr,96);
        int height=AdCurtainPolicy.extent(b.height(),density,ocr,36);
        r.set(b.centerX()-w/2,b.centerY()-height/2,b.centerX()+(w+1)/2,b.centerY()+(height+1)/2);
        return r;
    }
    void update(int id,boolean ad,Rect app,Rect player,Rect button,boolean legacyOcr,boolean grayscale,long now){
        mono=grayscale;
        if(window!=id){stop();window=id;}
        if(player!=null&&!lastPlayer.equals(player)){
            if(!lastPlayer.isEmpty()&&(Math.abs(player.right-lastPlayer.right)>24
                    ||Math.abs(player.bottom-lastPlayer.bottom)>24))visual=null;
            lastPlayer.set(player);
        }
        if(app.isEmpty()){stop();return;}
        if(!policy.update(true,true,ad,now)){
            hide();
            if(player!=null&&!player.isEmpty()){
                if(!warm){warm=true;render.post(this::attach);}
            }else if(warm&&now>=holdUntil){warm=false;render.post(this::detach);}
            return;
        }
        final long request=SystemClock.uptimeMillis();
        Rect hole=new Rect();
        if(button!=null&&!button.isEmpty())hole=compactHole(button,false);
        else if(visual!=null&&AdCurtainPolicy.fresh(visualAt,now))hole=compactHole(visual,true);
        else if(legacyOcr){
            // Android 11–13 captures include our mask. Leave the search area
            // open until the first label has been read, without flashing the ad.
            if(player==null||player.isEmpty()){hide();return;}
            hole.set(AdCurtainPolicy.searchLeft(player.left,player.right),AdCurtainPolicy.searchTop(player.top,player.bottom),
                     player.right,player.bottom);
        }
        if(!hole.intersect(app))hole.setEmpty();
        boolean searching=legacyOcr&&button==null&&(visual==null||!AdCurtainPolicy.fresh(visualAt,now));
        light=AdCurtainPolicy.transmission(searching,mono);
        aperture.set(hole);
        Rect region=new Rect(app),cut=new Rect(hole);
        int opacity=light;
        active=warm=true;
        render.post(()->{
            if(SystemClock.uptimeMillis()-request>=1800)return;
            attach();
            if(view==null)return;
            if(!view.black){
                view.black=true;view.first=true;view.request=request;
                view.prepared=view.drawn;
                view.invalidate();
            }
            if(!view.area.equals(region)){view.area.set(region);view.invalidate();}
            view.setHole(cut);
            if(view.neutral!=grayscale||view.transmission!=opacity){
                view.neutral=grayscale;view.transmission=opacity;view.gray=null;view.invalidate();
            }
            render.removeCallbacks(watchdog);render.postAtTime(watchdog,request+1800);
        });
        h.removeCallbacks(expire);
        h.postDelayed(expire,1800);
    }
    // On older tablets the screenshot includes our overlay. Boost the live
    // search patch for recognition without altering any on-screen controls.
    Bitmap frame(int id,Bitmap source,Rect bounds){
        if(!active||(!mono&&light==255)||window!=id||aperture.isEmpty())return source;
        Rect local=new Rect(aperture);local.offset(-bounds.left,-bounds.top);
        if(!local.intersect(0,0,source.getWidth(),source.getHeight()))return source;

        Bitmap patch=Bitmap.createBitmap(local.width(),local.height(),Bitmap.Config.ARGB_8888);
        Paint p=new Paint();
        ColorMatrix color=new ColorMatrix();color.setSaturation(0);
        if(Build.VERSION.SDK_INT<34){
            float g=255f/light;
            color.postConcat(new ColorMatrix(new float[]{
                g,0,0,0,0, 0,g,0,0,0, 0,0,g,0,0, 0,0,0,1,0}));
        }
        p.setColorFilter(new ColorMatrixColorFilter(color));
        new Canvas(patch).drawBitmap(source,local,new Rect(0,0,local.width(),local.height()),p);
        if(Build.VERSION.SDK_INT>=34){Rect expected=new Rect(aperture);
            render.post(()->{if(view!=null&&view.black&&view.hole.equals(expected)){view.gray=patch;view.invalidate();}});
            return source;}
        Bitmap result=source.copy(Bitmap.Config.ARGB_8888,true);
        if(result!=null){
            new Canvas(result).drawBitmap(patch,null,local,null);
            source.recycle();
        }
        patch.recycle();
        return result==null?source:result;
    }
    void stop(){holdUntil=-1;policy.reset();window=-1;visual=null;lastPlayer.setEmpty();
        hide();
        if(warm){warm=false;render.post(this::detach);}
    }
    private final class Mask extends View {
        Bitmap gray;
        int transmission=255;
        final Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG);
        long request;
        boolean black,neutral,drawn,prepared;
        boolean first=true;
        LinearGradient horizontal,vertical;
        final Rect area=new Rect(),hole=new Rect();
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        final int[] location=new int[2];
        Mask(){
            super(AdCurtain.this.service);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(17*getResources().getDisplayMetrics().scaledDensity);
            paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        }
        void setHole(Rect b){
            if(hole.equals(b))return;
            gray=null;hole.set(b);
            if(!b.isEmpty()){
                int[] colors={Color.BLACK,Color.TRANSPARENT,Color.TRANSPARENT,Color.BLACK};
                float fx=Math.min(.24f,b.height()*.48f/b.width());
                horizontal=new LinearGradient(b.left,0,b.right,0,colors,new float[]{0,fx,1-fx,1},Shader.TileMode.CLAMP);
                vertical=new LinearGradient(0,b.top,0,b.bottom,colors,new float[]{0,.29f,.71f,1},Shader.TileMode.CLAMP);
            }
            invalidate();
        }
        @Override protected void onDraw(Canvas c){
            c.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);
            drawn=true;
            if(!black)return;
            getLocationOnScreen(location);
            c.save();
            c.translate(-location[0],-location[1]);
            c.clipRect(area);
            if(!hole.isEmpty()){
                path.reset();
                float radius=Math.min(hole.width(),hole.height())*.12f;
                path.addRoundRect(hole.left,hole.top,hole.right,hole.bottom,radius,radius,Path.Direction.CW);
                c.save();
                c.clipPath(path);
                if(neutral&&gray!=null)c.drawBitmap(gray,null,hole,null);
                if(transmission<255)c.drawColor(Color.argb(255-transmission,0,0,0));
                edge.setShader(horizontal);
                c.drawRect(hole,edge);
                edge.setShader(vertical);
                c.drawRect(hole,edge);
                c.restore();
                c.clipOutPath(path);
            }
            c.drawColor(Color.BLACK);
            paint.setColor(Color.WHITE);
            float y=area.exactCenterY();
            if(!hole.isEmpty()&&hole.top<y+paint.getTextSize()&&hole.bottom>y-paint.getTextSize())
                y=area.top+area.height()*.33f;
            c.drawText("Pubblicità in corso...",area.exactCenterX(),y-(paint.ascent()+paint.descent())/2,paint);
            c.restore();
            if(first){
                first=false;
                String event="Nero · richiesta-disegno "+(SystemClock.uptimeMillis()-request)+" ms · "+(prepared?"pronto":"a freddo");
                h.post(()->Diagnostics.add(service,event));
            }
        }
    }
}
