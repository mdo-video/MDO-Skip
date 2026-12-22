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
    private Mask view;
    private boolean mono;
    private int window=-1;
    private Rect visual;
    private final Rect lastPlayer=new Rect();
    private long visualAt=-1;
    AdCurtain(SkipService s){
        service=s;
        wm=(WindowManager)s.getSystemService(android.content.Context.WINDOW_SERVICE);
    }
    boolean showing(){return view!=null;}
    void found(int id,Rect box){
        if(window!=id)return;
        visual=new Rect(box);
        visualAt=SystemClock.elapsedRealtime();
        if(view!=null)view.setHole(compactHole(box,true));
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
        if(!policy.update(true,true,ad,now)||app.isEmpty()){remove();return;}
        Rect hole=new Rect();
        if(button!=null&&!button.isEmpty())hole=compactHole(button,false);
        else if(visual!=null&&AdCurtainPolicy.fresh(visualAt,now))hole=compactHole(visual,true);
        else if(legacyOcr){
            // Android 11–13 captures include our mask. Leave the search area
            // open until the first label has been read, without flashing the ad.
            if(player==null||player.isEmpty()){remove();return;}
            hole.set(AdCurtainPolicy.searchLeft(player.left,player.right),AdCurtainPolicy.searchTop(player.top,player.bottom),
                     player.right,player.bottom);
        }
        if(!hole.intersect(app))hole.setEmpty();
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
                Diagnostics.add(service,"Schermo nero | finestra non disponibile");stop();return;
            }
        }
        if(!view.area.equals(app)){view.area.set(app);view.invalidate();}
        view.setHole(hole);
        boolean searching=legacyOcr&&button==null&&(visual==null||!AdCurtainPolicy.fresh(visualAt,now));
        // A faint sensor region preserves OCR coverage while only the detected control is highlighted.
        int transmission=AdCurtainPolicy.transmission(searching,mono);
        if(view.transmission!=transmission){view.transmission=transmission;view.invalidate();}
        h.removeCallbacks(expire);
        h.postDelayed(expire,1800);
    }
    // On older tablets the screenshot includes our overlay. Boost the live
    // search patch for recognition without altering any on-screen controls.
    Bitmap frame(int id,Bitmap source,Rect bounds){
        if(view==null||(!mono&&view.transmission==255)||window!=id||view.hole.isEmpty())return source;
        Rect local=new Rect(view.hole);local.offset(-bounds.left,-bounds.top);
        if(!local.intersect(0,0,source.getWidth(),source.getHeight()))return source;

        Bitmap patch=Bitmap.createBitmap(local.width(),local.height(),Bitmap.Config.ARGB_8888);
        Paint p=new Paint();
        ColorMatrix color=new ColorMatrix();color.setSaturation(0);
        if(Build.VERSION.SDK_INT<34){
            float g=255f/view.transmission;
            color.postConcat(new ColorMatrix(new float[]{
                g,0,0,0,0, 0,g,0,0,0, 0,0,g,0,0, 0,0,0,1,0}));
        }
        p.setColorFilter(new ColorMatrixColorFilter(color));
        new Canvas(patch).drawBitmap(source,local,new Rect(0,0,local.width(),local.height()),p);
        if(Build.VERSION.SDK_INT>=34){view.gray=patch;view.invalidate();return source;}
        Bitmap result=source.copy(Bitmap.Config.ARGB_8888,true);
        if(result!=null){
            new Canvas(result).drawBitmap(patch,null,local,null);
            source.recycle();
        }
        patch.recycle();
        return result==null?source:result;
    }
    void stop(){policy.reset();window=-1;visual=null;lastPlayer.setEmpty();remove();}
    private void remove(){
        h.removeCallbacks(expire);
        if(view!=null){
            try{wm.removeViewImmediate(view);}catch(RuntimeException ignored){}
            view=null;
        }
    }
    private final class Mask extends View {
        Bitmap gray;
        int transmission=255;
        final Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG);
        final long created=SystemClock.uptimeMillis();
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
                if(mono&&gray!=null)c.drawBitmap(gray,null,hole,null);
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
            if(first){first=false;long ms=SystemClock.uptimeMillis()-created;post(()->Diagnostics.add(service,"Nero · primo disegno dopo "+ms+" ms dalla creazione"));}
        }
    }
}
