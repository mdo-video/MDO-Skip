package it.mdovideo.skip;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** Transparent, touch-through border only. Never holds a screenshot or a node. */
final class SkipOutline {
    private final Context context;
    private final Handler handler;
    private final Runnable expire=this::clear;
    private View border;
    private final Rect last=new Rect();
    private int color;
    SkipOutline(Context context,Handler handler){this.context=context;this.handler=handler;}
    void clear(){
        handler.removeCallbacks(expire);
        if(border!=null)try{context.getSystemService(WindowManager.class).removeViewImmediate(border);}
        catch(RuntimeException ignored){}
        border=null;last.setEmpty();
    }
    void show(Rect target,int tint){
        if(target==null||target.isEmpty())return;
        handler.removeCallbacks(expire);
        handler.postDelayed(expire,650);
        if(border!=null&&target.equals(last)&&tint==color)return;
        WindowManager wm=context.getSystemService(WindowManager.class);
        int stroke=Math.max(2,Math.round(context.getResources().getDisplayMetrics().density*2));
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(
            target.width()+stroke*2,target.height()+stroke*2,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.x=Math.max(0,target.left-stroke);p.y=Math.max(0,target.top-stroke);
        GradientDrawable shape=new GradientDrawable();shape.setCornerRadius(4f*stroke);shape.setStroke(stroke,tint);
        try{
            boolean add=border==null;
            if(add){border=new View(context);border.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
            border.setBackground(shape);
            if(add)wm.addView(border,p);else wm.updateViewLayout(border,p);
            color=tint;last.set(target);
        }catch(RuntimeException e){clear();}
    }
}
