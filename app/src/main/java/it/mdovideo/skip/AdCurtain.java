package it.mdovideo.skip;

import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Non-focusable, non-touchable overlay owned by the accessibility service. */
final class AdCurtain {
    private final SkipService service;
    private final WindowManager wm;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final AdCurtainPolicy policy=new AdCurtainPolicy();
    private LinearLayout view;
    private TextView title,detail;
    private boolean wanted;
    private int captureToken;
    private int serial;
    AdCurtain(SkipService service){this.service=service;wm=(WindowManager)service.getSystemService(android.content.Context.WINDOW_SERVICE);}
    void update(boolean enabled,boolean ad,AdCurtainPolicy.Timer timer,boolean canSkip,long now){
        wanted=policy.update(enabled,true,ad,now);
        if(!wanted){remove();return;}
        if(view==null){
            try{
                LinearLayout layout=new LinearLayout(service);layout.setOrientation(LinearLayout.VERTICAL);
                layout.setGravity(Gravity.CENTER);layout.setBackgroundColor(Color.BLACK);
                layout.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                title=new TextView(service);title.setGravity(Gravity.CENTER);title.setTextColor(0xffeeeeee);title.setTextSize(17);
                detail=new TextView(service);detail.setGravity(Gravity.CENTER);detail.setTextColor(0xff9a9a9a);detail.setTextSize(13);
                layout.addView(title);layout.addView(detail);
                WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-1,-1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.OPAQUE);
                lp.gravity=Gravity.CENTER;
                wm.addView(layout,lp);view=layout;
                Diagnostics.add(service,"Schermo nero | attivo");
            }catch(RuntimeException e){view=null;wanted=false;Diagnostics.add(service,"Schermo nero | overlay non disponibile");return;}
        }
        String text=canSkip?"Ripresa del video…":timer!=null?timer.message():"Il video riprenderà a breve";
        title.setText(text);detail.setText("Pubblicità in corso");
    }
    // Before Android 14 the screenshot API includes overlays. Reveal briefly
    // only during capture, never keep the screen hidden from OCR.
    int beginCapture(){
        if(view==null||!wanted)return 0;
        int token=++serial;captureToken=token;view.setVisibility(View.INVISIBLE);
        h.postDelayed(()->endCapture(token),900);
        return token;
    }
    void endCapture(int token){
        if(token==0||captureToken!=token)return;
        captureToken=0;
        if(wanted&&view!=null)view.setVisibility(View.VISIBLE);
    }
    void stop(){policy.reset();wanted=false;remove();}
    private void remove(){
        captureToken=0;h.removeCallbacksAndMessages(null);
        if(view!=null){
            try{wm.removeViewImmediate(view);}catch(RuntimeException ignored){}
            view=null;title=null;detail=null;
            Diagnostics.add(service,"Schermo nero | disattivato");
        }
    }
}
